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

import com.android.bips.ipp.TestCertificates
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HostnameMatcherTest {
    private val leaf = TestCertificates.parse(TestCertificates.LEAF)
    private val ip = TestCertificates.parse(TestCertificates.IP_ONLY)
    private val noSan = TestCertificates.parse(TestCertificates.NO_SAN)

    @Test
    fun exactName_matches_caseInsensitively() {
        assertThat(HostnameMatcher.matches(leaf, "print.example.com")).isTrue()
        assertThat(HostnameMatcher.matches(leaf, "PRINT.Example.COM")).isTrue()
        assertThat(HostnameMatcher.matches(leaf, "print.example.com.")).isTrue()
    }

    @Test
    fun otherName_doesNotMatch() {
        assertThat(HostnameMatcher.matches(leaf, "other.example.com")).isFalse()
        assertThat(HostnameMatcher.matches(leaf, "print.example.com.evil.net")).isFalse()
        assertThat(HostnameMatcher.matches(leaf, "xprint.example.com")).isFalse()
    }

    @Test
    fun wildcard_matchesExactlyOneLabel() {
        assertThat(HostnameMatcher.matches(leaf, "printer.tail.example.net")).isTrue()
        assertThat(HostnameMatcher.matches(leaf, "a.b.tail.example.net")).isFalse()
        assertThat(HostnameMatcher.matches(leaf, "tail.example.net")).isFalse()
    }

    @Test
    fun wildcardRules() {
        assertThat(HostnameMatcher.dnsMatches("*.example.com", "a.example.com")).isTrue()
        assertThat(HostnameMatcher.dnsMatches("*.com", "example.com")).isFalse()
        assertThat(HostnameMatcher.dnsMatches("f*.example.com", "foo.example.com")).isFalse()
        assertThat(HostnameMatcher.dnsMatches("*.*.example.com", "a.b.example.com")).isFalse()
        assertThat(HostnameMatcher.dnsMatches("a.*.example.com", "a.b.example.com")).isFalse()
        assertThat(HostnameMatcher.dnsMatches("*", "a")).isFalse()
        assertThat(HostnameMatcher.dnsMatches("", "")).isFalse()
    }

    @Test
    fun ipLiteral_matchesOnlyAnIpAddressEntry() {
        assertThat(HostnameMatcher.matches(leaf, "100.64.0.1")).isTrue()
        assertThat(HostnameMatcher.matches(leaf, "100.64.0.2")).isFalse()
        assertThat(HostnameMatcher.matches(ip, "100.64.0.10")).isTrue()
        assertThat(HostnameMatcher.matches(ip, "fd7a:115c:a1e0::2")).isTrue()
        assertThat(HostnameMatcher.matches(ip, "[fd7a:115c:a1e0::2]")).isTrue()
        assertThat(HostnameMatcher.matches(ip, "fd7a:115c:a1e0:0:0:0:0:2")).isTrue()
        assertThat(HostnameMatcher.matches(ip, "fd7a:115c:a1e0::3")).isFalse()
    }

    @Test
    fun dnsName_neverMatchesAnIpEntry() {
        assertThat(HostnameMatcher.matches(ip, "print.example.com")).isFalse()
    }

    @Test
    fun noSubjectAlternativeName_neverMatches_noCommonNameFallback() {
        assertThat(HostnameMatcher.matches(noSan, "print.example.com")).isFalse()
    }

    @Test
    fun degenerateHosts_neverMatch() {
        assertThat(HostnameMatcher.matches(leaf, "")).isFalse()
        assertThat(HostnameMatcher.matches(leaf, "999.1.1.1")).isFalse()
    }
}
