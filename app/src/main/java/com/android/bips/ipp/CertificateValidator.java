/*
 * Copyright (C) 2026 Adam Kolakowski / LavaBS
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.bips.ipp;

import android.net.http.X509TrustManagerExtensions;
import android.util.Log;

import com.android.bips.util.HostnameMatcher;

import java.io.ByteArrayInputStream;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * Decides whether the certificate chain an ipps printer presents is acceptable. Every ipps
 * connection made by the native engine is validated here; the native side fails closed if this
 * class says no, or is not reachable.
 *
 * <ol>
 * <li>If the user pinned a public key for this host and port, the leaf's key must match it
 * exactly. A different key is refused, even if a public CA signed it.</li>
 * <li>Otherwise the chain must validate against the system trust store and be valid for the host
 * name through its subject alternative names.</li>
 * <li>Anything else is refused. The refused certificate is remembered so the UI can show it and
 * let the user deliberately trust (pin) it.</li>
 * </ol>
 */
public final class CertificateValidator {
    private static final String TAG = CertificateValidator.class.getSimpleName();
    private static final int MAX_CHAIN = 10;
    private static final int MAX_CERT_BYTES = 64 * 1024;
    private static final int MAX_REJECTIONS = 50;

    /** Value returned to native code to accept the connection. */
    public static final int ACCEPT = 0;
    /** Value returned to native code to reject the connection. */
    public static final int REJECT = 1;

    /** Why a chain was refused. */
    public enum Reason {
        /** The key is not pinned and the chain does not validate against the system trust store. */
        NOT_TRUSTED,
        /** The chain is trusted but not valid for the host name that was requested. */
        HOSTNAME_MISMATCH,
        /** A different key than the pinned one was presented. */
        PIN_MISMATCH,
        /** The certificate data could not be parsed. */
        MALFORMED
    }

    /** What the user needs to see to decide. */
    public static final class Rejection {
        public final String host;
        public final int port;
        public final Reason reason;
        /** Leaf certificate in DER form (empty if malformed). */
        public final byte[] certificate;
        public final byte[] spkiSha256;
        public final String certificateSha256;
        public final String subject;
        public final String issuer;
        public final Date notBefore;
        public final Date notAfter;
        public final boolean expired;
        public final boolean selfSigned;
        public final List<String> alternativeNames;
        public final long timeMillis;

        Rejection(String host, int port, Reason reason, X509Certificate leaf, long timeMillis) {
            this.host = host;
            this.port = port;
            this.reason = reason;
            this.timeMillis = timeMillis;
            if (leaf == null) {
                certificate = new byte[0];
                spkiSha256 = new byte[0];
                certificateSha256 = "";
                subject = issuer = "";
                notBefore = notAfter = null;
                expired = false;
                selfSigned = false;
                alternativeNames = new ArrayList<>();
                return;
            }
            byte[] der;
            try {
                der = leaf.getEncoded();
            } catch (CertificateException e) {
                der = new byte[0];
            }
            certificate = der;
            spkiSha256 = spkiSha256(leaf);
            certificateSha256 = formatFingerprint(sha256(der));
            subject = leaf.getSubjectX500Principal().getName();
            issuer = leaf.getIssuerX500Principal().getName();
            notBefore = leaf.getNotBefore();
            notAfter = leaf.getNotAfter();
            Date now = new Date(timeMillis);
            expired = now.after(notAfter) || now.before(notBefore);
            selfSigned = leaf.getSubjectX500Principal().equals(leaf.getIssuerX500Principal());
            alternativeNames = namesOf(leaf);
        }
    }

    /** Checks a chain against a set of trust anchors; the platform implementation is the default. */
    public interface TrustChecker {
        void check(X509Certificate[] chain, String authType, String host)
                throws CertificateException;
    }

    private static volatile CertificateValidator sInstance;

    private final CertificateStore mStore;
    private final TrustChecker mTrust;
    private final Map<String, Rejection> mRejections = new ConcurrentHashMap<>();

    public CertificateValidator(CertificateStore store, TrustChecker trust) {
        mStore = store;
        mTrust = trust;
    }

    /** A validator backed by the platform's system trust store. */
    public static CertificateValidator withSystemTrust(CertificateStore store) {
        return new CertificateValidator(store, systemTrust());
    }

    /** Make this the validator used for native callbacks. */
    public static void install(CertificateValidator validator) {
        sInstance = validator;
    }

    /**
     * Entry point called from native code on a native thread for every ipps connection.
     *
     * @return {@link #ACCEPT} or {@link #REJECT}; any failure rejects
     */
    public static int validate(String host, int port, byte[][] chain) {
        CertificateValidator validator = sInstance;
        if (validator == null) {
            return REJECT;
        }
        try {
            return validator.validateChain(host, port, chain) ? ACCEPT : REJECT;
        } catch (RuntimeException e) {
            Log.e(TAG, "Certificate validation failed", e);
            return REJECT;
        }
    }

    /** Return true to accept the chain. Refused chains are remembered; see getRejection. */
    public boolean validateChain(String host, int port, byte[][] chainBytes) {
        long now = System.currentTimeMillis();
        List<X509Certificate> chain = parse(chainBytes);
        if (host == null || chain == null || chain.isEmpty()) {
            if (host != null) {
                remember(new Rejection(host, port, Reason.MALFORMED, null, now));
            }
            return false;
        }
        X509Certificate leaf = chain.get(0);

        CertificateStore.Pin pin = mStore.get(host, port);
        if (pin != null) {
            if (CertificateStore.sameKey(pin.spkiSha256, spkiSha256(leaf))) {
                mRejections.remove(CertificateStore.key(host, port));
                return true;
            }
            remember(new Rejection(host, port, Reason.PIN_MISMATCH, leaf, now));
            return false;
        }

        Reason failure = null;
        try {
            mTrust.check(chain.toArray(new X509Certificate[0]), leaf.getPublicKey().getAlgorithm(),
                    host);
            if (!HostnameMatcher.matches(leaf, host)) {
                failure = Reason.HOSTNAME_MISMATCH;
            }
        } catch (CertificateException | RuntimeException e) {
            failure = Reason.NOT_TRUSTED;
        }
        if (failure == null) {
            mRejections.remove(CertificateStore.key(host, port));
            return true;
        }
        remember(new Rejection(host, port, failure, leaf, now));
        return false;
    }

    /** The most recent refusal for an endpoint, or null. */
    public Rejection getRejection(String host, int port) {
        return mRejections.get(CertificateStore.key(host, port));
    }

    /** The most recent refusal for any port of a host, or null. */
    public Rejection getRejectionForHost(String host) {
        String prefix = CertificateStore.key(host, 0);
        prefix = prefix.substring(0, prefix.length() - 1);
        Rejection best = null;
        for (Map.Entry<String, Rejection> entry : mRejections.entrySet()) {
            if (entry.getKey().startsWith(prefix)
                    && (best == null || entry.getValue().timeMillis > best.timeMillis)) {
                best = entry.getValue();
            }
        }
        return best;
    }

    /**
     * Record the user's deliberate decision to trust the refused key for its endpoint. Call only
     * after showing the details to the user.
     *
     * @param uuid printer UUID if known, else null
     */
    public void trust(Rejection rejection, String uuid) {
        if (rejection == null || rejection.spkiSha256.length != 32
                || rejection.reason == Reason.MALFORMED) {
            return;
        }
        mStore.pin(rejection.host, rejection.port, rejection.spkiSha256, rejection.certificate,
                uuid);
        mRejections.remove(CertificateStore.key(rejection.host, rejection.port));
    }

    /** Forget a remembered refusal without trusting it. */
    public void dismiss(String host, int port) {
        mRejections.remove(CertificateStore.key(host, port));
    }

    private void remember(Rejection rejection) {
        if (mRejections.size() >= MAX_REJECTIONS) {
            mRejections.clear();
        }
        mRejections.put(CertificateStore.key(rejection.host, rejection.port), rejection);
    }

    private static List<X509Certificate> parse(byte[][] chain) {
        if (chain == null || chain.length == 0 || chain.length > MAX_CHAIN) {
            return null;
        }
        List<X509Certificate> out = new ArrayList<>();
        try {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            for (byte[] bytes : chain) {
                if (bytes == null || bytes.length == 0 || bytes.length > MAX_CERT_BYTES) {
                    return null;
                }
                out.add((X509Certificate) factory.generateCertificate(
                        new ByteArrayInputStream(bytes)));
            }
        } catch (CertificateException | ClassCastException e) {
            return null;
        }
        return out;
    }

    private static TrustChecker systemTrust() {
        return (chain, authType, host) -> {
            try {
                TrustManagerFactory factory = TrustManagerFactory.getInstance(
                        TrustManagerFactory.getDefaultAlgorithm());
                factory.init((KeyStore) null);
                for (TrustManager manager : factory.getTrustManagers()) {
                    if (manager instanceof X509TrustManager) {
                        new X509TrustManagerExtensions((X509TrustManager) manager)
                                .checkServerTrusted(chain, authType, host);
                        return;
                    }
                }
                throw new CertificateException("No platform trust manager");
            } catch (java.security.GeneralSecurityException e) {
                throw e instanceof CertificateException ? (CertificateException) e
                        : new CertificateException(e);
            }
        };
    }

    private static List<String> namesOf(X509Certificate certificate) {
        List<String> names = new ArrayList<>();
        try {
            Collection<List<?>> sans = certificate.getSubjectAlternativeNames();
            if (sans != null) {
                for (List<?> entry : sans) {
                    if (entry != null && entry.size() >= 2 && entry.get(1) instanceof String) {
                        names.add((String) entry.get(1));
                    }
                }
            }
        } catch (CertificateException ignored) {
        }
        return names;
    }

    /** SHA-256 of the certificate's SubjectPublicKeyInfo. */
    public static byte[] spkiSha256(X509Certificate certificate) {
        return sha256(certificate.getPublicKey().getEncoded());
    }

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Format a hash as upper-case, colon-separated hex for display. */
    public static String formatFingerprint(byte[] hash) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < hash.length; i++) {
            if (i > 0) {
                out.append(':');
            }
            out.append(String.format(Locale.ROOT, "%02X", hash[i] & 0xff));
        }
        return out.toString();
    }
}
