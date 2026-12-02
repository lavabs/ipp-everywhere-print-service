/*
 * Copyright (C) 2026 The Android Open Source Project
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

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.bips.jni.MediaColReadySizeTypePair
import com.android.bips.util.MediaTypeUtil
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StartJobTaskTest {

    @Test
    fun getMediaTypeOld_photoSupported_returnsBestPhoto() {
        val supported =
            intArrayOf(
                MediaTypeUtil.MEDIA_PLAIN,
                MediaTypeUtil.MEDIA_PHOTO,
                MediaTypeUtil.MEDIA_PHOTO_GLOSSY,
            )
        // Should select GLOSSY (10) over PHOTO (2) as it is higher value
        val result = StartJobTask.getMediaTypeOld(supported, true)
        assertThat(result).isEqualTo("photographic-glossy")
    }

    @Test
    fun getMediaTypeOld_notPhoto_returnsStationery() {
        val supported = intArrayOf(MediaTypeUtil.MEDIA_PLAIN, MediaTypeUtil.MEDIA_PHOTO_GLOSSY)
        val result = StartJobTask.getMediaTypeOld(supported, false)
        assertThat(result).isEqualTo("stationery")
    }

    @Test
    fun getMediaTypeOld_autoSupported_returnsAuto() {
        val supported = intArrayOf(MediaTypeUtil.MEDIA_PLAIN, MediaTypeUtil.MEDIA_AUTO)
        val result = StartJobTask.getMediaTypeOld(supported, true)
        assertThat(result).isEqualTo("auto")
    }

    @Test
    fun getMediaTypeNew_autoSupported_returnsAuto() {
        val supported = intArrayOf(MediaTypeUtil.MEDIA_PLAIN, MediaTypeUtil.MEDIA_AUTO)
        val result = StartJobTask.getMediaTypeNew(supported, true, null, 10)
        assertThat(result).isEqualTo("auto")
    }

    @Test
    fun getMediaTypeNew_photoSupported_mediaColReadyEmpty_fallsBackToOld() {
        val supported = intArrayOf(MediaTypeUtil.MEDIA_PLAIN, MediaTypeUtil.MEDIA_PHOTO_GLOSSY)
        // mediaColReady is empty, should fallback to legacy best photo type (glossy)
        val result = StartJobTask.getMediaTypeNew(supported, true, null, 10)
        assertThat(result).isEqualTo("photographic-glossy")
    }

    @Test
    fun getMediaTypeNew_photoSupported_mediaColReadyHasMatch_returnsMatch() {
        val supported = intArrayOf(MediaTypeUtil.MEDIA_PLAIN, MediaTypeUtil.MEDIA_PHOTO_GLOSSY)
        val pairs = arrayOf(MediaColReadySizeTypePair(10, "photographic-matte"))
        // mediaColReady has match for size 10, should use it
        val result = StartJobTask.getMediaTypeNew(supported, true, pairs, 10)
        assertThat(result).isEqualTo("photographic-matte")
    }

    @Test
    fun getMediaTypeNew_notPhoto_returnsStationery() {
        val supportedTypes = intArrayOf(MediaTypeUtil.MEDIA_PLAIN, MediaTypeUtil.MEDIA_PHOTO_GLOSSY)
        val result = StartJobTask.getMediaTypeNew(supportedTypes, false, null, 10)
        assertThat(result).isEqualTo("stationery")
    }
}
