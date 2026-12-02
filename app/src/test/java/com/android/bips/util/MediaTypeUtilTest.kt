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

package com.android.bips.util

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.bips.jni.MediaColReadySizeTypePair
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaTypeUtilTest {

    @Test
    fun getMediaTypeInt_null_returnsUnknown() {
        assertThat(MediaTypeUtil.getMediaTypeInt(null)).isEqualTo(MediaTypeUtil.MEDIA_UNKNOWN)
    }

    @Test
    fun getMediaTypeInt_auto_returnsAuto() {
        assertThat(MediaTypeUtil.getMediaTypeInt("auto")).isEqualTo(MediaTypeUtil.MEDIA_AUTO)
    }

    @Test
    fun getMediaTypeInt_stationery_returnsPlain() {
        assertThat(MediaTypeUtil.getMediaTypeInt("stationery")).isEqualTo(MediaTypeUtil.MEDIA_PLAIN)
    }

    @Test
    fun getMediaTypeInt_photographic_returnsPhoto() {
        assertThat(MediaTypeUtil.getMediaTypeInt("photographic"))
            .isEqualTo(MediaTypeUtil.MEDIA_PHOTO)
    }

    @Test
    fun getMediaTypeInt_glossy_returnsPhotoGlossy() {
        assertThat(MediaTypeUtil.getMediaTypeInt("photographic-glossy"))
            .isEqualTo(MediaTypeUtil.MEDIA_PHOTO_GLOSSY)
    }

    @Test
    fun getMediaTypeInt_transparency_returnsTransparency() {
        assertThat(MediaTypeUtil.getMediaTypeInt("transparency"))
            .isEqualTo(MediaTypeUtil.MEDIA_TRANSPARENCY)
    }

    @Test
    fun getMediaTypeInt_brochure_returnsBrochure() {
        assertThat(MediaTypeUtil.getMediaTypeInt("brochure-glossy"))
            .isEqualTo(MediaTypeUtil.MEDIA_BROCHURE_GLOSSY)
        assertThat(MediaTypeUtil.getMediaTypeInt("brochure-matte"))
            .isEqualTo(MediaTypeUtil.MEDIA_BROCHURE_MATTE)
    }

    @Test
    fun getMediaTypeInt_ironOn_returnsIronOn() {
        assertThat(MediaTypeUtil.getMediaTypeInt("iron-on")).isEqualTo(MediaTypeUtil.MEDIA_IRON_ON)
        assertThat(MediaTypeUtil.getMediaTypeInt("iron-on-mirror"))
            .isEqualTo(MediaTypeUtil.MEDIA_IRON_ON_MIRROR)
    }

    @Test
    fun getMediaTypeInt_disc_returnsPrintableCd() {
        assertThat(MediaTypeUtil.getMediaTypeInt("disc"))
            .isEqualTo(MediaTypeUtil.MEDIA_PRINTABLE_CD)
        assertThat(MediaTypeUtil.getMediaTypeInt("printable-cd"))
            .isEqualTo(MediaTypeUtil.MEDIA_PRINTABLE_CD)
    }

    @Test
    fun getMediaTypeInt_presentation_returnsPremiumPresentation() {
        assertThat(MediaTypeUtil.getMediaTypeInt("presentation"))
            .isEqualTo(MediaTypeUtil.MEDIA_PREMIUM_PRESENTATION)
        assertThat(MediaTypeUtil.getMediaTypeInt("stationery-presentation"))
            .isEqualTo(MediaTypeUtil.MEDIA_PREMIUM_PRESENTATION)
    }

    @Test
    fun getMediaTypeInt_unknown_returnsUnknown() {
        assertThat(MediaTypeUtil.getMediaTypeInt("some-random-type"))
            .isEqualTo(MediaTypeUtil.MEDIA_UNKNOWN)
    }

    @Test
    fun getMediaTypeInt_containsPhoto_returnsPhoto() {
        assertThat(MediaTypeUtil.getMediaTypeInt("photographic-satin"))
            .isEqualTo(MediaTypeUtil.MEDIA_PHOTO)
    }

    @Test
    fun getMediaTypeString_auto_returnsAuto() {
        assertThat(MediaTypeUtil.getMediaTypeString(MediaTypeUtil.MEDIA_AUTO)).isEqualTo("auto")
    }

    @Test
    fun getMediaTypeString_glossy_returnsGlossy() {
        assertThat(MediaTypeUtil.getMediaTypeString(MediaTypeUtil.MEDIA_PHOTO_GLOSSY))
            .isEqualTo("photographic-glossy")
    }

    @Test
    fun getMediaTypeString_photo_returnsPhotographic() {
        assertThat(MediaTypeUtil.getMediaTypeString(MediaTypeUtil.MEDIA_PHOTO))
            .isEqualTo("photographic")
        assertThat(MediaTypeUtil.getMediaTypeString(MediaTypeUtil.MEDIA_ADVANCED_PHOTO))
            .isEqualTo("photographic")
    }

    @Test
    fun getMediaTypeString_plain_returnsStationery() {
        assertThat(MediaTypeUtil.getMediaTypeString(MediaTypeUtil.MEDIA_PLAIN))
            .isEqualTo("stationery")
    }

    @Test
    fun getMediaTypeString_ironOn_returnsIronOn() {
        assertThat(MediaTypeUtil.getMediaTypeString(MediaTypeUtil.MEDIA_IRON_ON))
            .isEqualTo("iron-on")
        assertThat(MediaTypeUtil.getMediaTypeString(MediaTypeUtil.MEDIA_IRON_ON_MIRROR))
            .isEqualTo("iron-on-mirror")
    }

    @Test
    fun getMediaTypeString_disc_returnsDisc() {
        assertThat(MediaTypeUtil.getMediaTypeString(MediaTypeUtil.MEDIA_PRINTABLE_CD))
            .isEqualTo("disc")
    }

    @Test
    fun getMediaTypeString_presentation_returnsPresentation() {
        assertThat(MediaTypeUtil.getMediaTypeString(MediaTypeUtil.MEDIA_PREMIUM_PRESENTATION))
            .isEqualTo("presentation")
    }

    @Test
    fun getMediaTypeForPhoto_emptyCaps_returnsNull() {
        val result = MediaTypeUtil.getMediaTypeForPhoto(null, 10)
        assertThat(result).isNull()
    }

    @Test
    fun getMediaTypeForPhoto_singleType_returnsThatType() {
        val pairs = arrayOf(MediaColReadySizeTypePair(10, "photographic-glossy"))
        val result = MediaTypeUtil.getMediaTypeForPhoto(pairs, 10)
        assertThat(result).isEqualTo("photographic-glossy")
    }

    @Test
    fun getMediaTypeForPhoto_multipleTypesSameSize_returnsPreferred() {
        val pairs =
            arrayOf(
                MediaColReadySizeTypePair(10, "stationery"),
                MediaColReadySizeTypePair(10, "photographic-glossy"),
            )
        // photographic-glossy should be preferred over stationery for photo print
        val result = MediaTypeUtil.getMediaTypeForPhoto(pairs, 10)
        assertThat(result).isEqualTo("photographic-glossy")
    }
}
