# Building

## Pinned toolchain

| Tool | Version | Where it is pinned |
| --- | --- | --- |
| JDK | 21 or newer (developed with OpenJDK 25) | `docs/build.md` only; Gradle runs on it |
| Gradle | 9.9.3, distribution SHA-256 `4f2135b7...b1e4b` | `gradle/wrapper/gradle-wrapper.properties` |
| Android Gradle Plugin | 9.5.3 | `gradle/libs.versions.toml` |
| Kotlin | 2.5.0 (AGP built-in Kotlin) | `gradle/libs.versions.toml` |
| Android SDK platform | `android-37.0` (compileSdk/targetSdk 37, minSdk 34) | `app/build.gradle.kts`, `scripts/setup-android-sdk.sh` |
| Build-tools | 37.0.0 | `scripts/setup-android-sdk.sh` |
| NDK | 29.0.14206865 (r29) | `app/build.gradle.kts`, `scripts/setup-android-sdk.sh` |
| CMake | 3.31.6 (SDK package) | `app/build.gradle.kts`, `scripts/setup-android-sdk.sh` |
| SDK command-line tools | 16111833 (`cmdline-tools;latest` 23.0), SHA-1 checked | `scripts/setup-android-sdk.sh` |

Also needed on the build machine: `perl` and `make` (OpenSSL's `Configure`), `git` (applies the
libcups patch), `curl`/network access to fetch the pinned native sources. Nothing is assumed to be on
`PATH`: the build uses `$ANDROID_HOME` (or `sdk.dir` in an untracked `local.properties`).

minSdk is 34, as planned. GrapheneOS on a Pixel 10 Pro is Android 17 (SDK 37), and 34 is the lowest
level that has everything the app uses; the toolchain does not force a different value.

## One-time setup

```bash
# On a workstation that wants the SDK in /opt (needs a privileged mkdir/chown once):
sudo mkdir -p /opt/android-sdk && sudo chown "$USER" /opt/android-sdk
ANDROID_HOME=/opt/android-sdk scripts/setup-android-sdk.sh
```

Anywhere else, `ANDROID_HOME=$HOME/android-sdk scripts/setup-android-sdk.sh` works the same.

## Build

```bash
export ANDROID_HOME=/opt/android-sdk
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease      # unsigned unless signing material is provided
```

The first build downloads OpenSSL, CUPS and libjpeg-turbo into `build/native-downloads`, verifies
each SHA-256 against `native/third_party/versions.cmake`, applies `native/third_party/patches/*` and
builds them for each ABI (OpenSSL takes a few minutes). Only `arm64-v8a` is built by default. Add
`-PwprintAbis=arm64-v8a,x86_64` for an emulator.

## Signed release

The keystore is outside the repository. Either set `WPRINT_KEYSTORE`, `WPRINT_KEYSTORE_PASSWORD`,
`WPRINT_KEY_ALIAS`, `WPRINT_KEY_PASSWORD`, or point `-PsigningProperties=` (or
`$WPRINT_SIGNING_PROPERTIES`) at a properties file with `storeFile`, `storePassword`, `keyAlias`,
`keyPassword`. `scripts/build-release.sh` does this for a workstation, taking the password from the
desktop keyring. CI decodes the keystore from a repository secret into a temporary file
(`.github/workflows/release.yml`). APKs are signed with v2 and v3 only (minSdk 34).

## Tests

```bash
./gradlew :app:testDebugUnitTest    # JVM / Robolectric; each test class runs in its own JVM
./gradlew :app:lintRelease          # fails on errors, including restricted-API use
native/tests/run-tests.sh           # host TLS tests for the patched libcups (needs the openssl CLI)
```

## Dependency verification

`gradle/verification-metadata.xml` holds SHA-256 checksums for every Gradle dependency and plugin;
Gradle refuses anything not listed. To add or update one:

```bash
./gradlew --write-verification-metadata sha256 :app:assembleDebug :app:assembleRelease \
  :app:testDebugUnitTest :app:lintRelease :app:cyclonedxDirectBom
```

then review the diff. Native sources are pinned by SHA-256 in `native/third_party/versions.cmake`.

## SBOM

```bash
./gradlew :app:cyclonedxDirectBom
python3 scripts/sbom-add-native.py app/build/reports/sbom/gradle-bom.json build/sbom.json
```

## Native build notes and known risks

- The engine library that AOSP calls `libwfds` is the **whole** IPP/PDF/PWG engine, not just Wi-Fi
  Direct, so it stays. It is renamed `libwprint.so` (`BackendConstants.WPRINT_LIBRARY_PREFIX`).
- libcups is CUPS **2.4.20** with its own OpenSSL backend rather than AOSP's CUPS 2.3.6 snapshot
  with a BoringSSL file. CUPS's OpenSSL backend never calls `cupsSetServerCertCB`, so one patch
  adds that call and makes it fail closed (`native/third_party/patches/`). `native/tests` proves
  both behaviours against stock and patched sources.
- Only the IPP/HTTP client core of CUPS is compiled. `dest*.c` is excluded because it does not
  compile without DNS-SD and the app does not use destination enumeration.
- bionic has no `pthread_cancel`; `cups-config/android-compat.h` no-ops it, as AOSP's libcups does.
  Only `_cupsThreadCancel()` uses it and nothing on the IPP client path calls that.
- OpenSSL is built with TLS 1.0/1.1 compiled out. Combined with `_httpTLSSetOptions(...1_2...)` in
  `ipp_connect()` this gives a TLS 1.2 floor.
- Verified: `arm64-v8a` `libwprint.so` has 16 KB (`0x4000`) segment alignment, full RELRO,
  `BIND_NOW`, non-executable stack; `zipalign -P 16` accepts the APK.
- Debug and info logging in the native code is compiled out unless `WPRINT_DEBUG_LOGGING` is
  defined. The upstream `debug.printing.logs.enabled` system-property switch is gone.
- Not done: native unit tests for `ipphelper_test.cpp` and `wprint_mupdf_test.cpp` (they need a
  GoogleTest build and stubs for `android/log.h` and JNI). They are kept in the tree but not built.
  Fuzzing and ASan/HWASan runs are also not done.
