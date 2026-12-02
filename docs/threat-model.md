# Threat model

A short model of who can do what to this app and what the controls protect. It describes the code
as built; items marked *not verified on a device* have unit or host-test evidence only.

## Assets

- The documents the user prints (sent to a printer, possibly across the internet).
- The user's trust decisions: saved printers and pinned public keys.
- The phone itself (the app parses printer-controlled data in native code).

## Actors and what they can do

| Actor | Capability | Controls |
| --- | --- | --- |
| Passive observer on the path to a remote printer (ISP, hotel Wi-Fi, VPN provider) | Read cleartext traffic | `ipp://` to a remote-capable address is refused unless the user turns on an off-by-default setting with a warning. A scheme-less add tries `ipps://` first. `ipps://` needs TLS 1.2+. A printer pinned over `ipps://` is never printed to over `ipp://`. |
| Active attacker on the path (MITM) | Present their own certificate | Every `ipps://` connection, including the capabilities probe, the job connection and status polling, goes through `CertificateValidator`: pinned key, or system trust store plus SAN host match, otherwise refused. A forged certificate fails unless the user is tricked into pinning it. |
| MITM at first contact with a self-signed printer | Substitute the printer's key during the first connection | Trust on first use is explicit: the user sees the SHA-256 fingerprint, subject, issuer and validity and must confirm; nothing is trusted silently. The README tells users to compare the fingerprint out of band. The residual risk is a user who confirms without comparing. |
| Attacker who later obtains a different certificate for a pinned printer (even from a public CA) | Present a valid-looking certificate | The pin wins: a different public key is refused (`PIN_MISMATCH`) and printing blocks until the user explicitly replaces the key. |
| Malicious printer or server | Send hostile IPP attributes, URIs, oversized or malformed data; point the app at other hosts | Attribute parsing is bounded where upstream already bounded it and covered by upstream's test for `media-supported` overflow. The printer icon URL, which the printer supplies, is only fetched from the printer's own host, with no credentials or redirects, through the same validator, with size and dimension limits. HTTP redirects are never followed: neither libcups' request path (`request.c`) nor `ipphelper.c` handles a `3xx` status or a `Location` header (checked by reading the sources), so a redirect is just an error and cannot move a job from `ipps` to `ipp` or to another host. *The native parser has not been fuzzed.* |
| Another app on the phone | Call exported components; read this app's files | Exports are listed in `docs/permissions.md`. Only the share-sheet handlers are reachable by any app and they accept only `content://` URIs. Pins and saved printers are in app-private storage and excluded from backup. |
| Someone with the unlocked phone | Add a printer, trust a key | Out of scope (the OS lock screen is the control). |
| Network attacker who controls DNS for a name the user saved | Point a name at another host | TLS still has to validate for that name, or match the pin, so a different host fails. Cleartext `ipp://` to local-reach addresses has no such protection by design. |
| Supply-chain attacker | Tamper with a dependency, a build input or a release | Gradle dependency verification (SHA-256 for every artifact), pinned native sources checked against SHA-256 before use, one reviewed local patch, GitHub Actions pinned by commit SHA with least privilege, signed releases with a published certificate fingerprint, SBOM and checksums. |

## What the pins protect, and what they do not

A pin binds one `host:port` to one public key (SHA-256 of the SubjectPublicKeyInfo), so a renewed
certificate that keeps the key keeps working, and a rotated key must be re-approved. A pin does not
vouch for the printer's behaviour, only for its identity between uses. Pins are keyed by host and
port, so one printer cannot reuse another's pin, and a printer cannot claim another's UUID to
borrow trust. The pre-existing UUID-keyed store from AOSP, which trusted whatever certificate it saw
first, is discarded.

## Known gaps and decisions

- The address classifier is syntactic. A public-looking name that resolves to a private address, or
  the reverse, is classified by its text; connecting still needs a route. DNS rebinding of a
  saved name to a local address is possible and is limited by the TLS name or pin check, not by
  the classifier.
- IPv6 literals cannot be entered in the Add printer dialog (the upstream input pattern does not
  accept brackets), though the classifier and validator handle them.
- Cipher suites are OpenSSL's `HIGH` set with CBC allowed, for compatibility with printers whose
  TLS 1.2 stacks lack GCM. TLS 1.0/1.1 and SSLv3 are compiled out.
- Libcups reads no configuration files (`config.h` points all paths at a directory that does not
  exist), so `client.conf` cannot change TLS policy.
- The service does not show a distinct "unreachable" entry for a saved remote printer whose probe
  fails: it is simply not offered (this is also what upstream does for local saved printers).
  Showing one would need a second probe per printer, against the one-request rule.
- Not verified on a device: the full print path, mDNS under the Android 17 local-network permission,
  MTE behaviour, and 16 KB page-size behaviour at runtime.
