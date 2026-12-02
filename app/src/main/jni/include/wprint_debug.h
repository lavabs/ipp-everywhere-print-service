/*
 * Copyright (C) 2016 The Android Open Source Project
 * Copyright (C) 2016 Mopria Alliance, Inc.
 * Copyright (C) 2013 Hewlett-Packard Development Company, L.P.
 * Modified 2026 by LavaBS for the IPP Everywhere Print Service; see the git history.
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
#ifndef __WPRINT_DEBUG_H__
#define __WPRINT_DEBUG_H__

#include <stdio.h>
#include <stdarg.h>
#include <android/log.h>

#define LEVEL_DEBUG     3
#define LEVEL_INFO      4
#define LEVEL_ERROR     6

/*
 * Modified for the IPP Everywhere Print Service: the upstream runtime system-property switch
 * (debug.printing.logs.enabled) is gone. Debug and info logging exist only in builds that define
 * WPRINT_DEBUG_LOGGING (debug builds); release builds compile them out so printer hostnames,
 * URIs and IPP attributes are never written to logcat. Errors are always logged.
 */
#define REDACT_DEBUG_LOGS true

#ifdef WPRINT_DEBUG_LOGGING
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
static inline int print_debug_enabled() { return 1; }
#else
#define LOGD(...) ((void)0)
#define LOGI(...) ((void)0)
static inline int print_debug_enabled() { return 0; }
#endif

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

#endif // __WPRINT_DEBUG_H__
