# Test plan

## Principles

- Every behavior change has a test that fails without the change.
- A test result is only reported after it was run. Record the command and its outcome.
- No test touches Adam's real printers or server unless it is in the "manual on-device" section.

## Unit tests (JVM / Robolectric)

1. **Address classifier** (new, central to the feature). Table-driven. Cases:

| Input host | Class |
| --- | --- |
| `print.example.com`, `printer.corp.example.org` | remote-capable |
| `203.0.113.7`, `2001:db8::1` (global unicast) | remote-capable |
| `100.64.0.1`, `100.127.255.254` | remote-capable (CGNAT/Tailscale) |
| `fd7a:115c:a1e0::2` | remote-capable (tailnet ULA) |
| `10.1.2.3`, `172.16.0.5`, `192.168.1.9`, `169.254.1.1`, `127.0.0.1` | local |
| `fd00::1` (other ULA), `fe80::1` | local |
| `printer`, `printer.local`, `printer.lan`, `printer.home.arpa`, `printer.internal` | local |
| `100.63.255.255`, `100.128.0.0` (just outside CGNAT) | not CGNAT: public IP, remote-capable |
| empty, malformed, bracketed IPv6, trailing dot, uppercase | defined, no crash, conservative |

   Anything unclassifiable must be **local**.

2. **Discovery gating** (`ManualDiscovery` with a fake connectivity source):
   - Wi-Fi up, any saved printer → printers probed and published (existing behavior).
   - Wi-Fi down, cellular+VPN up, saved FQDN/CGNAT printer → probed and published.
   - Wi-Fi down, cellular+VPN up, saved RFC1918 printer only → **not** probed.
   - Mixed list over cellular → only the remote-capable printer is probed.
   - Network lost entirely → `allPrintersLost()`.
   - Wi-Fi comes up after cellular → local printers now probed, remote ones not duplicated.
3. **Transport policy**: `ipp://` to a remote-capable host refused by default, allowed only with the
   explicit setting; no `ipps`→`ipp` fallback; scheme-less add tries `ipps` first.
4. **Certificate store**: first use needs confirmation; matching pin accepted; changed key
   refused; pin keyed by host+port+UUID.
5. **Timeouts**: remote-capable saved-printer first pass uses the longer timeout; local keeps
   upstream values.
6. Port the existing Robolectric tests under `tests/robolectric` and keep them green.

## Native / integration

1. Build the native libs for `arm64-v8a` (and `x86_64` for CI) and run the existing C/C++ tests
   (`ipphelper_test.cpp`, `wprint_mupdf_test.cpp`) where they build off-device.
2. **IPP Everywhere server in CI**: run a CUPS container or `ippeveprinter` from `cups-tools`
   (`ippeveprinter -d /tmp/spool -k -r none -n localhost "Test Printer"`) and drive an
   instrumented test through: manual add by hostname, capabilities fetch, print a PDF and a
   PWG-raster job, confirm the job arrives.
3. **TLS matrix** against a local TLS-fronted CUPS or `stunnel`: valid CA cert, wrong hostname,
   expired cert, self-signed (TOFU accepted), self-signed then key rotated (refused),
   TLS 1.0/1.1-only server (refused), cleartext on a remote-capable name (refused by default).
4. Memory-safety: run native tests under ASan/HWASan where possible and on a Pixel with MTE.

## Manual on-device (Pixel with GrapheneOS)

Prerequisites: Adam attaches and unlocks the phone and enables USB debugging.

1. Install the release-like APK; open *Settings → Connected devices → Connection preferences →
   Printing* and enable **IPP Everywhere Print Service** (disable the built-in one to avoid
   duplicates while testing).
2. Wi-Fi **on**, add `ipps://print.example.com:443/printers/Queue`: printer appears in the print
   dialog. (Regression check against upstream behavior.)
3. **Wi-Fi off, cellular + Tailscale on**, saved FQDN printer: printer appears under *All
   printers…* and a test page prints. (This is the feature.)
4. Wi-Fi off, saved RFC1918 printer only: not offered; no probing traffic seen server-side.
5. Add `ipps://100.64.x.y:631/...` (self-signed): TOFU prompt with fingerprint; pin stored;
   rotate the server key; printing is refused with a clear message.
6. Wi-Fi on → off → on while the dialog is open: list updates without a crash or duplicates.
7. GrapheneOS-specific: revoke the Network permission, confirm a clean error; confirm the app
   runs with MTE enabled and no tagging crashes; confirm 16 KB page-size compatibility.

For server-side evidence use the server's own access log (for CUPS, `AccessLogLevel all`
temporarily) because the app logs nothing.

## Reference setup (Adam's, not for fixtures)

See `docs/background.md`. Those endpoints are for manual verification only. Anonymize
everything that goes into the repository.
