/*
 * Copyright (C) 2018 The Android Open Source Project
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

import android.util.Base64;
import android.util.JsonReader;
import android.util.JsonWriter;
import android.util.Log;

import com.android.bips.BuiltInPrintService;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Persistent trust-on-first-use pins: the SHA-256 of the public key (SubjectPublicKeyInfo) that
 * the user explicitly trusted for a printer endpoint.
 *
 * <p>Pins are keyed by host and port, so a printer cannot reuse another endpoint's pin by claiming
 * its UUID. They are stored in app-private storage only and are excluded from backups.
 */
public class CertificateStore {
    private static final String TAG = CertificateStore.class.getSimpleName();
    private static final String FILE_NAME = "certificate-pins.json";
    private static final String LEGACY_FILE_NAME = "CertificateStore.json";
    private static final int MAX_PINS = 500;

    /** A trusted public key for one printer endpoint. */
    public static final class Pin {
        public final String host;
        public final int port;
        /** SHA-256 of the SubjectPublicKeyInfo. */
        public final byte[] spkiSha256;
        /** The certificate that was shown to the user when the key was pinned (for display). */
        public final byte[] certificate;
        public final long pinnedAtMillis;
        /** UUID of the printer behind this endpoint, if known. */
        public final String uuid;

        Pin(String host, int port, byte[] spkiSha256, byte[] certificate, long pinnedAtMillis,
                String uuid) {
            this.host = host;
            this.port = port;
            this.spkiSha256 = spkiSha256;
            this.certificate = certificate;
            this.pinnedAtMillis = pinnedAtMillis;
            this.uuid = uuid;
        }
    }

    private final File mFile;
    private final Map<String, Pin> mPins = new LinkedHashMap<>();

    public CertificateStore(BuiltInPrintService service) {
        this(service.getFilesDir());
        // Pins from the upstream UUID-keyed store were recorded without any validation and cannot
        // be trusted; they are discarded and the user is asked again.
        new File(service.getCacheDir(), LEGACY_FILE_NAME).delete();
    }

    public CertificateStore(File directory) {
        mFile = new File(directory, FILE_NAME);
        load();
    }

    static String key(String host, int port) {
        String h = host == null ? "" : host.trim().toLowerCase(Locale.ROOT);
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        if (h.endsWith(".")) {
            h = h.substring(0, h.length() - 1);
        }
        return h + ":" + port;
    }

    /** Return the pin for an endpoint, or null. */
    public synchronized Pin get(String host, int port) {
        return mPins.get(key(host, port));
    }

    /** Record the user's decision to trust a public key for an endpoint, replacing any old pin. */
    public synchronized void pin(String host, int port, byte[] spkiSha256, byte[] certificate,
            String uuid) {
        String key = key(host, port);
        Pin old = mPins.get(key);
        String keptUuid = uuid != null ? uuid : (old != null ? old.uuid : null);
        mPins.remove(key);
        if (mPins.size() >= MAX_PINS) {
            mPins.remove(mPins.keySet().iterator().next());
        }
        mPins.put(key, new Pin(host.trim().toLowerCase(Locale.ROOT), port, spkiSha256.clone(),
                certificate == null ? null : certificate.clone(), System.currentTimeMillis(),
                keptUuid));
        save();
    }

    /** Associate a printer UUID with an already pinned endpoint. */
    public synchronized void setUuid(String host, int port, String uuid) {
        Pin pin = mPins.get(key(host, port));
        if (pin == null || uuid == null || uuid.equals(pin.uuid)) {
            return;
        }
        mPins.put(key(host, port), new Pin(pin.host, pin.port, pin.spkiSha256, pin.certificate,
                pin.pinnedAtMillis, uuid));
        save();
    }

    /** Whether any endpoint pinned for this printer UUID exists. Used to refuse a downgrade. */
    public synchronized boolean hasPinForUuid(String uuid) {
        if (uuid == null || uuid.isEmpty()) {
            return false;
        }
        for (Pin pin : mPins.values()) {
            if (uuid.equals(pin.uuid)) {
                return true;
            }
        }
        return false;
    }

    /** Forget the pin for an endpoint. */
    public synchronized void remove(String host, int port) {
        if (mPins.remove(key(host, port)) != null) {
            save();
        }
    }

    /** All pins, oldest first. */
    public synchronized List<Pin> getAll() {
        return new ArrayList<>(mPins.values());
    }

    private void save() {
        File tmp = new File(mFile.getParentFile(), FILE_NAME + ".tmp");
        try (JsonWriter writer = new JsonWriter(new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)))) {
            writer.beginObject();
            writer.name("pins");
            writer.beginArray();
            for (Pin pin : mPins.values()) {
                writer.beginObject();
                writer.name("host").value(pin.host);
                writer.name("port").value(pin.port);
                writer.name("spki").value(Base64.encodeToString(pin.spkiSha256, Base64.NO_WRAP));
                if (pin.certificate != null) {
                    writer.name("cert").value(Base64.encodeToString(pin.certificate,
                            Base64.NO_WRAP));
                }
                writer.name("pinned").value(pin.pinnedAtMillis);
                if (pin.uuid != null) {
                    writer.name("uuid").value(pin.uuid);
                }
                writer.endObject();
            }
            writer.endArray();
            writer.endObject();
        } catch (IOException e) {
            Log.e(TAG, "Unable to store certificate pins", e);
            tmp.delete();
            return;
        }
        if (!tmp.renameTo(mFile)) {
            Log.e(TAG, "Unable to replace certificate pin store");
            tmp.delete();
        }
    }

    private void load() {
        if (!mFile.exists()) {
            return;
        }
        try (JsonReader reader = new JsonReader(new BufferedReader(
                new InputStreamReader(new FileInputStream(mFile), StandardCharsets.UTF_8)))) {
            reader.beginObject();
            while (reader.hasNext()) {
                if (reader.nextName().equals("pins")) {
                    reader.beginArray();
                    while (reader.hasNext() && mPins.size() < MAX_PINS) {
                        loadPin(reader);
                    }
                    reader.endArray();
                } else {
                    reader.skipValue();
                }
            }
            reader.endObject();
        } catch (IllegalStateException | IllegalArgumentException | IOException e) {
            Log.e(TAG, "Unable to load certificate pins", e);
        }
    }

    private void loadPin(JsonReader reader) throws IOException {
        String host = null;
        int port = -1;
        byte[] spki = null;
        byte[] cert = null;
        long pinned = 0;
        String uuid = null;
        reader.beginObject();
        while (reader.hasNext()) {
            switch (reader.nextName()) {
                case "host":
                    host = reader.nextString();
                    break;
                case "port":
                    port = reader.nextInt();
                    break;
                case "spki":
                    spki = Base64.decode(reader.nextString(), Base64.NO_WRAP);
                    break;
                case "cert":
                    cert = Base64.decode(reader.nextString(), Base64.NO_WRAP);
                    break;
                case "pinned":
                    pinned = reader.nextLong();
                    break;
                case "uuid":
                    uuid = reader.nextString();
                    break;
                default:
                    reader.skipValue();
            }
        }
        reader.endObject();
        if (host != null && port > 0 && spki != null && spki.length == 32) {
            mPins.put(key(host, port), new Pin(host, port, spki, cert, pinned, uuid));
        }
    }

    /** Constant-time-ish comparison of two key hashes. */
    public static boolean sameKey(byte[] a, byte[] b) {
        return a != null && b != null && java.security.MessageDigest.isEqual(a, b);
    }

    @Override
    public String toString() {
        return "CertificateStore{" + mPins.size() + " pins}";
    }
}
