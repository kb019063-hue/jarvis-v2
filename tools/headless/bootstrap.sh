#!/usr/bin/env bash
# One-time setup for headless builds in a fresh sandbox. Everything it fetches
# comes from hosts this sandbox allows: npm, GitHub codeload, and PyPI.
#
#   tools/headless/bootstrap.sh
#
# Result (overridable with DUELIST_TOOLCHAIN):
#   ~/.toolchain/java/bin/java   JRE 25, from the pinned jdk4py wheel
#   ~/.toolchain/tools.jar       javac 1.8, from the pinned dataslope npm package
#   ~/.toolchain/android.jar     API 29, from a pinned Sable/android-platforms commit
set -eu

TC="${DUELIST_TOOLCHAIN:-$HOME/.toolchain}"
JDK4PY_VERSION="25.0.2.1"
TOOLS_VERSION="1.0.0"
PLATFORMS_COMMIT="1e98db1a199e8f7f85541af26bfc27019501b132"
TOOLS_SHA256="d7c44c575209ffec22ed6ca40f2a3ef0e0b710c303d1bf8c51cbc937ea29942a"
ANDROID_SHA256="d4ce0daae1695abc7497009c61237f774f52c6ffdc222784e03f60effb917532"
mkdir -p "$TC"

sha256_of() {
    sha256sum "$1" | awk '{print $1}'
}

# A poisoned or stale cache must not silently change what the headless gate
# compiles against. Remove it and refetch the pinned artifact instead.
verify_cached() {
    path="$1"
    expected="$2"
    if [ -f "$path" ] && [ "$(sha256_of "$path")" != "$expected" ]; then
        echo "== cached $(basename "$path") failed SHA-256; refetching" >&2
        rm -f "$path"
    fi
}

if [ ! -x "$TC/java/bin/java" ]; then
    echo "== fetching a JRE (jdk4py $JDK4PY_VERSION)"
    python3 -m pip install --quiet --break-system-packages "jdk4py==$JDK4PY_VERSION"
    JDK="$(python3 -c 'import jdk4py, os; print(os.path.join(jdk4py.JAVA_HOME, "bin"))')"
    ln -sfn "$(dirname "$JDK")" "$TC/java"
fi
echo "java: $("$TC/java/bin/java" -version 2>&1 | head -1)"

verify_cached "$TC/tools.jar" "$TOOLS_SHA256"
if [ ! -f "$TC/tools.jar" ]; then
    echo "== fetching javac 1.8 (dataslope-tools-jar $TOOLS_VERSION)"
    TMP="$(mktemp -d)"
    (cd "$TMP" && npm pack --silent "dataslope-tools-jar@$TOOLS_VERSION" >/dev/null)
    tar xzf "$TMP"/*.tgz -C "$TMP"
    cp "$TMP/package/tools.jar" "$TC/tools.jar"
    rm -rf "$TMP"
    [ "$(sha256_of "$TC/tools.jar")" = "$TOOLS_SHA256" ] || {
        echo "tools.jar SHA-256 mismatch" >&2
        rm -f "$TC/tools.jar"
        exit 1
    }
fi
echo "javac: $("$TC/java/bin/java" -cp "$TC/tools.jar" com.sun.tools.javac.Main -version 2>&1 | head -1)"

verify_cached "$TC/android.jar" "$ANDROID_SHA256"
if [ ! -f "$TC/android.jar" ]; then
    echo "== fetching android.jar (API 29 @ ${PLATFORMS_COMMIT:0:12})"
    # Fetch only the pinned commit and sparse platform directory. The full
    # repository carries every API level and is hundreds of megabytes.
    TMP="$(mktemp -d)"
    git -C "$TMP" init --quiet platforms
    git -C "$TMP/platforms" remote add origin https://github.com/Sable/android-platforms
    git -C "$TMP/platforms" sparse-checkout init --cone
    git -C "$TMP/platforms" sparse-checkout set android-29
    git -C "$TMP/platforms" fetch --quiet --depth 1 --filter=blob:none origin "$PLATFORMS_COMMIT"
    git -C "$TMP/platforms" checkout --quiet FETCH_HEAD
    cp "$TMP/platforms/android-29/android.jar" "$TC/android.jar"
    rm -rf "$TMP"
    [ "$(sha256_of "$TC/android.jar")" = "$ANDROID_SHA256" ] || {
        echo "android.jar SHA-256 mismatch" >&2
        rm -f "$TC/android.jar"
        exit 1
    }
fi
echo "android: $(ls -lh "$TC/android.jar" | awk '{print $5}')"

echo
echo "ready. next:"
echo "  tools/headless/build.sh"
echo "  tools/headless/probe Harness"
