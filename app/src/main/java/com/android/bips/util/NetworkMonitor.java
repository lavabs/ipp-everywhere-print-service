/*
 * Copyright (C) 2016 The Android Open Source Project
 * Modified 2026 by LavaBS: tracks internet-capable networks as well as Wi-Fi/Ethernet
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

package com.android.bips.util;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.util.Log;

import androidx.annotation.NonNull;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Reports two independent facts about connectivity:
 * <ul>
 * <li>{@link State#localConnected}: a Wi-Fi or Ethernet network is up, so printers on the local
 * link can be reached;</li>
 * <li>{@link State#internetConnected}: some network that provides validated internet access is
 * up (Wi-Fi, Ethernet, cellular or VPN), so a printer with a remote-capable address can be
 * reached.</li>
 * </ul>
 */
public class NetworkMonitor {
    private static final String TAG = NetworkMonitor.class.getSimpleName();
    private static final boolean DEBUG = false;

    /** Immutable snapshot of connectivity. */
    public static final class State {
        public static final State NONE = new State(false, false);

        public final boolean localConnected;
        public final boolean internetConnected;

        public State(boolean localConnected, boolean internetConnected) {
            this.localConnected = localConnected;
            this.internetConnected = internetConnected;
        }

        /** True if any usable network exists. */
        public boolean anyConnected() {
            return localConnected || internetConnected;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof State)) {
                return false;
            }
            State other = (State) o;
            return localConnected == other.localConnected
                    && internetConnected == other.internetConnected;
        }

        @Override
        public int hashCode() {
            return Objects.hash(localConnected, internetConnected);
        }

        @Override
        public String toString() {
            return "State{local=" + localConnected + ", internet=" + internetConnected + "}";
        }
    }

    /** Communicate changes to the connectivity state */
    public interface Listener {
        /** Called with the current state when a listener is added and whenever it changes */
        void onNetworkStateChanged(State state);
    }

    private final List<Listener> mListeners = new CopyOnWriteArrayList<>();
    private final ConnectivityManager mConnectivityManager;
    private final Set<Network> mLocalNetworks = new HashSet<>();
    private final Set<Network> mInternetNetworks = new HashSet<>();
    private State mState = State.NONE;
    private boolean mRegistered = false;

    private final ConnectivityManager.NetworkCallback mLocalCallback =
            new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(@NonNull Network network) {
                    synchronized (NetworkMonitor.this) {
                        mLocalNetworks.add(network);
                    }
                    update();
                }

                @Override
                public void onLost(@NonNull Network network) {
                    synchronized (NetworkMonitor.this) {
                        mLocalNetworks.remove(network);
                    }
                    update();
                }
            };

    private final ConnectivityManager.NetworkCallback mInternetCallback =
            new ConnectivityManager.NetworkCallback() {
                @Override
                public void onCapabilitiesChanged(@NonNull Network network,
                        @NonNull NetworkCapabilities capabilities) {
                    boolean usable = capabilities.hasCapability(
                            NetworkCapabilities.NET_CAPABILITY_INTERNET)
                            && capabilities.hasCapability(
                            NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                    synchronized (NetworkMonitor.this) {
                        if (usable) {
                            mInternetNetworks.add(network);
                        } else {
                            mInternetNetworks.remove(network);
                        }
                    }
                    update();
                }

                @Override
                public void onLost(@NonNull Network network) {
                    synchronized (NetworkMonitor.this) {
                        mInternetNetworks.remove(network);
                    }
                    update();
                }
            };

    /** Create a monitor. No system callbacks are registered until the first listener is added. */
    public NetworkMonitor(ConnectivityManager connectivityManager) {
        mConnectivityManager = connectivityManager;
    }

    /**
     * Add a listener, which is called immediately with the current state if it is known, and
     * again after every change. System callbacks are registered while any listener is present.
     */
    public synchronized void addListener(@NonNull Listener listener) {
        if (mListeners.contains(listener)) {
            return;
        }
        mListeners.add(listener);
        if (!mRegistered && mConnectivityManager != null) {
            mRegistered = true;
            NetworkRequest local = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                    .build();
            mConnectivityManager.registerNetworkCallback(local, mLocalCallback);
            NetworkRequest internet = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
            mConnectivityManager.registerNetworkCallback(internet, mInternetCallback);
        }
        listener.onNetworkStateChanged(mState);
    }

    /** Remove a listener; callbacks are unregistered when the last one is removed. */
    public synchronized void removeListener(@NonNull Listener listener) {
        mListeners.remove(listener);
        if (mListeners.isEmpty() && mRegistered) {
            mRegistered = false;
            mConnectivityManager.unregisterNetworkCallback(mLocalCallback);
            mConnectivityManager.unregisterNetworkCallback(mInternetCallback);
            mLocalNetworks.clear();
            mInternetNetworks.clear();
            mState = State.NONE;
        }
    }

    /** Return the last known state (NONE before any callback has arrived). */
    public synchronized State getState() {
        return mState;
    }

    private void update() {
        State state;
        synchronized (this) {
            state = new State(!mLocalNetworks.isEmpty(), !mInternetNetworks.isEmpty());
            if (state.equals(mState)) {
                return;
            }
            mState = state;
        }
        if (DEBUG) Log.d(TAG, "Network state " + state);
        for (Listener listener : mListeners) {
            listener.onNetworkStateChanged(state);
        }
    }
}
