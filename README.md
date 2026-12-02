# IPP Everywhere Print Service

An installable, open-source Android print service for IPP Everywhere / driverless printers
(CUPS servers, IPP-capable network printers), forked from AOSP's `BuiltInPrintService`
(`com.android.bips`, "Default Print Service").

**Status: planning only.** Nothing is implemented yet. Start with [`PLAN.md`](PLAN.md).

## Why this exists

AOSP's built-in print service only lists *manually added* ("saved") printers while the phone
has a Wi-Fi or Ethernet connection. Add a printer by FQDN or by a Tailscale address while on
cellular, and the printer is saved but never appears in the print dialog, with no error.
The built-in service is platform-signed and privileged, so GrapheneOS and stock AOSP cannot
swap it for a patched build. A fix therefore has to ship as a normal app with its own package id.

The full evidence trail is in [`docs/background.md`](docs/background.md).

## Goals

1. Printers added by an **FQDN, a public IP, or a Tailscale/CGNAT address (`100.64.0.0/10`)**
   are discovered and usable on **any** network (cellular, VPN, Wi-Fi), not only Wi-Fi/Ethernet.
2. Runs as a **normal user app** on **GrapheneOS** (and stock Android), with no privileged or
   platform-signature requirement and no Google Play Services dependency.
3. **Secure by default**: encrypted transport, strict certificate handling, least privilege, no
   telemetry. See [`docs/security-requirements.md`](docs/security-requirements.md).
4. Keep everything else the AOSP service does (mDNS discovery, PDF/PWG-raster/PCLm printing,
   media/option handling) working.

## Non-goals

- Wi-Fi Direct printing (removes permissions and attack surface; may be revisited).
- Vendor drivers, scanning, cloud printing.
- Being a system app.

## Naming

| Item | Value |
| --- | --- |
| Product name | IPP Everywhere Print Service |
| GitHub repo | `lavabs/ipp-everywhere-print-service` (public, Apache-2.0) |
| Android `applicationId` | `com.lavabs.ippeverywhere` |
| Local working directory | `~/Devel/lavabs/ipp-everywhere-printservice` |

## Documents

| File | Contents |
| --- | --- |
| [`PLAN.md`](PLAN.md) | Work packages, order, acceptance criteria, open decisions |
| [`AGENTS.md`](AGENTS.md) | Rules for the agent/session doing the implementation |
| [`docs/background.md`](docs/background.md) | Root cause, evidence, upstream code pointers |
| [`docs/upstream.md`](docs/upstream.md) | Upstream layout, build graph, what to keep/drop, licensing |
| [`docs/security-requirements.md`](docs/security-requirements.md) | Secure-by-default requirements |
| [`docs/test-plan.md`](docs/test-plan.md) | Unit, integration and on-device tests, with a reference setup |

## License

Apache License 2.0, inherited from AOSP. Keep the upstream `LICENSE`/`NOTICE` and all
existing copyright headers; see `docs/upstream.md`.
