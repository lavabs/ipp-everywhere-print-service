#!/usr/bin/env bash
# Installs the pinned Android SDK components into $ANDROID_HOME (default /opt/android-sdk).
# The command-line tools archive is verified against the checksum Google publishes for it.
# Versions here must match docs/build.md and app/build.gradle.kts.
set -euo pipefail

: "${ANDROID_HOME:=/opt/android-sdk}"
CMDLINE_TOOLS_ZIP="commandlinetools-linux-16111833_latest.zip"
CMDLINE_TOOLS_SHA1="e025545c62a8e64c7559119566a569fb1dec5f60"
PACKAGES=(
  "platform-tools"
  "platforms;android-37.0"
  "build-tools;37.0.0"
  "ndk;29.0.14206865"
  "cmake;3.31.6"
)

mkdir -p "$ANDROID_HOME/cmdline-tools"
if [ ! -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]; then
  tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' EXIT
  curl -fsSL -o "$tmp/$CMDLINE_TOOLS_ZIP" "https://dl.google.com/android/repository/$CMDLINE_TOOLS_ZIP"
  echo "$CMDLINE_TOOLS_SHA1  $tmp/$CMDLINE_TOOLS_ZIP" | sha1sum -c -
  unzip -q "$tmp/$CMDLINE_TOOLS_ZIP" -d "$tmp/unpacked"
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
  mv "$tmp/unpacked/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
fi

yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null || true
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "${PACKAGES[@]}"
echo "Android SDK ready in $ANDROID_HOME"
