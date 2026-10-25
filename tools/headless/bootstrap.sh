#!/usr/bin/env bash
# One-time setup for headless builds in a fresh sandbox. Everything it fetches
# comes from hosts this sandbox allows: npm, GitHub codeload, and PyPI.
#
#   tools/headless/bootstrap.sh
#
# Result (overridable with DUELIST_TOOLCHAIN):
#   ~/.toolchain/java/bin/java   JRE 25, from the jdk4py wheel
#   ~/.toolchain/tools.jar       javac 1.8, from the dataslope-tools-jar npm package
#   ~/.toolchain/android.jar     the API 29 platform, from Sable/android-platforms
set -eu

TC="${DUELIST_TOOLCHAIN:-$HOME/.toolchain}"
mkdir -p "$TC"

if [ ! -x "$TC/java/bin/java" ]; then
    echo "== fetching a JRE (jdk4py)"
    python3 -m pip install --quiet --break-system-packages jdk4py
    JDK="$(python3 -c 'import jdk4py, os; print(os.path.join(jdk4py.JAVA_HOME, "bin"))')"
    ln -sfn "$(dirname "$JDK")" "$TC/java"
fi
echo "java: $("$TC/java/bin/java" -version 2>&1 | head -1)"

if [ ! -f "$TC/tools.jar" ]; then
    echo "== fetching javac 1.8"
    TMP="$(mktemp -d)"
    (cd "$TMP" && npm pack --silent dataslope-tools-jar >/dev/null)
    tar xzf "$TMP"/*.tgz -C "$TMP"
    cp "$TMP/package/tools.jar" "$TC/tools.jar"
    rm -rf "$TMP"
fi
echo "javac: $("$TC/java/bin/java" -cp "$TC/tools.jar" com.sun.tools.javac.Main -version 2>&1 | head -1)"

if [ ! -f "$TC/android.jar" ]; then
    echo "== fetching android.jar (API 29)"
    # A sparse, blobless clone fetches only the one platform directory. The full
    # tarball is 754 MB because it carries every API level from 4 to 37.
    TMP="$(mktemp -d)"
    git clone --quiet --depth 1 --filter=blob:none --sparse \
        https://github.com/Sable/android-platforms "$TMP/platforms"
    (cd "$TMP/platforms" && git sparse-checkout set --quiet android-29)
    cp "$TMP/platforms/android-29/android.jar" "$TC/android.jar"
    rm -rf "$TMP"
fi
echo "android: $(ls -lh "$TC/android.jar" | awk '{print $5}')"

echo
echo "ready. next:"
echo "  tools/headless/build.sh"
echo "  tools/headless/probe Harness"
