# Upstream: layout, build graph, licensing

## Source of truth

- AOSP: <https://android.googlesource.com/platform/packages/services/BuiltInPrintService>
- Mirrors seen during planning: `LineageOS/android_packages_services_BuiltInPrintService`
  (HEAD `c4c105b6415afa5b95936cd274bc83ac8e2866d8` when inspected),
  `GrapheneOS/platform_packages_services_BuiltInPrintService`.

Base this project on the AOSP revision that matches the phone's built-in service
(`versionCode 37`, `versionName 17`, from `dumpsys package com.android.bips`). Verify the base
by comparing against a mirror; record the exact upstream commit in `docs/upstream.md` (this file)
and in the first commit message.

## Recorded base revision

- Branch `android17-qpr2-release` of AOSP BuiltInPrintService, commit
  `1f401c8a80df67393c76bcef8684e4e1159f3dad` (2026-08-28).
- Chosen as the newest Android 17 branch; it contains the post-release fixes ("Add checks for results
  from pdf_renderer", "Limit media-supported values", "Changing printer certificate makes printer
  offline"). The phone was not attached when the base was chosen, so the match with the on-device
  `versionCode 37` build is by branch name, not verified against `dumpsys`.
- The git `upstream` remote points at the AOSP repository; `git log upstream/android17-qpr2-release..main`
  lists only this project's commits.

## Repository layout (upstream)

| Path | What it is |
| --- | --- |
| `Android.bp` | Soong build: `android_app`, `certificate: "platform"`, `privileged: true`, `sdk_version: "system_current"` |
| `AndroidManifest.xml` | Package `com.android.bips`; service `BuiltInPrintService` bound with `BIND_PRINT_SERVICE`; activities `AddPrintersActivity`, `MoreOptionsActivity`, `ImagePrintActivity`, `PdfPrintActivity`; `PdfRenderService` |
| `src/com/android/bips/` | Java/Kotlin: service, discovery (`discovery/`), IPP (`ipp/`), JNI bridge (`jni/`), P2P (`p2p/`), PDF render (`render/`), UI (`ui/`), stats (`stats/`), utils (`util/`) |
| `jni/lib`, `jni/ipphelper`, `jni/plugins`, `jni/include` | C/C++ "wprint" engine: IPP client on libcups, PDF/PCLm/PWG-raster pipelines, image scaling |
| `jni/Android.bp` | Native module definitions (read it first to enumerate native deps and `libwfds`) |
| `flags/` | aconfig feature flags (`bips_aconfig_flags`) |
| `res/` | Resources, ~100 translations |
| `tests/robolectric/` | Kotlin Robolectric tests |
| `default-permissions_bips.xml` | Install-time permission grants (system apps only) |
| `proguard.flags` | R8 rules |

## Build dependencies to replace (AOSP-only)

| AOSP dependency | Replacement in a normal Gradle app |
| --- | --- |
| Soong `android_app` | Gradle (Kotlin DSL) + Android Gradle Plugin + NDK (CMake) |
| `libcups` (AOSP `external/libcups`) | Vendored OpenPrinting libcups cross-built for Android with a maintained TLS backend (see below); keep the exact API used by `jni/ipphelper/ipphelper.c` |
| `libwfds` | **Correction after reading `jni/Android.bp`:** this is the whole IPP/PDF/PWG engine (`lib_wprint.c`, `ipphelper`, the plugins), not just Wi-Fi Direct. It is kept and renamed `libwprint.so` |
| `stats-log-api-gen` / `BipsStatsLog` | **Drop** (telemetry); delete `stats/` and call sites |
| `bips_aconfig_flags` | Replace with `BuildConfig` constants or plain code; no aconfig at runtime |
| AndroidX via Soong prebuilts | Gradle Maven coordinates, pinned with dependency verification |
| Platform-signed / privileged install | Normal APK signing with a project key |
| `default-permissions_bips.xml` | Runtime permission requests in the UI |

Other native pieces referenced from `jni/plugins` (image decode, scaler, mupdf wrapper,
`genPCLm`) may depend on libjpeg/libpng/zlib/mupdf from AOSP; resolve each from the Soong
module graph and replace with a pinned, vendored or fetched-by-hash equivalent. Record the
license of every added component.

### Decisions taken (record)

- **libcups**: OpenPrinting CUPS **2.4.20** (client core only), not AOSP's 2.3.6 snapshot with a
  BoringSSL file. 2.4.x ships its own OpenSSL backend, so no TLS file has to be maintained here, and
  it carries the upstream fixes since 2.3.6. Its OpenSSL backend never calls the server-certificate
  callback, so `native/third_party/patches/cups-0001-...` adds the call and fails closed.
- **TLS library**: OpenSSL **3.5.10 (LTS)**, static. Chosen over BoringSSL because CUPS's backend
  targets the OpenSSL API (no patched TLS file to maintain), it has versioned, checksummed
  releases rather than a commit to pin, and it is an LTS line. The cost is size (about 3 MB more).
- **libjpeg**: libjpeg-turbo 3.2.1, built as a static library through `ExternalProject`.
- **mupdf**: not used. `pdf_render.c` calls back into Java's `PdfRenderer`, so no AGPL code is linked.
- **Share-sheet handlers** (`ImagePrintActivity`, `PdfPrintActivity`): kept exported by decision
  of the maintainer; they accept only `content://` URIs. See `docs/permissions.md`.
- **minSdk**: 34, unchanged from the plan.

### TLS backend for libcups

`ipps://` must work, with certificate validation. Pick one of OpenSSL, BoringSSL, mbedTLS or
GnuTLS that cross-builds cleanly with the NDK, is actively maintained, and supports TLS 1.2 and
1.3. Confirm the server-certificate callback and `httpConnect2(..., HTTP_ENCRYPTION_ALWAYS, ...)`
behaviour of `ipphelper.c` survives, because the Java `CertificateStore` trust-on-first-use flow
depends on it. Do not ship a build with TLS disabled or certificate checks stubbed out.

## Keep / drop

| Area | Decision |
| --- | --- |
| IPP client, capabilities, job submission, status monitor | Keep |
| PDF, PCLm, PWG-raster plugins and image scaling | Keep |
| mDNS (`MdnsDiscovery`), saved/manual printers, `AddPrintersActivity` | Keep |
| Wi-Fi Direct (`p2p/`, `P2pPermissionManager`, `libwfds`, `NEARBY_WIFI_DEVICES`) | Drop (non-goal) |
| Stats/telemetry (`stats/`, `BipsStatsLog`) | Drop |
| aconfig flags | Replace with constants |
| `QUERY_ALL_PACKAGES`, `READ_PRINT_SERVICES`, `READ_PRINT_SERVICE_RECOMMENDATIONS`, `SUBSTITUTE_SHARE_TARGET_APP_NAME_AND_ICON` | Remove if the app still works; each needs a written justification if kept |
| `ImagePrintActivity` / `PdfPrintActivity` (exported `SEND` handlers) | Decide in WP4; default to not exporting handlers that are not needed |
| Robolectric tests | Port and keep |

## Package and namespace

Change the Gradle `applicationId` to `com.lavabs.ippeverywhere`. To avoid renaming every JNI
symbol (`Java_com_android_bips_...`) at first, keep the Java/Kotlin **namespace**
`com.android.bips` and change only the application id (AGP lets these differ). A full namespace
rename is optional later and must update all `Java_...` JNI function names and ProGuard rules
together. The two apps can coexist because components are keyed by `package/class`.

## Licensing

- AOSP code is Apache-2.0. Keep `LICENSE` and, if upstream has one, `NOTICE`; keep every
  existing copyright header; mark files you modify with a short change notice.
- Add a `THIRD_PARTY_LICENSES.md` listing every vendored or fetched component (libcups, the
  TLS library, zlib, libpng, libjpeg, mupdf if used, AndroidX) with version and license. Check
  that each license is compatible with Apache-2.0 distribution (mupdf is AGPL: if it is used,
  stop and raise it with Adam before shipping).

## Importing history

Preferred: clone upstream with history, then create the new repo and push, keeping upstream
commits so provenance is visible:

```bash
git clone https://android.googlesource.com/platform/packages/services/BuiltInPrintService \
  ipp-everywhere-print-service
cd ipp-everywhere-print-service
git remote rename origin upstream
```

Then create `lavabs/ipp-everywhere-print-service` (public) and add it as `origin`. Do this in
the implementation session; this directory currently contains documentation only and is not a
git repository.
