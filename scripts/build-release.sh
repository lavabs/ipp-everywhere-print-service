#!/usr/bin/env bash
# Builds a signed release APK on a developer machine. The keystore and its password stay outside
# the repository: the password is read from the desktop keyring (libsecret) and passed to Gradle
# through the environment only.
#
#   WPRINT_KEYSTORE   path to the keystore (default ~/.local/share/lavabs-release/ipp-everywhere-release.p12)
#   keyring entry     service=lavabs credential_type=keystore-password project=ipp-everywhere-print-service
set -euo pipefail
cd "$(dirname "$0")/.."

export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
export WPRINT_KEYSTORE="${WPRINT_KEYSTORE:-$HOME/.local/share/lavabs-release/ipp-everywhere-release.p12}"
export WPRINT_KEY_ALIAS="${WPRINT_KEY_ALIAS:-ipp-everywhere}"
WPRINT_KEYSTORE_PASSWORD="$(secret-tool lookup service lavabs credential_type keystore-password project ipp-everywhere-print-service)"
export WPRINT_KEYSTORE_PASSWORD
export WPRINT_KEY_PASSWORD="$WPRINT_KEYSTORE_PASSWORD"

./gradlew --no-daemon :app:assembleRelease "$@"

apk=app/build/outputs/apk/release/app-release.apk
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --print-certs "$apk"
sha256sum "$apk"
