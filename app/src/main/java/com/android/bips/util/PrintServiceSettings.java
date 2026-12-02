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

import android.content.Context;
import android.content.SharedPreferences;

/** User settings. Every security-relevant default is the safe one. */
public class PrintServiceSettings {
    private static final String PREFS = "settings";
    private static final String KEY_ALLOW_REMOTE_CLEARTEXT = "allow_remote_cleartext";

    private final SharedPreferences mPrefs;

    public PrintServiceSettings(Context context) {
        mPrefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Whether plain ipp:// may be used for remote-capable printers. Off by default. */
    public boolean isAllowRemoteCleartext() {
        return mPrefs.getBoolean(KEY_ALLOW_REMOTE_CLEARTEXT, false);
    }

    public void setAllowRemoteCleartext(boolean allow) {
        mPrefs.edit().putBoolean(KEY_ALLOW_REMOTE_CLEARTEXT, allow).apply();
    }
}
