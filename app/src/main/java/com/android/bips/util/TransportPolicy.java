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

import android.net.Uri;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Central transport-security rules. libcups ignores the Android network security config, so the
 * policy is enforced here, before any connection is attempted:
 * <ul>
 * <li>{@code ipps://} is always allowed.</li>
 * <li>{@code ipp://} is allowed for local-reach addresses, and for remote-capable addresses only
 * when the user explicitly enabled unencrypted printing to remote printers.</li>
 * <li>A scheme-less add tries every {@code ipps://} candidate first; {@code ipp://} candidates
 * are only produced when they are permitted, and are tried only after the encrypted ones.</li>
 * </ul>
 */
public final class TransportPolicy {
    public static final String SCHEME_IPP = "ipp";
    public static final String SCHEME_IPPS = "ipps";

    private static final String[] IPPS_TEMPLATES = {
            "ipps://host:631/ipp/print", "ipps://host:443/ipp/print", "ipps://host:10443/ipp/print",
    };
    private static final String[] IPP_TEMPLATES = {
            "ipp://host:631/ipp/print", "ipp://host:80/ipp/print", "ipp://host:631/ipp/printer",
            "ipp://host:631/ipp", "ipp://host:631/",
    };

    private TransportPolicy() {
    }

    /** Whether a connection using the scheme may be made to a printer of the given reach. */
    public static boolean isAllowed(PrinterAddress.Reach reach, String scheme,
            boolean allowRemoteCleartext) {
        if (SCHEME_IPPS.equalsIgnoreCase(scheme)) {
            return true;
        }
        if (SCHEME_IPP.equalsIgnoreCase(scheme)) {
            return reach == PrinterAddress.Reach.LOCAL || allowRemoteCleartext;
        }
        return false;
    }

    /** Whether the user-visible printer URI may be used at all. */
    public static boolean isAllowed(Uri printerUri, boolean isManual, boolean allowRemoteCleartext) {
        return isAllowed(reachOf(printerUri.getHost(), isManual), printerUri.getScheme(),
                allowRemoteCleartext);
    }

    /**
     * Reach of a printer. Printers found by multicast DNS are on the local link by construction,
     * whatever their address looks like (a printer on a home network can have a global IPv6
     * address); only manually entered printers are classified by address.
     */
    public static PrinterAddress.Reach reachOf(String host, boolean isManual) {
        return isManual ? PrinterAddress.classify(host) : PrinterAddress.Reach.LOCAL;
    }

    /**
     * Candidate URIs for a manual add. Encrypted candidates come first in the returned lists;
     * callers must try {@link Candidates#encrypted} before {@link Candidates#cleartext}.
     */
    public static Candidates candidates(String host, String givenScheme, int givenPort,
            String givenPath, boolean allowRemoteCleartext) {
        PrinterAddress.Reach reach = PrinterAddress.classify(host);
        Candidates result = new Candidates();
        boolean wantIpps = isEmpty(givenScheme) || SCHEME_IPPS.equalsIgnoreCase(givenScheme);
        boolean wantIpp = isEmpty(givenScheme) || SCHEME_IPP.equalsIgnoreCase(givenScheme);
        if (!wantIpps && !wantIpp) {
            result.refusal = Refusal.UNSUPPORTED_SCHEME;
            return result;
        }
        if (wantIpps) {
            result.encrypted.addAll(expand(IPPS_TEMPLATES, host, givenPort, givenPath));
        }
        if (wantIpp) {
            if (isAllowed(reach, SCHEME_IPP, allowRemoteCleartext)) {
                result.cleartext.addAll(expand(IPP_TEMPLATES, host, givenPort, givenPath));
            } else if (!wantIpps) {
                result.refusal = Refusal.CLEARTEXT_TO_REMOTE;
            }
        }
        return result;
    }

    private static List<Uri> expand(String[] templates, String host, int givenPort,
            String givenPath) {
        Set<Uri> uris = new LinkedHashSet<>();
        for (String template : templates) {
            Uri uri = Uri.parse(template);
            String authority = host + ":" + (givenPort == -1 ? uri.getPort() : givenPort);
            String path = isEmpty(givenPath) ? uri.getPath() : givenPath;
            uris.add(uri.buildUpon().encodedAuthority(authority).path(path).build());
        }
        return new ArrayList<>(uris);
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }

    /** Why a manual add produced no candidates. */
    public enum Refusal {
        NONE,
        CLEARTEXT_TO_REMOTE,
        UNSUPPORTED_SCHEME
    }

    /** The URIs to probe in two phases. */
    public static final class Candidates {
        public final List<Uri> encrypted = new ArrayList<>();
        public final List<Uri> cleartext = new ArrayList<>();
        public Refusal refusal = Refusal.NONE;
    }
}
