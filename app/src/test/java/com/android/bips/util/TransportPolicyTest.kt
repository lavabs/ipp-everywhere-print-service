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

package com.android.bips.util

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.bips.util.PrinterAddress.Reach
import com.android.bips.util.TransportPolicy.Refusal
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransportPolicyTest {
    private fun schemes(uris: List<Uri>) = uris.map { it.scheme }.toSet()

    @Test
    fun ipps_isAlwaysAllowed() {
        for (reach in Reach.values()) {
            assertThat(TransportPolicy.isAllowed(reach, "ipps", false)).isTrue()
        }
    }

    @Test
    fun ipp_toRemoteCapable_isRefusedByDefault() {
        assertThat(TransportPolicy.isAllowed(Reach.REMOTE_CAPABLE, "ipp", false)).isFalse()
    }

    @Test
    fun ipp_toRemoteCapable_isAllowedOnlyWithTheExplicitSetting() {
        assertThat(TransportPolicy.isAllowed(Reach.REMOTE_CAPABLE, "ipp", true)).isTrue()
    }

    @Test
    fun ipp_toLocal_isAllowed() {
        assertThat(TransportPolicy.isAllowed(Reach.LOCAL, "ipp", false)).isTrue()
    }

    @Test
    fun otherSchemes_areRefused() {
        assertThat(TransportPolicy.isAllowed(Reach.LOCAL, "http", true)).isFalse()
        assertThat(TransportPolicy.isAllowed(Reach.LOCAL, "https", true)).isFalse()
        assertThat(TransportPolicy.isAllowed(Reach.LOCAL, null, true)).isFalse()
    }

    @Test
    fun mdnsPrinters_areLocalWhateverTheirAddress() {
        assertThat(TransportPolicy.reachOf("2001:db8::1", false)).isEqualTo(Reach.LOCAL)
        assertThat(TransportPolicy.reachOf("2001:db8::1", true)).isEqualTo(Reach.REMOTE_CAPABLE)
    }

    @Test
    fun uriCheck_usesTheManualFlag() {
        val uri = Uri.parse("ipp://203.0.113.7:631/ipp/print")
        assertThat(TransportPolicy.isAllowed(uri, true, false)).isFalse()
        assertThat(TransportPolicy.isAllowed(uri, false, false)).isTrue()
    }

    @Test
    fun schemelessAdd_toRemoteHost_tryOnlyEncryptedByDefault() {
        val c = TransportPolicy.candidates("print.example.com", null, -1, null, false)
        assertThat(c.encrypted).isNotEmpty()
        assertThat(c.cleartext).isEmpty()
        assertThat(schemes(c.encrypted)).containsExactly("ipps")
        assertThat(c.refusal).isEqualTo(Refusal.NONE)
    }

    @Test
    fun schemelessAdd_toLocalHost_triesEncryptedFirstThenCleartext() {
        val c = TransportPolicy.candidates("192.168.1.9", null, -1, null, false)
        assertThat(schemes(c.encrypted)).containsExactly("ipps")
        assertThat(schemes(c.cleartext)).containsExactly("ipp")
    }

    @Test
    fun schemelessAdd_toRemoteHost_withSetting_allowsCleartextAfterEncrypted() {
        val c = TransportPolicy.candidates("100.64.0.1", null, -1, null, true)
        assertThat(schemes(c.encrypted)).containsExactly("ipps")
        assertThat(schemes(c.cleartext)).containsExactly("ipp")
    }

    @Test
    fun explicitIpp_toRemoteHost_isRefusedWithAReason() {
        val c = TransportPolicy.candidates("print.example.com", "ipp", -1, null, false)
        assertThat(c.encrypted).isEmpty()
        assertThat(c.cleartext).isEmpty()
        assertThat(c.refusal).isEqualTo(Refusal.CLEARTEXT_TO_REMOTE)
    }

    @Test
    fun explicitIpps_onlyProducesIppsCandidates() {
        val c = TransportPolicy.candidates("192.168.1.9", "ipps", 443, "/printers/Q", false)
        assertThat(c.cleartext).isEmpty()
        assertThat(c.encrypted).containsExactly(Uri.parse("ipps://192.168.1.9:443/printers/Q"))
    }

    @Test
    fun unsupportedScheme_isRefused() {
        val c = TransportPolicy.candidates("print.example.com", "http", -1, null, true)
        assertThat(c.refusal).isEqualTo(Refusal.UNSUPPORTED_SCHEME)
        assertThat(c.encrypted).isEmpty()
        assertThat(c.cleartext).isEmpty()
    }

    @Test
    fun givenPortAndPath_areKept() {
        val c = TransportPolicy.candidates("print.example.com", null, 8631, "/p/q", false)
        assertThat(c.encrypted).containsExactly(Uri.parse("ipps://print.example.com:8631/p/q"))
    }
}
