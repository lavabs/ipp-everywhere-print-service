# IPP Everywhere Print Service

An installable, open-source Android print service for IPP Everywhere / driverless printers (CUPS
servers, IPP-capable network printers), forked from AOSP's `BuiltInPrintService`
(`com.android.bips`, "Default Print Service").

**Status: pre-release.** The core scenario (Wi-Fi off, cellular + Tailscale, self-signed `ipps://`
printer, trust prompt, print) was run on a Pixel 10 Pro with GrapheneOS; see
[`docs/test-plan.md`](docs/test-plan.md) for what was and was not covered. No release has been
tagged yet. See "Verification status" below for exactly what has and has not been run.

## Why this exists

AOSP's built-in print service only lists *manually added* ("saved") printers while the phone has a
Wi-Fi or Ethernet connection. Add a printer by FQDN or by a Tailscale address while on cellular,
and the printer is saved but never appears in the print dialog, with no error. The built-in service
is platform-signed and privileged, so GrapheneOS and stock AOSP cannot swap it for a patched
build. This project ships the fix as a normal app with its own package id,
`com.lavabs.ippeverywhere`. The evidence trail is in [`docs/background.md`](docs/background.md).

## What it does differently from the built-in service

- **Printers added by FQDN, public IP or Tailscale/CGNAT address (`100.64.0.0/10`,
  `fd7a:115c:a1e0::/48`) are discovered and usable on any network**, including cellular and VPN.
  Printers on the local link (RFC 1918, `.local`, link-local, ...) are still only probed on
  Wi-Fi/Ethernet.
- **Secure by default.** Every `ipps://` connection is validated: the certificate must chain to the
  system trust store and match the name you typed (subject alternative names only). A self-signed
  or private-CA printer needs your explicit confirmation, which pins its public key per host and
  port. A changed key is refused until you confirm again. Plain `ipp://` to a remote-capable
  address is refused unless you switch on "Allow unencrypted printing to remote printers" (off by
  default). TLS 1.2 or newer only. See [`docs/security-requirements.md`](docs/security-requirements.md)
  and [`docs/threat-model.md`](docs/threat-model.md).
- **No telemetry, no extra endpoints.** The upstream statistics code is deleted. The only network
  peer is the printer you chose.
- **Runs as a normal user app.** No platform signature, no hidden APIs, no Google Play Services.
  Targets GrapheneOS (Android 17).
- Wi-Fi Direct, print-service recommendations and similar platform-only features are removed.

## Install

Releases are signed APKs published on the
[Releases page](https://github.com/lavabs/ipp-everywhere-print-service/releases) (none yet).
The release notes list the signing certificate's SHA-256, which you can pin in Obtainium or check
with `apksigner verify --print-certs`. The expected certificate SHA-256 is:

```
C7:D8:D7:A9:3B:37:65:4A:F6:0B:6A:F7:58:BC:53:14:E9:CC:BC:D4:53:42:2D:6B:DF:65:C9:AB:DC:12:74:A2
```

Requires Android 14 (API 34) or newer on arm64.

## Use

1. Open *Settings → Connected devices → Connection preferences → Printing* (on GrapheneOS the path
   is the same) and switch on **IPP Everywhere Print Service**. Switch off the built-in
   *Default Print Service* to avoid duplicate printers while testing.
2. Open the service's settings, then **Add printer by IP address** and enter the printer:
   - `ipps://print.example.com:443/printers/Queue` for a CUPS queue behind TLS. Note that a bare
     `ipps://host` means port **631**, not 443. Give the port if the server uses 443.
   - `print.example.com` or `100.64.0.10` with no scheme: `ipps://` on the usual ports and paths
     is tried first; plain `ipp://` is only tried for local addresses, and only after that fails.
3. If the printer uses a self-signed or private-CA certificate you are shown its SHA-256
   fingerprint, subject, issuer and validity. Compare the fingerprint with the printer or server
   (for CUPS: `openssl x509 -in /etc/cups/ssl/<host>.crt -noout -fingerprint -sha256`) and only then
   choose **Trust this key**. If the key later changes, printing stops and a notification asks you
   to review it again.
4. Print from any app's *Print* menu.

Grant the optional **local network** and **notification** permissions when asked: the first lets
the app find printers on your Wi-Fi, the second lets it show the certificate prompt. Printers
added by address over the internet or a VPN work without the first.

## Verification status

| What | Result |
| --- | --- |
| Unit and Robolectric tests (`./gradlew :app:testDebugUnitTest`) | pass, see [`docs/test-plan.md`](docs/test-plan.md) |
| Host TLS tests for the patched libcups (`native/tests/run-tests.sh`) | 8/8 pass |
| Lint (`:app:lintRelease`) | no errors; no private/hidden API findings |
| arm64 build, 16 KB page alignment, hardening flags | verified on the build output |
| Install on a Pixel 10 Pro (GrapheneOS), print over cellular + Tailscale, key-change refusal | pass; the rest of the on-device list is **not yet run** |

## Reporting problems

Open an issue for bugs. For security problems use GitHub's private vulnerability reporting, see
[`SECURITY.md`](SECURITY.md). Do not paste private hostnames or addresses into issues.

## Building

See [`docs/build.md`](docs/build.md). Contributions: [`CONTRIBUTING.md`](CONTRIBUTING.md).

## Documents

| File | Contents |
| --- | --- |
| [`PLAN.md`](PLAN.md) | Work packages, order, acceptance criteria, open decisions |
| [`AGENTS.md`](AGENTS.md) | Rules for the agent/session doing the implementation |
| [`docs/background.md`](docs/background.md) | Root cause, evidence, upstream code pointers |
| [`docs/upstream.md`](docs/upstream.md) | Upstream layout, build graph, what was kept/dropped, licensing |
| [`docs/security-requirements.md`](docs/security-requirements.md) | Secure-by-default requirements |
| [`docs/threat-model.md`](docs/threat-model.md) | Who can do what, and what the pins protect |
| [`docs/permissions.md`](docs/permissions.md) | Every permission and exported component, justified |
| [`docs/build.md`](docs/build.md) | Toolchain versions and build instructions |
| [`docs/test-plan.md`](docs/test-plan.md) | Unit, integration and on-device tests, with results |
| [`THIRD_PARTY_LICENSES.md`](THIRD_PARTY_LICENSES.md) | Every bundled component, version and license |

## License

Apache License 2.0, inherited from AOSP. Upstream copyright headers and `NOTICE` are kept;
files I changed carry a change notice. See [`LICENSE`](LICENSE), [`NOTICE`](NOTICE) and
[`THIRD_PARTY_LICENSES.md`](THIRD_PARTY_LICENSES.md).
