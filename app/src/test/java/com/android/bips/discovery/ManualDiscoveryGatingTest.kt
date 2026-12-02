/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.bips.discovery

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.bips.BuiltInPrintService
import com.android.bips.ipp.CapabilitiesCache
import com.android.bips.jni.LocalPrinterCapabilities
import com.android.bips.util.NetworkMonitor
import com.android.bips.util.PrintServiceSettings
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock

@RunWith(AndroidJUnit4::class)
class ManualDiscoveryGatingTest {
    private val wifiOnly = NetworkMonitor.State(true, false)
    private val cellularOnly = NetworkMonitor.State(false, true)
    private val wifiAndCellular = NetworkMonitor.State(true, true)
    private val offline = NetworkMonitor.State.NONE

    private lateinit var context: Context
    private lateinit var settings: PrintServiceSettings
    private lateinit var discovery: ManualDiscovery
    private lateinit var listener: NetworkMonitor.Listener
    private val probed = mutableListOf<Uri>()
    private val found = mutableListOf<Uri>()
    private val lost = mutableListOf<Uri>()
    private var probesSucceed = true

    private val remote = DiscoveredPrinter(null, "Remote", Uri.parse("ipps://print.example.com:443/printers/Q"), null, true)
    private val tailnet = DiscoveredPrinter(null, "Tailnet", Uri.parse("ipps://100.64.0.10:631/printers/Q"), null, true)
    private val lan = DiscoveredPrinter(null, "Lan", Uri.parse("ipps://192.168.1.9:631/ipp/print"), null, true)
    private val lanLocalName = DiscoveredPrinter(null, "Dot", Uri.parse("ipp://printer.local:631/ipp/print"), null, true)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        settings = PrintServiceSettings(context)

        val cache = mock<CapabilitiesCache> {
            on { request(any(), any(), any()) } doAnswer { invocation ->
                val printer = invocation.getArgument<DiscoveredPrinter>(0)
                val cb = invocation.getArgument<CapabilitiesCache.OnLocalPrinterCapabilities>(2)
                probed.add(printer.path)
                cb.onCapabilities(if (probesSucceed) LocalPrinterCapabilities().also { it.isSupported = true } else null)
            }
        }
        val monitor = mock<NetworkMonitor>()
        val cacheDir = File(context.cacheDir, "gating-" + System.nanoTime()).also { it.mkdirs() }
        val service = mock<BuiltInPrintService> {
            on { getCacheDir() } doReturn cacheDir
            on { getCapabilitiesCache() } doReturn cache
            on { getNetworkMonitor() } doReturn monitor
            on { getSettings() } doReturn settings
        }
        discovery = ManualDiscovery(service)
        for (p in listOf(remote, tailnet, lan, lanLocalName)) discovery.addSavedPrinter(p)

        discovery.start(object : Discovery.Listener {
            override fun onPrinterFound(printer: DiscoveredPrinter) { found.add(printer.path) }
            override fun onPrinterLost(printer: DiscoveredPrinter) { lost.add(printer.path) }
        })
        val captor = argumentCaptor<NetworkMonitor.Listener>()
        org.mockito.kotlin.verify(monitor).addListener(captor.capture())
        listener = captor.firstValue
    }

    private fun send(state: NetworkMonitor.State) = listener.onNetworkStateChanged(state)

    @Test
    fun wifiUp_everySavedPrinterIsProbedAndPublished() {
        send(wifiOnly)
        assertThat(found).containsExactly(remote.path, tailnet.path, lan.path, lanLocalName.path)
    }

    @Test
    fun cellularOnly_onlyRemoteCapablePrintersAreProbedAndPublished() {
        send(cellularOnly)
        assertThat(probed).containsExactly(remote.path, tailnet.path)
        assertThat(found).containsExactly(remote.path, tailnet.path)
    }

    @Test
    fun cellularOnly_localPrintersAreNeverProbed() {
        send(cellularOnly)
        assertThat(probed).doesNotContain(lan.path)
        assertThat(probed).doesNotContain(lanLocalName.path)
    }

    @Test
    fun networkLostEntirely_allPrintersAreLost() {
        send(wifiAndCellular)
        send(offline)
        assertThat(lost).containsExactly(remote.path, tailnet.path, lan.path, lanLocalName.path)
    }

    @Test
    fun wifiLostButCellularRemains_onlyLocalPrintersAreLost() {
        send(wifiAndCellular)
        send(cellularOnly)
        assertThat(lost).containsExactly(lan.path, lanLocalName.path)
    }

    @Test
    fun wifiComesUpAfterCellular_localPrintersAppearAndRemoteOnesAreNotDuplicated() {
        send(cellularOnly)
        probed.clear()
        found.clear()
        send(wifiAndCellular)
        assertThat(probed).containsExactly(lan.path, lanLocalName.path)
        assertThat(found).containsExactly(lan.path, lanLocalName.path)
    }

    @Test
    fun repeatedIdenticalState_doesNotReprobePublishedPrinters() {
        send(cellularOnly)
        probed.clear()
        send(cellularOnly)
        assertThat(probed).isEmpty()
    }

    @Test
    fun failedProbe_doesNotPublish() {
        probesSucceed = false
        send(cellularOnly)
        assertThat(found).isEmpty()
    }

    @Test
    fun cleartextRemotePrinter_isNeverProbedUnlessTheSettingIsOn() {
        val plain = DiscoveredPrinter(null, "Plain", Uri.parse("ipp://203.0.113.7:631/ipp/print"), null, true)
        discovery.addSavedPrinter(plain)
        send(cellularOnly)
        assertThat(probed).doesNotContain(plain.path)

        settings.setAllowRemoteCleartext(true)
        probed.clear()
        send(NetworkMonitor.State(false, true).let { NetworkMonitor.State(false, true) })
        send(offline)
        send(cellularOnly)
        assertThat(probed).contains(plain.path)
    }
}
