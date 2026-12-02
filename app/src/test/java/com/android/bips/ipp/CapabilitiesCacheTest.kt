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

package com.android.bips.ipp

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.bips.BuiltInPrintService
import com.android.bips.discovery.DiscoveredPrinter
import com.android.bips.jni.LocalPrinterCapabilities
import com.android.bips.util.NetworkMonitor
import com.android.bips.util.PrintServiceSettings
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

@RunWith(AndroidJUnit4::class)
class CapabilitiesCacheTest {
    private val requested = mutableListOf<Pair<Uri, Long>>()
    private lateinit var cache: CapabilitiesCache
    private lateinit var settings: PrintServiceSettings
    private lateinit var listener: NetworkMonitor.Listener

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        settings = PrintServiceSettings(context)
        val backend = object : CapabilitiesBackend {
            override fun getCapabilities(
                uri: Uri,
                timeout: Long,
                highPriority: Boolean,
                consumer: java.util.function.Consumer<LocalPrinterCapabilities>,
            ): GetCapabilitiesTask? {
                requested.add(uri to timeout)
                return null
            }
        }
        val monitor = mock<NetworkMonitor>()
        val store = mock<CertificateStore>()
        val service = mock<BuiltInPrintService> {
            on { getNetworkMonitor() } doReturn monitor
            on { getSettings() } doReturn settings
            on { getCertificateStore() } doReturn store
        }
        cache = CapabilitiesCache(service, backend, CapabilitiesCache.DEFAULT_MAX_CONCURRENT)
        val captor = argumentCaptor<NetworkMonitor.Listener>()
        verify(monitor).addListener(captor.capture())
        listener = captor.firstValue
    }

    private fun printer(uri: String, manual: Boolean = true) =
        DiscoveredPrinter(null, "P", Uri.parse(uri), null, manual)

    private fun timeoutOfFirstRequest(p: DiscoveredPrinter): Long {
        cache.request(p, false) {}
        assertThat(requested.map { it.first }).containsExactly(p.path)
        return requested.single().second
    }

    @Test
    fun remoteCapablePrinter_usesTheLongerFirstPassTimeout() {
        assertThat(timeoutOfFirstRequest(printer("ipps://print.example.com:443/ipp/print"))).isEqualTo(3000L)
    }

    @Test
    fun cgnatPrinter_usesTheLongerFirstPassTimeout() {
        assertThat(timeoutOfFirstRequest(printer("ipps://100.64.0.10:631/ipp/print"))).isEqualTo(3000L)
    }

    @Test
    fun localPrinter_keepsTheUpstreamFirstPassTimeout() {
        assertThat(timeoutOfFirstRequest(printer("ipps://192.168.1.9:631/ipp/print"))).isEqualTo(500L)
    }

    @Test
    fun mdnsPrinterWithGlobalAddress_keepsTheUpstreamFirstPassTimeout() {
        assertThat(timeoutOfFirstRequest(printer("ipps://[2001:db8::1]:631/ipp/print", manual = false))).isEqualTo(500L)
    }

    @Test
    fun highPriorityRequest_usesTheSecondPassTimeout() {
        val p = printer("ipps://print.example.com:443/ipp/print")
        cache.request(p, true) {}
        assertThat(requested.single().second).isEqualTo(8000L)
    }

    @Test
    fun cleartextToRemote_isRefusedWithoutContactingThePrinter() {
        var result: LocalPrinterCapabilities? = LocalPrinterCapabilities()
        var called = false
        cache.request(printer("ipp://print.example.com:631/ipp/print"), false) {
            called = true
            result = it
        }
        assertThat(called).isTrue()
        assertThat(result).isNull()
        assertThat(requested).isEmpty()
    }

    @Test
    fun cleartextToRemote_isAllowedWhenTheSettingIsOn() {
        settings.setAllowRemoteCleartext(true)
        val p = printer("ipp://print.example.com:631/ipp/print")
        cache.request(p, false) {}
        assertThat(requested.map { it.first }).containsExactly(p.path)
    }
}
