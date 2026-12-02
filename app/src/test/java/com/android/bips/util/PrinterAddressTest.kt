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

import com.android.bips.util.PrinterAddress.Reach
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PrinterAddressTest {
    private val remote = Reach.REMOTE_CAPABLE
    private val local = Reach.LOCAL

    private fun check(expected: Reach, vararg hosts: String) {
        for (host in hosts) {
            assertThat(PrinterAddress.classify(host)).isEqualTo(expected)
        }
    }

    @Test
    fun publicNames_areRemoteCapable() =
        check(remote, "print.example.com", "printer.corp.example.org", "a.b.c.d.example.net")

    @Test
    fun globalUnicastAddresses_areRemoteCapable() =
        check(remote, "203.0.113.7", "8.8.8.8", "2001:db8::1", "2a00:1450::1")

    @Test
    fun cgnatAndTailscale_areRemoteCapable() =
        check(remote, "100.64.0.1", "100.127.255.254", "100.100.100.100", "fd7a:115c:a1e0::2",
            "fd7a:115c:a1e0:ab12:4843:cd96:6258:1")

    @Test
    fun justOutsideCgnat_isPublic() = check(remote, "100.63.255.255", "100.128.0.0")

    @Test
    fun privateAndLinkLocalIpv4_areLocal() = check(
        local, "10.1.2.3", "172.16.0.5", "172.31.255.255", "192.168.1.9", "169.254.1.1",
        "127.0.0.1", "0.0.0.0", "224.0.0.251", "255.255.255.255", "240.0.0.1"
    )

    @Test
    fun justOutsideRfc1918_isPublic() = check(remote, "172.15.0.1", "172.32.0.1", "192.167.1.1")

    @Test
    fun nonTailscaleIpv6_isLocal() =
        check(local, "fd00::1", "fe80::1", "::1", "::", "ff02::fb", "fc00::1")

    @Test
    fun ipv4MappedIpv6_followsTheIpv4Rules() =
        check(local, "::ffff:192.168.1.1") .also { check(remote, "::ffff:8.8.8.8") }

    @Test
    fun singleLabelAndLocalSuffixes_areLocal() = check(
        local, "printer", "printer.local", "printer.lan", "printer.home.arpa", "printer.internal",
        "x.localdomain", "x.intranet", "x.corp", "x.home", "x.private", "localhost",
        "x.localhost", "1.0.0.127.in-addr.arpa"
    )

    @Test
    fun localSuffixMatchesWholeLabelsOnly() = check(remote, "notlocal.example.com", "my.corpus.io")

    @Test
    fun uppercaseTrailingDotAndBrackets_areNormalised() {
        check(remote, "PRINT.Example.COM", "print.example.com.", "[2001:db8::1]", "  print.example.com ")
        check(local, "PRINTER.LOCAL", "printer.local.", "[fe80::1]", "[fd7a:115c:a1e0::2").also {
            // an unbalanced bracket is malformed, so it is conservative
            assertThat(PrinterAddress.classify("[fd7a:115c:a1e0::2")).isEqualTo(local)
        }
    }

    @Test
    fun legacyIpv4Spellings_areLocal() =
        check(local, "127.1", "2130706433", "0x7f.0.0.1", "0177.0.0.1", "1.2.3", "1.2.3.4.5")

    @Test
    fun malformedInput_isLocalAndNeverThrows() = check(
        local, "", " ", ".", "..", "a..b.com", "-a.example.com", "a-.example.com", "exa mple.com",
        "ex\u00e4mple.com", "host/path.example.com", "host:631", "1.2.3.256", "fe80::1%wlan0",
        "2001:db8::g", ":::", "[]", "a".repeat(300) + ".example.com",
        "a".repeat(64) + ".example.com"
    )

    @Test
    fun nullHost_isLocal() {
        assertThat(PrinterAddress.classify(null)).isEqualTo(local)
    }
}
