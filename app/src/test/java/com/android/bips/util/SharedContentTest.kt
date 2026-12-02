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

package com.android.bips.util

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedContentTest {
    @Test
    fun contentUri_isAcceptable() {
        assertThat(SharedContent.isAcceptable(Uri.parse("content://com.example.files/doc/1"))).isTrue()
        assertThat(SharedContent.isAcceptable(Uri.parse("CONTENT://com.example.files/doc/1"))).isTrue()
    }

    @Test
    fun fileAndResourceUris_areRefused_soOurOwnPrivateFilesCannotBeRead() {
        assertThat(SharedContent.isAcceptable(Uri.parse("file:///data/user/0/com.lavabs.ippeverywhere/files/certificate-pins.json"))).isFalse()
        assertThat(SharedContent.isAcceptable(Uri.parse("android.resource://com.lavabs.ippeverywhere/1"))).isFalse()
        assertThat(SharedContent.isAcceptable(Uri.parse("http://example.com/a.pdf"))).isFalse()
    }

    @Test
    fun nullOrSchemeless_isRefused() {
        assertThat(SharedContent.isAcceptable(null)).isFalse()
        assertThat(SharedContent.isAcceptable(Uri.parse("/sdcard/a.pdf"))).isFalse()
    }
}
