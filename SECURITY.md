# Security policy

## Reporting a vulnerability

Please report vulnerabilities **privately** through GitHub's private vulnerability reporting:
<https://github.com/lavabs/ipp-everywhere-print-service/security/advisories/new>

Do not open a public issue for a security problem. I aim to acknowledge a report within a week.

## Supported versions

Only the latest release is supported.

## Verifying releases

Release APKs are signed with a project key kept outside the repository. The signing-certificate
SHA-256 is published in each release's notes and in the README once the first release exists.
Pin it in Obtainium or verify with `apksigner verify --print-certs`.

## Design

See [`docs/security-requirements.md`](docs/security-requirements.md) and
[`docs/threat-model.md`](docs/threat-model.md).
