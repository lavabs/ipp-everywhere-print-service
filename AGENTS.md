# AGENTS.md — implementing IPP Everywhere Print Service

Read `README.md`, then `PLAN.md`. This file is the rules for whoever implements it.

## Hard requirements (do not trade these away)

- **GrapheneOS compatible**: a normal user app, `applicationId` `com.lavabs.ippeverywhere`. No
  `sharedUserId`, no platform/privileged signature permissions, no hidden or `@SystemApi` calls,
  no Google Play Services or any Google-proprietary library. Must install and run on a Pixel
  with GrapheneOS (Android 17, SDK 37 at the time of writing) with default app permissions.
- **Secure by default**: every requirement in `docs/security-requirements.md` is a ship blocker,
  not a nice-to-have. When a convenience conflicts with it, security wins and the setting that
  loosens it must be explicit and off by default.
- **Keep Apache-2.0 compliance**: keep upstream license headers and `NOTICE`; mark modified
  files; never relicense.

## Identity and GitHub

This is a **personal/LavaBS project, not ABB work**. Do not use the ABB identity or reviewers.

- Commit as `Adam Kolakowski <adamk@lavabs.com>`, GPG-signed with key
  `E97CA4EFFBBD96053607575D869BA80492A519B2`.
- GitHub account `sq7lrx`; the repo lives in the `lavabs` organization:
  `lavabs/ipp-everywhere-print-service`, **public**.
- The GitHub MCP PAT is the personal one when opencode is started outside `~/Devel/abb/`. If the
  repo remote or token points at a different account, say so before acting.
- Commits, PR titles/descriptions and comments are written as Adam, first person ("I replaced
  ..."), never third person.
- Every PR: assigned to Adam, labelled to match the repo's label vocabulary once it exists.

## Secrets

- Never commit signing keys, keystores, passwords or tokens. The release keystore lives outside
  the repo; CI gets it from GitHub Actions secrets.
- Never put real hostnames, tailnet addresses or credentials from Adam's infrastructure into
  committed fixtures. Use documentation names (`print.example.com`, `100.64.0.1`).
- Do not paste the contents of any secrets file or password into chat, commits or issues.

## Working rules

- Keep the change to upstream **small and reviewable**: one commit per concern (rename, build
  system, native port, removal of platform-only code, the feature, hardening). A reviewer should
  be able to see exactly what differs from AOSP.
- No build step is verified until you have run it. State what you ran and what it printed; do
  not claim a green build, a passing test or an on-device result you did not observe.
- Comment sparingly: only the non-obvious *why*. Match the density of the surrounding code.
- Decisions that PLAN.md leaves open (see "Open decisions") go to Adam via a question, not a guess.
- Do not enable telemetry, crash reporting or update pings, and do not add analytics SDKs.

## Environment notes

- The workstation is Linux with zsh. Quote glob characters. For anything non-trivial write a
  `bash` script instead of long inline zsh.
- No Android SDK, NDK or Gradle was installed when this was planned. Installing them is part of
  WP1; pin versions and record them in the repo, do not rely on whatever is on `PATH`.
- `adb` is installed and a Pixel 10 Pro (GrapheneOS, Android 17) can be attached for on-device
  tests. Ask Adam to connect and unlock it; do not try to bypass the lock screen.
- Production-style tests use Adam's CUPS server; see `docs/test-plan.md`. Do not change that
  server from this project.
