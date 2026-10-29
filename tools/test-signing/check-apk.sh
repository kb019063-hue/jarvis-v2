#!/usr/bin/env bash
# Check the *built APK*, not just Gradle's signing configuration. This protects
# the public test app's update identity; the pinned key is intentionally public.
set -euo pipefail
if [ "$#" -ne 2 ]; then
    echo "usage: $0 <debug-apk> <github-run-number>" >&2
    exit 2
fi
APK="$1"
RUN="$2"
if [[ ! "$RUN" =~ ^[1-9][0-9]*$ ]]; then
    echo "invalid GitHub run number" >&2
    exit 2
fi
EXPECTED_CODE=$((100000 + RUN))
DIR="$(cd "$(dirname "$0")" && pwd)"
EXPECTED_CERT="$(tr -d '[:space:]' < "$DIR/certificate.sha256" | tr '[:upper:]' '[:lower:]')"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ] || [ ! -d "$SDK/build-tools" ]; then
    echo "ANDROID_HOME or ANDROID_SDK_ROOT must point to the Android SDK" >&2
    exit 2
fi
BUILD_TOOLS="$(find "$SDK/build-tools" -mindepth 2 -maxdepth 2 -type f -name apksigner -print | sort -V | tail -1)"
if [ -z "$BUILD_TOOLS" ]; then
    echo "Android apksigner not found" >&2
    exit 2
fi
BUILD_TOOLS="$(dirname "$BUILD_TOOLS")"
if [ ! -x "$BUILD_TOOLS/aapt" ]; then
    echo "Android aapt not found alongside apksigner" >&2
    exit 2
fi
BADGING="$("$BUILD_TOOLS/aapt" dump badging "$APK")"
PACKAGE="$(printf '%s\n' "$BADGING" | sed -n "s/^package: name='\([^']*\)'.*/\1/p" | head -1)"
CODE="$(printf '%s\n' "$BADGING" | sed -n "s/^package: .*versionCode='\([^']*\)'.*/\1/p" | head -1)"
SIGNED="$("$BUILD_TOOLS/apksigner" verify --verbose --print-certs "$APK")"
echo 'APK signature verification details:'
printf '%s\n' "$SIGNED"
# Android build-tools versions print either "Signer #1 certificate ..."
# or "V2 Signer: certificate ..." for the same single APK signer.
CERT="$(printf '%s\n' "$SIGNED" | sed -n \
    -e 's/^Signer #1 certificate SHA-256 digest: //p' \
    -e 's/^V2 Signer: certificate SHA-256 digest: //p' | head -1 | tr '[:upper:]' '[:lower:]')"
SIGNERS="$(printf '%s\n' "$SIGNED" | sed -n 's/^Number of signers: //p' | head -1)"
# These are public certificate metadata, not private keys or credentials.
echo "Observed APK application ID: $PACKAGE"
echo "Observed APK versionCode: $CODE (expected $EXPECTED_CODE)"
echo "Observed APK signer SHA-256: $CERT (expected $EXPECTED_CERT; signers=$SIGNERS)"
if [ "$PACKAGE" != 'com.arena.duelist.debug' ]; then
    echo "unexpected APK application ID: $PACKAGE" >&2
    exit 1
fi
if [ "$CODE" != "$EXPECTED_CODE" ]; then
    echo "unexpected APK versionCode: $CODE (expected $EXPECTED_CODE)" >&2
    exit 1
fi
if [ "$SIGNERS" != '1' ] || [ "$CERT" != "$EXPECTED_CERT" ]; then
    echo "APK signing certificate does not match the pinned test identity" >&2
    exit 1
fi
printf '%s\n' "$SIGNED" | grep -q '^Verified using v2 scheme (APK Signature Scheme v2): true$' || {
    echo "APK is not verified with the v2 scheme used by Android 9" >&2
    exit 1
}
echo "APK application ID: $PACKAGE"
echo "APK versionCode: $CODE"
echo "APK signing certificate SHA-256: $CERT"
echo "PASS: valid Android 9 signature and stable test-update identity"
