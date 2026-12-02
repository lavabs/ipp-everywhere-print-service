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

package com.android.bips.ui

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.net.URL
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrinterIconLoaderTest {
    private val ipps = Uri.parse("ipps://print.example.com:443/ipp/print")
    private val ipp = Uri.parse("ipp://192.168.1.9:631/ipp/print")

    private fun allowed(icon: String, printer: Uri) = PrinterIconLoader.isAllowed(URL(icon), printer)

    @Test
    fun iconOnThePrintersOwnHost_isAllowed() {
        assertThat(allowed("https://print.example.com:443/icon.png", ipps)).isTrue()
        assertThat(allowed("https://PRINT.example.com/icon.png", ipps)).isTrue()
    }

    @Test
    fun iconOnAnotherHost_isRefused_soAPrinterCannotMakeUsContactOtherHosts() {
        assertThat(allowed("https://evil.example.net/icon.png", ipps)).isFalse()
        assertThat(allowed("https://127.0.0.1/icon.png", ipps)).isFalse()
        assertThat(allowed("https://169.254.169.254/latest/meta-data", ipps)).isFalse()
        assertThat(allowed("https://print.example.com.evil.net/icon.png", ipps)).isFalse()
    }

    @Test
    fun cleartextIcon_isOnlyAllowedForACleartextPrinter() {
        assertThat(allowed("http://print.example.com/icon.png", ipps)).isFalse()
        assertThat(allowed("http://192.168.1.9/icon.png", ipp)).isTrue()
    }

    @Test
    fun credentialsInTheUrl_areRefused() {
        assertThat(allowed("https://user:pw@print.example.com/icon.png", ipps)).isFalse()
    }

    @Test
    fun otherSchemes_areRefused() {
        assertThat(allowed("ftp://print.example.com/icon.png", ipps)).isFalse()
        assertThat(allowed("file:///data/data/x", ipps)).isFalse()
    }

    @Test
    fun garbageImageData_decodesToNull() {
        assertThat(PrinterIconLoader.decode(ByteArray(64) { 7 })).isNull()
    }
}
