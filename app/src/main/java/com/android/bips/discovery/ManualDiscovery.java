/*
 * Copyright (C) 2016 The Android Open Source Project
 * Modified 2026 by LavaBS: network-aware gating of remote printers, encrypted-first manual add
 * Copyright (C) 2016 Mopria Alliance, Inc.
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

package com.android.bips.discovery;

import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import com.android.bips.BuiltInPrintService;
import com.android.bips.ipp.CapabilitiesCache;
import com.android.bips.jni.LocalPrinterCapabilities;
import com.android.bips.util.NetworkMonitor;
import com.android.bips.util.PrinterAddress;
import com.android.bips.util.TransportPolicy;

import java.util.ArrayList;
import java.util.List;

/**
 * Manage a list of printers manually added by the user.
 *
 * <p>Saved printers are published only while they can be reached: a printer on the local link
 * needs Wi-Fi or Ethernet, while a printer with a remote-capable address (public name or address,
 * Tailscale/CGNAT) only needs some validated network, such as cellular or a VPN.
 */
public class ManualDiscovery extends SavedDiscovery {
    private static final String TAG = ManualDiscovery.class.getSimpleName();
    private static final boolean DEBUG = false;

    private NetworkMonitor mNetworkMonitor;
    private CapabilitiesCache mCapabilitiesCache;
    private List<CapabilitiesFinder> mAddRequests = new ArrayList<>();
    private NetworkMonitor.Listener mListener;
    private NetworkMonitor.State mState = NetworkMonitor.State.NONE;

    public ManualDiscovery(BuiltInPrintService printService) {
        super(printService);
        mCapabilitiesCache = getPrintService().getCapabilitiesCache();
    }

    @Override
    void onStart() {
        if (DEBUG) Log.d(TAG, "onStart");

        // Probing happens only here: while a discovery session is active and the network state
        // changes. There is no background timer.
        mNetworkMonitor = getPrintService().getNetworkMonitor();
        mNetworkMonitor.addListener(mListener = this::onNetworkStateChanged);
    }

    @Override
    void onStop() {
        if (DEBUG) Log.d(TAG, "onStop");
        mNetworkMonitor.removeListener(mListener);
        mState = NetworkMonitor.State.NONE;
        allPrintersLost();
    }

    private void onNetworkStateChanged(NetworkMonitor.State state) {
        mState = state;
        if (!state.anyConnected()) {
            allPrintersLost();
            return;
        }

        boolean allowCleartext = getPrintService().getSettings().isAllowRemoteCleartext();
        for (DiscoveredPrinter printer : getSavedPrinters()) {
            if (!isReachable(printer, state, allowCleartext)) {
                printerLost(printer.getUri());
            } else if (getPrinter(printer.getUri()) == null) {
                mCapabilitiesCache.request(printer, false, capabilities -> {
                    // Network state may have changed while the probe was running
                    if (capabilities != null
                            && isReachable(printer, mState,
                            getPrintService().getSettings().isAllowRemoteCleartext())) {
                        printerFound(printer);
                    }
                });
            }
        }
    }

    /** Whether a saved printer may be probed and offered under the given network state. */
    static boolean isReachable(DiscoveredPrinter printer, NetworkMonitor.State state,
            boolean allowRemoteCleartext) {
        PrinterAddress.Reach reach = TransportPolicy.reachOf(printer.path.getHost(), true);
        if (!TransportPolicy.isAllowed(reach, printer.path.getScheme(), allowRemoteCleartext)) {
            return false;
        }
        return reach == PrinterAddress.Reach.REMOTE_CAPABLE
                ? state.anyConnected() : state.localConnected;
    }

    /**
     * Asynchronously attempt to add a new manual printer, calling back with success if
     * printer capabilities were discovered.
     *
     * The supplied URI must include a hostname and may also include a scheme (either ipp:// or
     * ipps://), a port (such as :443), and/or a path (like /ipp/print). If any parts are missing,
     * typical known values are substituted and searched until success is found, or all are
     * tried unsuccessfully. Encrypted (ipps) candidates are always tried first; unencrypted
     * ones are tried only if they are permitted and every encrypted attempt failed.
     *
     * @param printerUri URI to search
     */
    public void addManualPrinter(Uri printerUri, PrinterAddCallback callback) {
        if (DEBUG) Log.d(TAG, "addManualPrinter " + printerUri);

        TransportPolicy.Candidates candidates = TransportPolicy.candidates(
                printerUri.getHost(), printerUri.getScheme(), printerUri.getPort(),
                printerUri.getPath(), getPrintService().getSettings().isAllowRemoteCleartext());
        if (candidates.encrypted.isEmpty() && candidates.cleartext.isEmpty()) {
            callback.onRefused(candidates.refusal);
            return;
        }
        mAddRequests.add(new CapabilitiesFinder(candidates, callback));
    }

    /**
     * Cancel a prior {@link #addManualPrinter(Uri, PrinterAddCallback)} attempt having the same
     * callback
     */
    public void cancelAddManualPrinter(PrinterAddCallback callback) {
        for (CapabilitiesFinder finder : mAddRequests) {
            if (finder.mFinalCallback == callback) {
                mAddRequests.remove(finder);
                finder.cancel();
                return;
            }
        }
    }

    /** Used to convey response to {@link #addManualPrinter} */
    public interface PrinterAddCallback {
        /**
         * The requested manual printer was found.
         *
         * @param printer   information about the discovered printer
         * @param supported true if the printer is supported (and was therefore added), or false
         *                  if the printer was found but is not supported (and was therefore not
         *                  added)
         */
        void onFound(DiscoveredPrinter printer, boolean supported);

        /**
         * The requested manual printer was not found.
         */
        void onNotFound();

        /**
         * The address was refused by the transport policy before anything was sent.
         */
        void onRefused(TransportPolicy.Refusal reason);
    }

    /**
     * Search common printer paths for a successful response, encrypted candidates first.
     */
    private class CapabilitiesFinder {
        private final PrinterAddCallback mFinalCallback;
        private final List<CapabilitiesCache.OnLocalPrinterCapabilities> mRequests =
                new ArrayList<>();
        private final List<Uri> mPendingCleartext;
        private boolean mDone = false;

        CapabilitiesFinder(TransportPolicy.Candidates candidates, PrinterAddCallback callback) {
            mFinalCallback = callback;
            mPendingCleartext = new ArrayList<>(candidates.cleartext);
            if (candidates.encrypted.isEmpty()) {
                startPhase(new ArrayList<>(mPendingCleartext));
                mPendingCleartext.clear();
            } else {
                startPhase(candidates.encrypted);
            }
        }

        private void startPhase(List<Uri> uris) {
            // Register every callback before issuing any request: a request can complete
            // synchronously (for example when it is refused), and the phase must not look finished
            // while later candidates are still unregistered.
            List<Runnable> launches = new ArrayList<>();
            for (Uri uri : uris) {
                CapabilitiesCache.OnLocalPrinterCapabilities capabilitiesCallback =
                        new CapabilitiesCache.OnLocalPrinterCapabilities() {
                            @Override
                            public void onCapabilities(LocalPrinterCapabilities capabilities) {
                                mRequests.remove(this);
                                handleCapabilities(uri, capabilities);
                            }
                        };
                mRequests.add(capabilitiesCallback);
                launches.add(() -> {
                    // Force a clean attempt from scratch
                    mCapabilitiesCache.remove(uri);
                    mCapabilitiesCache.request(new DiscoveredPrinter(null, "", uri, null, true),
                            true, capabilitiesCallback);
                });
            }
            for (Runnable launch : launches) {
                if (mDone) {
                    return;
                }
                launch.run();
            }
        }

        /** Capabilities have arrived (or not) for the printer at a given path */
        void handleCapabilities(Uri printerPath, LocalPrinterCapabilities capabilities) {
            if (DEBUG) Log.d(TAG, "request " + printerPath + " cap=" + capabilities);
            if (mDone) {
                return;
            }

            if (capabilities == null) {
                if (mRequests.isEmpty()) {
                    if (!mPendingCleartext.isEmpty()) {
                        // Every encrypted attempt failed; only now try the permitted cleartext ones
                        List<Uri> next = new ArrayList<>(mPendingCleartext);
                        mPendingCleartext.clear();
                        startPhase(next);
                        return;
                    }
                    mDone = true;
                    mAddRequests.remove(this);
                    mFinalCallback.onNotFound();
                }
                return;
            }

            // Success, so cancel all other requests
            mDone = true;
            mPendingCleartext.clear();
            for (CapabilitiesCache.OnLocalPrinterCapabilities request : mRequests) {
                mCapabilitiesCache.cancel(request);
            }
            mRequests.clear();

            // Deliver a successful response
            Uri uuid = TextUtils.isEmpty(capabilities.uuid) ? null : Uri.parse(capabilities.uuid);
            String name = TextUtils.isEmpty(capabilities.name) ? printerPath.getHost()
                    : capabilities.name;

            DiscoveredPrinter resolvedPrinter = new DiscoveredPrinter(uuid, name, printerPath,
                    capabilities.location, true);

            if (uuid != null && TransportPolicy.SCHEME_IPPS.equals(printerPath.getScheme())
                    && getPrintService().getCertificateStore() != null) {
                getPrintService().getCertificateStore().setUuid(printerPath.getHost(),
                        printerPath.getPort() == -1 ? 631 : printerPath.getPort(),
                        capabilities.uuid);
            }

            // Only add supported printers
            if (capabilities.isSupported) {
                if (addSavedPrinter(resolvedPrinter)) {
                    printerFound(resolvedPrinter);
                }
            }
            mAddRequests.remove(this);
            mFinalCallback.onFound(resolvedPrinter, capabilities.isSupported);
        }

        /** Stop all in-progress capability requests that are in progress */
        public void cancel() {
            mDone = true;
            mPendingCleartext.clear();
            for (CapabilitiesCache.OnLocalPrinterCapabilities callback : mRequests) {
                mCapabilitiesCache.cancel(callback);
            }
            mRequests.clear();
        }
    }
}
