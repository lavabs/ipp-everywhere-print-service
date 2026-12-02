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

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CertificateStoreTest {
    private lateinit var dir: File
    private val key1 = ByteArray(32) { 1 }
    private val key2 = ByteArray(32) { 2 }

    @Before
    fun setUp() {
        dir = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "pins-" + System.nanoTime())
        dir.mkdirs()
    }

    @Test
    fun emptyStore_hasNoPins() {
        assertThat(CertificateStore(dir).get("print.example.com", 443)).isNull()
    }

    @Test
    fun pin_isReturnedAndPersisted() {
        CertificateStore(dir).pin("Print.Example.COM", 443, key1, byteArrayOf(9), "urn:uuid:1")
        val reloaded = CertificateStore(dir).get("print.example.com", 443)!!
        assertThat(reloaded.spkiSha256).isEqualTo(key1)
        assertThat(reloaded.certificate).isEqualTo(byteArrayOf(9))
        assertThat(reloaded.uuid).isEqualTo("urn:uuid:1")
    }

    @Test
    fun pinsAreKeyedByHostAndPort() {
        val store = CertificateStore(dir)
        store.pin("print.example.com", 443, key1, null, null)
        assertThat(store.get("print.example.com", 631)).isNull()
        assertThat(store.get("other.example.com", 443)).isNull()
        assertThat(store.get("print.example.com.", 443)).isNotNull()
    }

    @Test
    fun aUuidCannotBorrowAnotherEndpointsPin() {
        val store = CertificateStore(dir)
        store.pin("a.example.com", 631, key1, null, "urn:uuid:1")
        // A different host claiming the same UUID has no pin of its own
        assertThat(store.get("evil.example.net", 631)).isNull()
        assertThat(store.hasPinForUuid("urn:uuid:1")).isTrue()
        assertThat(store.hasPinForUuid("urn:uuid:2")).isFalse()
        assertThat(store.hasPinForUuid(null)).isFalse()
    }

    @Test
    fun rePinning_replacesTheKey() {
        val store = CertificateStore(dir)
        store.pin("a.example.com", 631, key1, null, "urn:uuid:1")
        store.pin("a.example.com", 631, key2, null, null)
        assertThat(store.get("a.example.com", 631)!!.spkiSha256).isEqualTo(key2)
        assertThat(store.get("a.example.com", 631)!!.uuid).isEqualTo("urn:uuid:1")
    }

    @Test
    fun setUuid_associatesAnExistingPin() {
        val store = CertificateStore(dir)
        store.pin("a.example.com", 631, key1, null, null)
        store.setUuid("a.example.com", 631, "urn:uuid:7")
        assertThat(CertificateStore(dir).hasPinForUuid("urn:uuid:7")).isTrue()
    }

    @Test
    fun remove_forgetsThePin() {
        val store = CertificateStore(dir)
        store.pin("a.example.com", 631, key1, null, null)
        store.remove("a.example.com", 631)
        assertThat(CertificateStore(dir).get("a.example.com", 631)).isNull()
    }

    @Test
    fun corruptFile_isIgnoredNotTrusted() {
        File(dir, "certificate-pins.json").writeText("{ not json")
        assertThat(CertificateStore(dir).getAll()).isEmpty()
    }

    @Test
    fun entriesWithAWrongSizedKeyAreDropped() {
        File(dir, "certificate-pins.json").writeText(
            """{"pins":[{"host":"a.example.com","port":631,"spki":"AAAA","pinned":1}]}"""
        )
        assertThat(CertificateStore(dir).get("a.example.com", 631)).isNull()
    }
}
