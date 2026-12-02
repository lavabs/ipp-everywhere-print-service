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

package com.android.bips.util;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.cert.CertificateParsingException;
import java.security.cert.X509Certificate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Checks that a certificate is valid for the host name or IP address the user asked for, using
 * subject alternative names only (RFC 6125). There is deliberately no fallback to the subject
 * common name.
 */
public final class HostnameMatcher {
    private static final int SAN_DNS_NAME = 2;
    private static final int SAN_IP_ADDRESS = 7;

    private HostnameMatcher() {
    }

    /** Whether the certificate is valid for the host (a DNS name or an IP literal). */
    public static boolean matches(X509Certificate certificate, String host) {
        if (host == null || host.isEmpty()) {
            return false;
        }
        String h = host.trim();
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        Collection<List<?>> names;
        try {
            names = certificate.getSubjectAlternativeNames();
        } catch (CertificateParsingException e) {
            return false;
        }
        if (names == null) {
            return false;
        }
        boolean isIp = h.indexOf(':') >= 0 || looksLikeIpv4(h);
        byte[] hostIp = isIp ? literalBytes(h) : null;
        if (isIp && hostIp == null) {
            return false;
        }
        for (List<?> entry : names) {
            if (entry == null || entry.size() < 2 || !(entry.get(0) instanceof Integer)
                    || !(entry.get(1) instanceof String)) {
                continue;
            }
            int type = (Integer) entry.get(0);
            String value = (String) entry.get(1);
            if (isIp && type == SAN_IP_ADDRESS) {
                byte[] san = literalBytes(value);
                if (san != null && java.util.Arrays.equals(san, hostIp)) {
                    return true;
                }
            } else if (!isIp && type == SAN_DNS_NAME && dnsMatches(value, h)) {
                return true;
            }
        }
        return false;
    }

    static boolean dnsMatches(String pattern, String host) {
        String p = normalise(pattern);
        String h = normalise(host);
        if (p.isEmpty() || h.isEmpty()) {
            return false;
        }
        if (!p.contains("*")) {
            return p.equals(h);
        }
        // A wildcard is only valid as the entire left-most label ("*.example.com"), must leave at
        // least two labels, and matches exactly one label.
        if (!p.startsWith("*.") || p.indexOf('*', 1) >= 0) {
            return false;
        }
        String suffix = p.substring(1); // ".example.com"
        if (suffix.indexOf('.', 1) < 0) {
            return false;
        }
        int firstDot = h.indexOf('.');
        if (firstDot <= 0) {
            return false;
        }
        return h.substring(firstDot).equals(suffix);
    }

    private static String normalise(String name) {
        String n = name.trim().toLowerCase(Locale.ROOT);
        if (n.endsWith(".")) {
            n = n.substring(0, n.length() - 1);
        }
        return n;
    }

    private static boolean looksLikeIpv4(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '.' && (c < '0' || c > '9')) {
                return false;
            }
        }
        return s.indexOf('.') >= 0;
    }

    /** Bytes of a numeric IPv4/IPv6 literal, or null. Never resolves names. */
    private static byte[] literalBytes(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F')
                    || c == ':' || c == '.';
            if (!ok) {
                return null;
            }
        }
        try {
            return InetAddress.getByName(s).getAddress();
        } catch (UnknownHostException | RuntimeException e) {
            return null;
        }
    }
}
