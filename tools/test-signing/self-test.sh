#!/usr/bin/env bash
# Exercise the APK identity gate, including rejection paths, without an SDK.
set -euo pipefail
DIR="$(cd "$(dirname "$0")" && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$TMP/sdk/build-tools/34.0.0"
cat > "$TMP/sdk/build-tools/34.0.0/aapt" <<'MOCK'
#!/usr/bin/env bash
printf "package: name='%s' versionCode='%s' versionName='0.4.3'\n" \
    "${MOCK_PACKAGE:-com.arena.duelist.debug}" "${MOCK_CODE:-100123}"
MOCK
cat > "$TMP/sdk/build-tools/34.0.0/apksigner" <<'MOCK'
#!/usr/bin/env bash
if [ "${MOCK_INVALID:-0}" = 1 ]; then exit 1; fi
printf 'Verified using v2 scheme (APK Signature Scheme v2): %s\n' "${MOCK_V2:-true}"
if [ "${MOCK_TWO_SIGNERS:-0}" = 1 ]; then
    printf 'Number of signers: 2\n'
else
    printf 'Number of signers: 1\n'
fi
if [ "${MOCK_OLD_FORMAT:-0}" = 1 ]; then
    printf 'Signer #1 certificate SHA-256 digest: %s\n' "$MOCK_CERT"
else
    printf 'V2 Signer: certificate SHA-256 digest: %s\n' "$MOCK_CERT"
fi
MOCK
chmod +x "$TMP/sdk/build-tools/34.0.0/"{aapt,apksigner}
touch "$TMP/test.apk"
export ANDROID_HOME="$TMP/sdk"
export MOCK_CERT="$(tr -d '[:space:]' < "$DIR/certificate.sha256")"
checks=0
expect_accept() {
    checks=$((checks + 1))
    if ! "$DIR/check-apk.sh" "$TMP/test.apk" 123 >/dev/null 2>&1; then
        echo "FAIL $1" >&2; exit 1
    fi
    echo "PASS $1"
}
expect_reject() {
    checks=$((checks + 1))
    if "$DIR/check-apk.sh" "$TMP/test.apk" 123 >/dev/null 2>&1; then
        echo "FAIL $1" >&2; exit 1
    fi
    echo "PASS $1"
}
expect_accept 'valid package, signer, version and v2 scheme accepted (new build-tools)'
export MOCK_OLD_FORMAT=1
expect_accept 'valid signer accepted with older build-tools output'
unset MOCK_OLD_FORMAT
export MOCK_PACKAGE=com.example.wrong
expect_reject 'wrong application ID rejected'
unset MOCK_PACKAGE
export MOCK_CODE=100122
expect_reject 'wrong or older versionCode rejected'
unset MOCK_CODE
export MOCK_CERT=wrong
expect_reject 'different signing certificate rejected'
export MOCK_CERT="$(tr -d '[:space:]' < "$DIR/certificate.sha256")"
export MOCK_TWO_SIGNERS=1
expect_reject 'multiple signers rejected'
unset MOCK_TWO_SIGNERS
export MOCK_V2=false
expect_reject 'missing Android 9 v2 signature rejected'
unset MOCK_V2
export MOCK_INVALID=1
expect_reject 'invalid APK signature rejected'
unset MOCK_INVALID
echo "checks=$checks failures=0"
