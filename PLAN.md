# PLAN — IPP Everywhere Print Service

Read `README.md` and `AGENTS.md` first. Supporting detail: `docs/background.md`,
`docs/upstream.md`, `docs/security-requirements.md`, `docs/test-plan.md`.

**Hard requirements, stated up front:**
1. Compatible with **GrapheneOS**: a normal user app, no privileged/platform signature, no hidden
   APIs, no Google Play Services.
2. **Secure by default** (`docs/security-requirements.md` is a ship blocker list).

## Outcome

A public repo `lavabs/ipp-everywhere-print-service` producing a signed, installable APK
(`com.lavabs.ippeverywhere`) that works as an Android print service, and that **lists and prints to
printers added by FQDN, public IP or `100.64.0.0/10` address even when the phone has no Wi-Fi or
Ethernet** (cellular, VPN).

## Work packages and order

Do them in this order. Each package ends with something runnable and a verification step.

### WP0 — Repo bootstrap

1. Pick the base revision (see `docs/upstream.md`): the AOSP commit matching `versionCode 37`.
   Record it.
2. Clone upstream **with history** into a scratch directory, rename its remote to `upstream`, then
   move the docs from this directory into the clone (this directory is documentation only and
   is not a git repo). The result is the working tree for the new repo.
3. Create the **public** repo `lavabs/ipp-everywhere-print-service` in the `lavabs` org, add it as
   `origin`, push `main`. Identity and signing as in `AGENTS.md`.
4. Add `LICENSE` (Apache-2.0), `NOTICE` (AOSP attribution + this project), `.gitignore`,
   `SECURITY.md` (private reporting route; enable GitHub private vulnerability reporting),
   issue/PR templates, labels.
5. Verification: `git log --oneline upstream/main..main` shows only your commits on top of
   upstream history; the repo is public; LICENSE present.

### WP1 — Gradle + NDK build skeleton

1. Install and pin the toolchain (JDK, Android SDK command-line tools, platform for SDK 37, build
   tools, NDK r28+ or current LTS, CMake, Gradle wrapper). Record exact versions in
   `docs/build.md`. Nothing is assumed present on this workstation.
2. Create `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/` module
   using AGP, Kotlin, a **namespace of `com.android.bips`** and `applicationId`
   `com.lavabs.ippeverywhere` (see `docs/upstream.md`).
3. `minSdk 34`, `targetSdk 37`, `compileSdk 37` (confirm against what GrapheneOS ships and what
   the toolchain supports; ask Adam if it forces a different minSdk).
4. Enable Gradle dependency verification and generate `verification-metadata.xml`.
5. Verification: `./gradlew :app:assembleDebug` produces an APK that installs. It will not print
   yet; native code can be stubbed at this step but must be tracked as unfinished.

### WP2 — Native port

1. Read `jni/Android.bp`; list every native module and its dependencies.
2. Vendor/cross-build **libcups** with a maintained TLS backend (choice in
   `docs/upstream.md`); pin version and checksum. Build `libwprint`/`libwprintjni`/plugins with
   CMake. Drop `libwfds` with Wi-Fi Direct.
3. Resolve the other native deps (jpeg, png, zlib, mupdf/PDF path) and their licenses. **If mupdf
   (AGPL) is required, stop and ask Adam.**
4. Hardening flags per `docs/security-requirements.md`; 16 KB page alignment; arm64-v8a release,
   x86_64 optional.
5. Verification: native unit tests that build off-device pass; the APK loads the native libs on
   the Pixel; a capabilities request to a test IPP server succeeds over `ipp://` and `ipps://`.

### WP3 — Remove AOSP-only code

1. Delete stats/telemetry (`stats/`, `BipsStatsLog`, call sites); replace aconfig flags with
   constants; remove P2P/Wi-Fi Direct (`p2p/`, `P2pPermissionManager`, related UI/strings).
2. Remove platform-only permissions and `default-permissions_bips.xml`; add runtime permission
   requests where needed. Write `docs/permissions.md` justifying each remaining permission.
3. Find and remove hidden/`@SystemApi` use (`grep` for `@hide`, `@SystemApi`, reflection,
   `android.annotation.SystemApi`, platform-only `android.os.*` calls). Replace with public APIs.
4. Decide, with a written reason, whether `ImagePrintActivity`/`PdfPrintActivity` stay exported
   `SEND` handlers (default: remove or `exported="false"`).
5. Verification: lint is clean for restricted/hidden API use; the APK installs and runs on a
   Pixel as a normal app; `aapt2 dump permissions` matches `docs/permissions.md`.

### WP4 — Parity check (before changing behavior)

Prove the port behaves like the built-in service on Wi-Fi before adding the feature:
manual add by FQDN, mDNS discovery, print a PDF and an image to a CUPS driverless queue.
Port the Robolectric tests; they pass. This is the baseline for WP5.

### WP5 — The feature: discovery without Wi-Fi for remote-capable printers

Root cause and code pointers are in `docs/background.md`. Design:

1. **Address classifier** `PrinterAddress.classify(host)` → `REMOTE_CAPABLE` or `LOCAL`:
   - `REMOTE_CAPABLE`: an FQDN that is not single-label and does not end in a local suffix
     (`.local`, `.lan`, `.home.arpa`, `.internal`, `.localdomain`, `.intranet`, `.corp`, `.home`,
     `.private`); a public/global-unicast IP; any address in `100.64.0.0/10`; any address in
     `fd7a:115c:a1e0::/48` (Tailscale ULA).
   - `LOCAL`: everything else, including RFC 1918, link-local, loopback, other ULA, single-label
     names, and **anything that cannot be parsed or classified**.
2. **Connectivity source**: replace the Wi-Fi/Ethernet-only `NetworkCallback` in `WifiMonitor`
   with one that also reports "any validated network with `NET_CAPABILITY_INTERNET`" (including
   cellular and VPN) separately from "Wi-Fi/Ethernet connected". Expose both states to listeners.
3. **`ManualDiscovery.onStart()`**: on any state change, for each saved printer:
   - `LOCAL` → publish only when Wi-Fi/Ethernet is connected (unchanged behavior).
   - `REMOTE_CAPABLE` → probe and publish whenever any usable network exists.
   - No usable network → `allPrintersLost()`.
   - Avoid publishing duplicates when state flips (Wi-Fi up while cellular was up).
4. **`CapabilitiesCache`**: review its `WifiMonitor` use (eviction on connectivity change). Don't
   evict remote-capable entries just because Wi-Fi dropped. Use a longer first-pass timeout for
   remote-capable printers (suggest 3 s; upstream is 500 ms, too tight over cellular + VPN) and
   keep the second pass (8 s).
5. **Probe rate-limiting** per `docs/security-requirements.md`: only while a discovery session or
   the settings screen is active; one capabilities request per saved printer; no background timer.
6. **Other Wi-Fi gates**: `grep -rn "TRANSPORT_WIFI\|isWifi\|WifiManager\|WifiMonitor\|ConnectivityManager"`
   across `src/` and make sure nothing else prevents printing or status polling for a remote
   printer (job submission, `ippstatus_monitor`, `LocalPrinter`). mDNS (`MdnsDiscovery`) stays
   Wi-Fi/Ethernet only.
7. **UX**: when only remote-capable printers are available and Wi-Fi is off, the printer shows
   normally. Show a clear "unreachable" state (not an endless spinner) if the probe fails.
8. Verification: the unit tests in `docs/test-plan.md` (classifier, gating, timeouts) pass and
   fail on the pre-change code; then the on-device scenario 3 in the test plan.

### WP6 — Security hardening

Implement every item in `docs/security-requirements.md`: transport policy, certificate
validation + pinned TOFU, no telemetry, manifest hardening (`allowBackup=false`, no cleartext,
minimal exports), MTE, native hardening flags, R8, 16 KB alignment. Add the TLS and certificate
tests. Document the threat model briefly in `docs/threat-model.md` (who can reach the printer,
what a malicious printer or network can do, what the pins protect).

### WP7 — CI, release, docs

1. GitHub Actions: build, lint, unit tests, native tests, dependency-review, SBOM (CycloneDX),
   all actions pinned by commit SHA, least-privilege `permissions`.
2. Release workflow: signed APK, checksums and SBOM attached to a GitHub Release; publish the
   signing-certificate SHA-256; add an Obtainium-friendly release layout.
3. `README` for users: how to enable it in *Printing* settings on GrapheneOS, how to add a printer
   by URI (`ipps://host:443/printers/Queue`, note that a bare `ipps://host` means port 631),
   how trust-on-first-use works, how to report issues.
4. `docs/build.md`, `docs/permissions.md`, `docs/threat-model.md`, `THIRD_PARTY_LICENSES.md`,
   `CONTRIBUTING.md`.

### WP8 — On-device acceptance

Run `docs/test-plan.md` "Manual on-device" on the Pixel with GrapheneOS, record the commands and
observations in the PR/release notes.

## Acceptance criteria

- [ ] Public repo `lavabs/ipp-everywhere-print-service`, upstream history kept, Apache-2.0 intact.
- [ ] Installs and runs on GrapheneOS (Android 17) as a normal app; no privileged permissions,
      hidden APIs or Google dependencies.
- [ ] With **Wi-Fi off and cellular + Tailscale on**, a printer saved by FQDN / public IP /
      `100.64.x.y` appears in the print dialog and prints a test page.
- [ ] A saved RFC 1918 or `.local` printer is **not** probed or offered off Wi-Fi/Ethernet.
- [ ] `ipps://` validates certificates against the system store; self-signed printers need an
      explicit TOFU confirmation; a changed pinned key is refused.
- [ ] Cleartext `ipp://` to a remote-capable address is refused by default.
- [ ] No telemetry, no extra network endpoints, minimal permissions with written justification.
- [ ] Release is signed outside the repo, reproducible from a clean checkout, with SBOM and
      checksums.
- [ ] All tests in `docs/test-plan.md` were run and their results recorded.

## Open decisions (ask Adam, do not guess)

1. Final `minSdk` if GrapheneOS or the toolchain forces a change from 34.
2. Whether to keep exported `SEND` print handlers (`ImagePrintActivity`/`PdfPrintActivity`).
3. TLS backend choice if two options are equally viable (maintenance vs binary size).
4. Whether mupdf (AGPL) is unavoidable; if so, license strategy.
5. Distribution channels beyond GitHub Releases (Obtainium is assumed to be enough; F-Droid is
   optional and has its own build requirements).
6. Whether to later add a full Java namespace rename away from `com.android.bips`.

## Known risks

- The native engine has many AOSP-only dependencies; WP2 may reveal more than listed here. Keep
  a running list in `docs/build.md`.
- Android 17's local-network permission may change how mDNS/LAN discovery behaves for a user
  app; verify on the device rather than assuming system-app behavior.
- A bare scheme-less add tries several ports; confirm that behavior stays within the
  "bounded probing" rule in the security requirements.
