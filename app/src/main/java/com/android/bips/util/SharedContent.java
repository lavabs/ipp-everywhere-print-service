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

package com.android.bips.util;

import android.net.Uri;

/**
 * Rules for content handed to the exported share-sheet print handlers by other apps. Only
 * content:// URIs are accepted, which is what grants this app read access to the sender's data;
 * file://, android.resource:// and anything else could point at this app's own private files.
 */
public final class SharedContent {
    private SharedContent() {
    }

    /** Whether a URI received from another app may be opened. */
    public static boolean isAcceptable(Uri uri) {
        return uri != null && "content".equalsIgnoreCase(uri.getScheme());
    }
}
