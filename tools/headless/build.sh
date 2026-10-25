#!/usr/bin/env bash
# Compiles the game and every verification probe without Gradle, Android Studio
# or a device. See docs/HEADLESS.md for why this works and what it proves.
#
#   tools/headless/bootstrap.sh   # once per fresh sandbox: fetches javac + android.jar
#   tools/headless/build.sh       # compile
#   tools/headless/probe <Name>   # run one probe, e.g. tools/headless/probe PickerFlow
set -u

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
TC="${DUELIST_TOOLCHAIN:-$HOME/.toolchain}"
JRE="$TC/java/bin/java"
JAVAC="$TC/tools.jar"
ANDROID="$TC/android.jar"
STUBS_SRC="$ROOT/tools/headless/stubs"
STUBS_OUT="$TC/stubs/classes"
GAME_OUT="$TC/game"
HARNESS_OUT="$TC/harness"
API_OUT="$TC/apicheck"
GAME_SRC="$ROOT/app/src/main/java/com/arena/duelist"

fail() {
    echo "FAIL: $*" >&2
    exit 1
}

[ -x "$JRE" ] || fail "no java at $JRE - run tools/headless/bootstrap.sh first"
[ -f "$JAVAC" ] || fail "no tools.jar at $JAVAC - run tools/headless/bootstrap.sh first"
[ -f "$ANDROID" ] || fail "no android.jar at $ANDROID - run tools/headless/bootstrap.sh first"

# javac 1.8 ships inside tools.jar and is run off the classpath; there is no
# javac binary in this sandbox and the JDK's own class files are too new for it.
javac() {
    "$JRE" -cp "$JAVAC" com.sun.tools.javac.Main -nowarn -source 8 -target 8 "$@"
}

mkdir -p "$STUBS_OUT" "$GAME_OUT" "$HARNESS_OUT" "$API_OUT"

# ---- 1. stubs ---------------------------------------------------------------
# The android.* classes the game draws through. Real state for graphics, no-ops
# for the platform services. Compiled against android.jar so the signatures are
# checked against the real API 29, not against themselves.
find "$STUBS_SRC" -name '*.java' > "$TC/stubs.files" || fail "no stub sources"
STUB_COUNT=$(wc -l < "$TC/stubs.files")
[ "$STUB_COUNT" -gt 0 ] || fail "no stub sources under $STUBS_SRC"
# Rebuilt from empty every time: a stale class from an earlier run must never
# be able to make a broken stub look fine.
rm -rf "$STUBS_OUT"
mkdir -p "$STUBS_OUT"
if ! javac -bootclasspath "$ANDROID" -classpath "$ANDROID" -d "$STUBS_OUT" \
        @"$TC/stubs.files" 2>"$TC/stubs.err"; then
    grep -E 'error' "$TC/stubs.err" | head -20
    fail "the stubs did not compile against android.jar"
fi
echo "STUBS=$STUB_COUNT"

# ---- 2. the game against the real android.jar -------------------------------
# No stubs on the path, so this is exactly the API check the SDK does: every
# android symbol the game touches must exist in API 29.
find "$GAME_SRC" -name '*.java' > "$TC/game.files"
if javac -bootclasspath "$ANDROID" -classpath "$ANDROID" -d "$API_OUT" \
        @"$TC/game.files" 2>"$TC/api.err"; then
    echo "ANDROID_API_CHECK=29"
else
    grep -E 'error|symbol' "$TC/api.err" | head -20
    fail "the game uses a symbol that is not in android.jar API 29"
fi

# ---- 3. the game against the stubs ------------------------------------------
# This is the build the probes actually run: same sources, stub platform.
rm -rf "$GAME_OUT"
mkdir -p "$GAME_OUT"
if ! javac -bootclasspath "$STUBS_OUT:$ANDROID" -classpath "$STUBS_OUT:$ANDROID" \
        -d "$GAME_OUT" @"$TC/game.files" 2>"$TC/game.err"; then
    grep -E 'error' "$TC/game.err" | head -20
    fail "the game did not compile against the stubs (a class or method is missing)"
fi
echo "GAME=$(find "$GAME_OUT" -name '*.class' | wc -l)"

# ---- 4. the probes ----------------------------------------------------------
find "$ROOT/tools/verify" -name '*.java' > "$TC/harness.files"
javac -bootclasspath "$STUBS_OUT:$ANDROID" \
    -classpath "$STUBS_OUT:$ANDROID:$GAME_OUT" -d "$HARNESS_OUT" \
    @"$TC/harness.files" 2>"$TC/harness.err"
if [ $? -ne 0 ]; then
    grep -E 'error' "$TC/harness.err" | head -20
    fail "a probe did not compile"
fi
echo "HARNESS=$(find "$HARNESS_OUT" -name '*.class' | wc -l)"

# ---- 5. the Robolectric test sources ---------------------------------------
# These cannot RUN here (they need Gradle, the Android framework jars and a
# working Robolectric runtime). They can be typechecked, which is worth doing
# because a test that no longer compiles against the engine is a CI failure you
# could have seen locally. tools/headless/fakes supplies the JUnit and
# Robolectric annotations.
FAKES_OUT="$TC/fakes"
TEST_OUT="$TC/testcheck"
FAKES_SRC="$ROOT/tools/headless/fakes"
TEST_SRC="$ROOT/app/src/test/java/com/arena/duelist"
find "$FAKES_SRC" -name '*.java' > "$TC/fakes.files"
rm -rf "$FAKES_OUT"
mkdir -p "$FAKES_OUT"
javac -bootclasspath "$STUBS_OUT:$ANDROID" -classpath "$STUBS_OUT:$ANDROID" \
    -d "$FAKES_OUT" @"$TC/fakes.files" 2>"$TC/fakes.err"
if [ $? -ne 0 ]; then
    grep -E 'error' "$TC/fakes.err" | head -20
    fail "the JUnit/Robolectric fakes did not compile"
fi
find "$TEST_SRC" -name '*.java' > "$TC/test.files"
rm -rf "$TEST_OUT"
mkdir -p "$TEST_OUT"
javac -bootclasspath "$STUBS_OUT:$ANDROID" \
    -classpath "$STUBS_OUT:$ANDROID:$GAME_OUT:$FAKES_OUT" -d "$TEST_OUT" \
    @"$TC/test.files" 2>"$TC/test.err"
if [ $? -ne 0 ]; then
    grep -E 'error' "$TC/test.err" | head -20
    fail "the Robolectric tests no longer compile against the game"
fi
echo "TESTCHECK=$(find "$TEST_OUT" -name '*.class' | wc -l)"
