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
import java.util.Locale;

/**
 * Decides whether a printer host name can plausibly be reached without a local (Wi-Fi/Ethernet)
 * network, for example over cellular or a VPN, or whether it only makes sense on the local link.
 *
 * <p>The classification is purely syntactic. It never resolves names, so it cannot be steered by
 * DNS answers, and it is deliberately conservative: anything that cannot be parsed or recognised
 * is {@link Reach#LOCAL}.
 */
public final class PrinterAddress {
    /** How far a printer address is expected to reach. */
    public enum Reach {
        /** A public name or address, or a Tailscale/CGNAT address. Reachable over any network. */
        REMOTE_CAPABLE,
        /** Local-link, private, loopback, single-label or unrecognised. Needs Wi-Fi/Ethernet. */
        LOCAL
    }

    private static final String[] LOCAL_SUFFIXES = {
            "local", "lan", "home.arpa", "internal", "localdomain", "intranet", "corp", "home",
            "private", "localhost", "arpa",
    };

    private static final int MAX_HOST_LENGTH = 253;
    private static final int MAX_LABEL_LENGTH = 63;

    private PrinterAddress() {
    }

    /** Classify a host as found in a printer URI. Never throws and never resolves names. */
    public static Reach classify(String host) {
        if (host == null) {
            return Reach.LOCAL;
        }
        String h = host.trim();
        if (h.startsWith("[") && h.endsWith("]")) {
            h = h.substring(1, h.length() - 1);
        }
        if (h.isEmpty() || h.length() > MAX_HOST_LENGTH) {
            return Reach.LOCAL;
        }
        if (h.indexOf(':') >= 0) {
            return classifyIpv6Literal(h);
        }
        byte[] v4 = parseStrictIpv4(h);
        if (v4 != null) {
            return classifyIpv4(v4);
        }
        return classifyName(h);
    }

    private static Reach classifyName(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".")) {
            n = n.substring(0, n.length() - 1);
        }
        if (n.isEmpty() || n.indexOf('.') < 0) {
            return Reach.LOCAL;
        }
        String[] labels = n.split("\\.", -1);
        for (String label : labels) {
            if (!isValidLabel(label)) {
                return Reach.LOCAL;
            }
        }
        // A real top-level domain is never numeric; this also catches legacy IPv4 spellings such
        // as "127.1" or "0x7f.0.0.1" that some resolvers expand to a loopback address.
        String tld = labels[labels.length - 1];
        if (isAllDigits(tld) || tld.startsWith("0x")) {
            return Reach.LOCAL;
        }
        for (String suffix : LOCAL_SUFFIXES) {
            if (n.equals(suffix) || n.endsWith("." + suffix)) {
                return Reach.LOCAL;
            }
        }
        return Reach.REMOTE_CAPABLE;
    }

    private static boolean isValidLabel(String label) {
        int length = label.length();
        if (length == 0 || length > MAX_LABEL_LENGTH) {
            return false;
        }
        if (label.charAt(0) == '-' || label.charAt(length - 1) == '-') {
            return false;
        }
        for (int i = 0; i < length; i++) {
            char c = label.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '_';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAllDigits(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') {
                return false;
            }
        }
        return !s.isEmpty();
    }

    /** Parse exactly four decimal octets with no leading zeros, or return null. */
    private static byte[] parseStrictIpv4(String s) {
        String[] parts = s.split("\\.", -1);
        if (parts.length != 4) {
            return null;
        }
        byte[] out = new byte[4];
        for (int i = 0; i < 4; i++) {
            String p = parts[i];
            if (p.isEmpty() || p.length() > 3 || !isAllDigits(p)) {
                return null;
            }
            if (p.length() > 1 && p.charAt(0) == '0') {
                return null;
            }
            int value = Integer.parseInt(p);
            if (value > 255) {
                return null;
            }
            out[i] = (byte) value;
        }
        return out;
    }

    private static Reach classifyIpv4(byte[] a) {
        int b0 = a[0] & 0xff;
        int b1 = a[1] & 0xff;
        if (b0 == 0 || b0 == 10 || b0 == 127) {
            return Reach.LOCAL;
        }
        if (b0 == 100 && b1 >= 64 && b1 <= 127) {
            return Reach.REMOTE_CAPABLE;
        }
        if (b0 == 169 && b1 == 254) {
            return Reach.LOCAL;
        }
        if (b0 == 172 && b1 >= 16 && b1 <= 31) {
            return Reach.LOCAL;
        }
        if (b0 == 192 && b1 == 168) {
            return Reach.LOCAL;
        }
        if (b0 >= 224) {
            return Reach.LOCAL;
        }
        return Reach.REMOTE_CAPABLE;
    }

    private static Reach classifyIpv6Literal(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F')
                    || c == ':' || c == '.';
            if (!ok) {
                return Reach.LOCAL;
            }
        }
        byte[] b;
        try {
            // Only hex digits, colons and dots reach this point, so no name lookup can happen.
            b = InetAddress.getByName(s).getAddress();
        } catch (UnknownHostException | RuntimeException e) {
            return Reach.LOCAL;
        }
        if (b.length == 4) {
            return classifyIpv4(b);
        }
        if (b.length != 16) {
            return Reach.LOCAL;
        }
        // Tailscale ULA fd7a:115c:a1e0::/48
        if ((b[0] & 0xff) == 0xfd && (b[1] & 0xff) == 0x7a && (b[2] & 0xff) == 0x11
                && (b[3] & 0xff) == 0x5c && (b[4] & 0xff) == 0xa1 && (b[5] & 0xff) == 0xe0) {
            return Reach.REMOTE_CAPABLE;
        }
        // Global unicast 2000::/3
        if ((b[0] & 0xe0) == 0x20) {
            return Reach.REMOTE_CAPABLE;
        }
        return Reach.LOCAL;
    }
}
