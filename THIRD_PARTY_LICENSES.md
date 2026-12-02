# Third-party components

Everything below is either linked into the APK or was used to build it. Versions are pinned: the
native sources by SHA-256 in `native/third_party/versions.cmake`, the JVM artifacts by
`gradle/libs.versions.toml` and `gradle/verification-metadata.xml`. A machine-readable list
(CycloneDX) is attached to each release.

## Derived from

| Component | License |
| --- | --- |
| AOSP `platform/packages/services/BuiltInPrintService` (`android17-qpr2-release`, commit `1f401c8a80df67393c76bcef8684e4e1159f3dad`), including the Mopria Alliance wprint engine and the HP `genPCLm` PCLm generator | Apache-2.0 |

## Native, statically linked into `libwprint.so`

| Component | Version | License | Notes |
| --- | --- | --- | --- |
| OpenSSL | 3.5.10 (LTS) | Apache-2.0 | TLS. Built without SSLv3, TLS 1.0/1.1, DTLS, QUIC, compression, engines, legacy algorithms |
| CUPS (client core) | 2.4.20 | Apache-2.0 with CUPS exceptions for GPL2/LGPL2 | One local patch: `native/third_party/patches/cups-0001-openssl-call-server-cert-callback.patch`. Only the IPP/HTTP client sources are built |
| libjpeg-turbo | 3.2.1 | BSD-3-Clause, IJG and Zlib | |
| zlib | from the Android NDK/platform | Zlib | Dynamically linked |

mupdf (AGPL) is **not** used: PDF rendering goes through Android's `PdfRenderer` in an isolated
process.

## JVM libraries in the APK

| Component | License |
| --- | --- |
| AndroidX (core-ktx, appcompat, constraintlayout, recyclerview, preference, fragment, lifecycle, annotation) | Apache-2.0 |
| Kotlin standard library | Apache-2.0 |
| kotlinx.coroutines | Apache-2.0 |

## Build and test only (not distributed)

| Component | License |
| --- | --- |
| Android Gradle Plugin, Gradle, Kotlin compiler, CycloneDX Gradle plugin | Apache-2.0 |
| Android SDK / NDK | Android SDK License / NCSA + Apache-2.0 |
| Robolectric | MIT |
| JUnit 4 | EPL-1.0 |
| Truth | Apache-2.0 |
| mockito-kotlin, Mockito | MIT |
