# Contributing

Thanks for helping. This project is a fork of AOSP's BuiltInPrintService; keeping the difference
from upstream small and easy to review matters as much as the features.

## Ground rules

- **Security first.** Every item in [`docs/security-requirements.md`](docs/security-requirements.md)
  is a blocker. A change that loosens one needs an explicit, off-by-default setting and a test.
- **Normal app only.** No privileged permissions, hidden or `@SystemApi` calls, platform signature or
  Google Play Services. `./gradlew :app:lintRelease` must stay clean.
- **No private data.** Never commit real hostnames, addresses, credentials or keys. Use
  `print.example.com`, `100.64.0.1`, `203.0.113.7` and similar documentation names in code, tests and
  issues. The release keystore is never in the repository.
- **One commit per concern**, with a message that says why. Mark upstream files you modify with the
  change notice already used in the tree and keep the upstream copyright header.
- **Tests with the change.** Every behaviour change has a test that fails without it. Say which
  commands you ran and what they printed.
- No telemetry, crash reporting, analytics or update checks.

## Building and testing

See [`docs/build.md`](docs/build.md). The short version:

```bash
scripts/setup-android-sdk.sh            # once; installs the pinned SDK/NDK into $ANDROID_HOME
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
native/tests/run-tests.sh               # host TLS tests for the patched libcups
```

Dependency versions are pinned and verified. After changing one, regenerate
`gradle/verification-metadata.xml` with
`./gradlew --write-verification-metadata sha256 :app:assembleRelease :app:testDebugUnitTest :app:lintRelease :app:cyclonedxDirectBom`
and review the diff.

## Reporting vulnerabilities

Privately, see [`SECURITY.md`](SECURITY.md).
