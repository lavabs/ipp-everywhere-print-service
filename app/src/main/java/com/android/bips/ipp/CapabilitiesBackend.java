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

package com.android.bips.ipp;

import android.net.Uri;

import com.android.bips.jni.LocalPrinterCapabilities;

import java.util.function.Consumer;

/** The part of {@link Backend} the capabilities cache needs; a seam for tests. */
public interface CapabilitiesBackend {
    /** Asynchronously get printer capabilities, returning results or null to a callback */
    GetCapabilitiesTask getCapabilities(Uri uri, long timeout, boolean highPriority,
            Consumer<LocalPrinterCapabilities> capabilitiesConsumer);
}
