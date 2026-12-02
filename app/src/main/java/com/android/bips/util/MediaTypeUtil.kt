/*
 * Copyright (C) 2026 The Android Open Source Project
 * Copyright (C) 2026 Mopria Alliance, Inc.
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

import com.android.bips.jni.MediaColReadySizeTypePair

object MediaTypeUtil {

    const val MEDIA_PLAIN = 0
    const val MEDIA_SPECIAL = 1
    const val MEDIA_PHOTO = 2
    const val MEDIA_TRANSPARENCY = 3
    const val MEDIA_IRON_ON = 4
    const val MEDIA_IRON_ON_MIRROR = 5
    const val MEDIA_ADVANCED_PHOTO = 6
    const val MEDIA_FAST_TRANSPARENCY = 7
    const val MEDIA_BROCHURE_GLOSSY = 8
    const val MEDIA_BROCHURE_MATTE = 9
    const val MEDIA_PHOTO_GLOSSY = 10
    const val MEDIA_PHOTO_MATTE = 11
    const val MEDIA_PREMIUM_PHOTO = 12
    const val MEDIA_OTHER_PHOTO = 13
    const val MEDIA_PRINTABLE_CD = 14
    const val MEDIA_PREMIUM_PRESENTATION = 15
    const val MEDIA_AUTO = 98
    const val MEDIA_UNKNOWN = 99

    fun getMediaTypeInt(mediaTypeStr: String?): Int {
        if (mediaTypeStr == null) return MEDIA_UNKNOWN
        return when (mediaTypeStr) {
            "auto" -> MEDIA_AUTO
            "stationery" -> MEDIA_PLAIN
            "stationery-coated" -> MEDIA_SPECIAL
            "photographic" -> MEDIA_PHOTO
            "transparency" -> MEDIA_TRANSPARENCY
            "envelope" -> MEDIA_SPECIAL
            "cardstock" -> MEDIA_SPECIAL
            "labels" -> MEDIA_SPECIAL
            "photographic-glossy" -> MEDIA_PHOTO_GLOSSY
            "photographic-matte" -> MEDIA_PHOTO_MATTE
            "brochure-glossy" -> MEDIA_BROCHURE_GLOSSY
            "brochure-matte" -> MEDIA_BROCHURE_MATTE
            "iron-on" -> MEDIA_IRON_ON
            "iron-on-mirror" -> MEDIA_IRON_ON_MIRROR
            "disc" -> MEDIA_PRINTABLE_CD
            "printable-cd" -> MEDIA_PRINTABLE_CD
            "presentation" -> MEDIA_PREMIUM_PRESENTATION
            "stationery-presentation" -> MEDIA_PREMIUM_PRESENTATION
            else -> {
                if (mediaTypeStr.contains("photo")) {
                    MEDIA_PHOTO
                } else if (mediaTypeStr.contains("transparency")) {
                    MEDIA_TRANSPARENCY
                } else {
                    MEDIA_UNKNOWN
                }
            }
        }
    }

    fun getMediaTypeString(mediaType: Int): String {
        return when (mediaType) {
            MEDIA_AUTO -> "auto"
            MEDIA_PHOTO_GLOSSY -> "photographic-glossy"
            MEDIA_PHOTO -> "photographic"
            MEDIA_ADVANCED_PHOTO -> "photographic"
            MEDIA_PHOTO_MATTE -> "photographic-matte"
            MEDIA_PREMIUM_PHOTO -> "photographic-glossy"
            MEDIA_OTHER_PHOTO -> "photographic"
            MEDIA_IRON_ON -> "iron-on"
            MEDIA_IRON_ON_MIRROR -> "iron-on-mirror"
            MEDIA_PRINTABLE_CD -> "disc"
            MEDIA_PREMIUM_PRESENTATION -> "presentation"
            else -> "stationery"
        }
    }

    private val preferredPhotoOrder =
        listOf(
            "photographic",
            "photographic-matte",
            "photographic-satin",
            "photographic-glossy",
            "photographic-semi-gloss",
            "photographic-high-gloss",
            "photographic-archival",
            "photographic-film",
        )

    private val preferredCardstockOrder =
        listOf(
            "cardstock",
            "cardstock-coated",
            "cardstock-heavyweight",
            "cardstock-heavyweight-coated",
            "cardstock-lightweight",
            "cardstock-lightweight-coated",
        )

    private val preferredStationeryOrder =
        listOf(
            "stationery",
            "stationery-bond",
            "stationery-inkjet",
            "stationery-coated",
            "stationery-heavyweight",
            "stationery-heavyweight-coated",
            "stationery-cotton",
            "stationery-fine",
            "stationery-lightweight",
            "stationery-archival",
            "stationery-letterhead",
            "stationery-preprinted",
            "stationery-prepunched",
            "stationery-colored",
        )

    private val preferredLabelsOrder =
        listOf(
            "labels",
            "labels-permanent",
            "labels-inkjet",
            "labels-matte",
            "labels-satin",
            "labels-glossy",
            "labels-semi-gloss",
            "labels-high-gloss",
            "labels-colored",
            "labels-security",
        )

    private val preferredEnvelopeOrder = listOf("envelope")
    private val preferredTransparencyOrder = listOf("transparency")

    private fun getPreferredMediaType(givenList: List<String>): String? =
        listOf(
                preferredPhotoOrder to "photo",
                preferredCardstockOrder to "cardstock",
                preferredStationeryOrder to "stationery",
                preferredLabelsOrder to "labels",
                preferredEnvelopeOrder to "envelope",
                preferredTransparencyOrder to "transparency",
            )
            .firstNotNullOfOrNull { (preferredOrder, keyword) ->
                preferredOrder.firstOrNull { it in givenList }
                    ?: givenList.firstOrNull { it.contains(keyword) }
            }

    fun getMediaTypeForPhoto(
        mediaColReadyArray: Array<MediaColReadySizeTypePair>?,
        mediaSize: Int,
    ): String? {
        if (mediaColReadyArray.isNullOrEmpty() || mediaSize == 0) return null
        val mediaColReadyPairs = mediaColReadyArray.map { it.mediaSize to it.mediaType.toString() }

        val allTypes = mediaColReadyPairs.map { it.second }.distinct()
        val sizeTypes =
            mediaColReadyPairs.filter { it.first == mediaSize }.map { it.second }.distinct()

        return when {
            allTypes.size == 1 -> allTypes.first()
            sizeTypes.size == 1 -> sizeTypes.first()
            sizeTypes.isEmpty() -> getPreferredMediaType(allTypes)
            else -> getPreferredMediaType(sizeTypes)
        }
    }
}
