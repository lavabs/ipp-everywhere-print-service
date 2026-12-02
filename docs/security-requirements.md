# Secure-by-default requirements

Every item is a ship blocker unless Adam explicitly waives it in writing. "Default" means the
state of a fresh install with no settings changed.

## Transport

1. **Encrypted by default.** Manual add with no scheme tries `ipps://` first. Plain `ipp://` is
   never tried silently for anything except addresses classified *local* (RFC 1918, link-local,
   loopback, `.local`) and only after the `ipps://` attempts fail.
2. **No cleartext to remote targets.** For an FQDN, a public IP or a CGNAT/Tailscale address
   (`100.64.0.0/10`, `fd7a:115c:a1e0::/48`), `ipp://` is refused unless the user explicitly
   enables "Allow unencrypted printing to remote printers" (off by default, with a plain-language
   warning when turned on).
3. **TLS 1.2 minimum, 1.3 preferred.** No SSLv3/TLS 1.0/1.1, no weak ciphers, no TLS compression.
4. **No downgrade.** A printer saved as `ipps://` never falls back to `ipp://` at print time.
5. **Redirects**: do not follow redirects from `ipps` to `ipp` or to a different host.

## Certificates

1. **Validate by default** against the system trust store, including hostname matching against
   the host the user typed (SAN match; no CN-only fallback).
2. **Self-signed / private-CA printers** use explicit trust-on-first-use: show the SHA-256
   fingerprint, subject, issuer, validity and the host, require a deliberate user confirmation,
   then **pin the public key** for that printer (the upstream `CertificateStore` keyed by
   printer UUID is the starting point; key the pin by host+port as well so a UUID cannot be spoofed
   to reuse another printer's pin).
3. **A pinned printer whose key changes is refused** with a clear message, and re-trusting needs a
   fresh deliberate confirmation. Never silently accept a changed key.
4. Never ship a build, debug flag or setting that disables validation globally.

## Network exposure and privacy

1. **Only the printer is contacted.** No telemetry, crash reporting, analytics, update checks or
   third-party endpoints. Delete the upstream stats code.
2. **DNS**: resolve through the platform resolver (respects Private DNS / VPN). Do not use a
   built-in DNS.
3. Declare only the permissions actually used, each justified in `docs/permissions.md`:
   `INTERNET`, `ACCESS_NETWORK_STATE`, `CHANGE_WIFI_MULTICAST_STATE` (mDNS), the Android 17
   local-network permission if mDNS/LAN printing needs it (request at runtime with rationale), and
   `POST_NOTIFICATIONS` only if print-job notifications need it. Remove
   `QUERY_ALL_PACKAGES`, Wi-Fi Direct and Nearby permissions unless justified.
4. **No logging of document content, credentials, full URIs with credentials, or hostnames of
   saved printers** in release builds. Release builds log nothing beyond severe errors.

## App hardening

1. `android:allowBackup="false"`, `android:dataExtractionRules` excluding everything, so saved
   printers and pins are not cloud-backed-up.
2. `android:usesCleartextTraffic="false"`; libcups bypasses the network security config, so the
   policy in "Transport" must be enforced in app code and covered by tests.
3. Exported components only where required. `BuiltInPrintService` is exported with
   `BIND_PRINT_SERVICE`; config activities keep `START_PRINT_SERVICE_CONFIG_ACTIVITY`. Every other
   exported component needs a written reason; default to `exported="false"`.
4. Store saved printers and pins in app-private storage only.
5. Enable memory tagging (`android:memtagMode="sync"` or `async`; test on a Pixel with
   GrapheneOS), compile native code with `-fstack-protector-strong`, `-D_FORTIFY_SOURCE=2`
   (or 3), full RELRO, PIE, `-fsanitize=cfi`/shadow-call-stack where the NDK supports it.
6. Ship **16 KB page-size compatible** native libraries (`-Wl,-z,max-page-size=16384`, aligned
   zip), arm64-v8a only for release (x86_64 optional for emulator/CI).
7. R8 minify and resource shrinking on in release, with the upstream `proguard.flags` ported.
8. Input handling: printer attributes, URIs and PDF/image data are untrusted. Fuzz or at least
   unit-test the URI parser, address classifier and IPP attribute parsing; bound sizes and
   counts; no unchecked `strcpy`/`sprintf` in vendored native code you modify.

## Supply chain and release

1. **Pinned, verified dependencies**: Gradle dependency verification (`verification-metadata.xml`
   with checksums), version catalog, no dynamic versions. Vendored native sources are pinned by
   commit/tag and checksum.
2. **Reproducible, documented build**: one command builds the release APK from a clean checkout
   given the pinned SDK/NDK; CI does the same.
3. **Signing**: release key outside the repo (CI secret). Publish the signing certificate SHA-256
   in `README`/`SECURITY.md` so users can pin it in Obtainium/F-Droid.
4. **Minimal CI privileges**: GitHub Actions pinned by commit SHA, `permissions: contents: read`
   by default, no secrets to pull-request workflows from forks, Dependabot/dependency-review on.
5. Publish a **SBOM** (CycloneDX) and checksums with each release.
6. `SECURITY.md` with a private vulnerability-reporting route; GitHub private reporting enabled.

## Feature-specific rules (the Wi-Fi-independent discovery)

1. The new behavior applies **only** to printers whose address is classified *remote-capable*
   (see PLAN.md WP5). Local printers keep requiring Wi-Fi/Ethernet, so the service never probes
   RFC 1918/mDNS targets over cellular.
2. On a metered or cellular network, probe a saved remote printer only while a print dialog or
   the service settings are open (the framework's discovery session), never in the background
   on a timer.
3. Probing is a single capabilities request per saved printer with bounded timeouts; no
   port scans, no wildcard hostnames, no auto-trying many ports for a saved printer.
4. The address classifier is conservative: anything it cannot classify is treated as *local*.
