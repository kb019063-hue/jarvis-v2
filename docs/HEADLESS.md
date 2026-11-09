# Compiling and testing without Android

<!-- Written because two agents in a row looked at this repository, found no
     Gradle, no `javac`, no emulator and no network access to Maven, and
     concluded the game could not be compiled or tested here. It can. This page
     is the whole procedure, with the numbers it produces, so the conclusion is
     checkable rather than a matter of opinion. -->

**You can build this game and run the real engine in this sandbox.** No Gradle,
no Android SDK, no emulator, no device, no `javac` binary, no `java.awt`, and no
access to Maven Central. A full build takes about **7 seconds** and the entire
verification battery takes about **85 seconds**.

That is not a mock: the probes drive `com.arena.duelist.Game` — the same class
the APK runs — through real matches, and screenshots come from the same draw
calls the phone executes.

```
$ tools/headless/build.sh
STUBS=41
ANDROID_API_CHECK=29
GAME=64
HARNESS=126
TESTCHECK=17

$ tools/headless/battery
Harness          ok    checks=41 failures=0
...
Soak             ok    checks=6 failures=0

all probes green
```

## Quick start

```bash
tools/headless/bootstrap.sh   # once per sandbox; fetches a JRE, javac and android.jar
tools/headless/build.sh       # ~6 s
tools/headless/probe Harness  # run one probe
tools/headless/battery        # all 49 probes, ~100 s
tools/headless/parity-baseline # neutral-stage combat traces against shipped v0.3.33
```

`bootstrap.sh` needs no arguments and no credentials. It downloads from three
places the sandbox allows:

| What | Where from | Size |
|---|---|---|
| JRE 25.0.2 (Temurin) | pinned `jdk4py==25.0.2.1` wheel on PyPI | 104 MB |
| `javac` 1.8.0_131 | pinned `dataslope-tools-jar@1.0.0` npm package; SHA-256 checked | 18 MB |
| `android.jar` (API 29) | pinned `Sable/android-platforms` commit, sparse `android-29/`; SHA-256 checked | 21 MB |

`~/.toolchain` (override with `DUELIST_TOOLCHAIN`) holds `tools.jar`,
`android.jar`, `java` and the build outputs: 39 MB. `java` is a symlink to the
JRE the wheel installed into site-packages, which is the other 104 MB. **Nothing
in `~/.toolchain` is committed**, and the sandbox may be reset between sessions,
so re-running `bootstrap.sh` is normal and takes a few seconds when the pip and
npm caches are warm (about a minute cold).

## Why this looks impossible, and what the actual answer is

Three specific traps, each with a workaround. If you hit a fourth, add it here.

**1. "There is no `javac`."**
There is no `javac` binary, but the `dataslope-tools-jar` npm package ships the
JDK 8 compiler as a jar. Run it off the classpath:

```bash
java -cp ~/.toolchain/tools.jar com.sun.tools.javac.Main -version
```

**2. `javac` 1.8 crashes on the installed JDK (25).**
Without an explicit boot classpath it dies with a `NullPointerException`:

```
An exception has occurred in the compiler (1.8.0_131)...
java.lang.NullPointerException: Cannot invoke "String.length()" because "<parameter1>" is null
    at com.sun.tools.javac.file.Locations.getPathEntries(Locations.java:149)
```

and with an *empty* boot classpath directory it says:

```
Fatal Error: Unable to find package java.lang in classpath or bootclasspath
```

The JDK 25 runtime image has no `rt.jar` for an 8-era compiler to read. The fix
is to give it `android.jar`, which is a complete platform jar: it contains
`java.lang`, `java.util`, `java.io` and the rest, in the Java 8 class file format
`javac` 1.8 understands.

```bash
java -cp tools.jar com.sun.tools.javac.Main \
     -bootclasspath ~/.toolchain/android.jar -source 8 -target 8 -d out T.java
```

**3. "There is no `java.awt`, so nothing can be rendered."**
Correct, and that is why the renderer is split in two. `android.graphics.Canvas`
in the stub library does not paint. It forwards every call to a
`android.graphics.RasterSink`, and `tools/verify/raster/RasterDump` implements
that interface by writing a text display list. `tools/verify/render_menu.py`
turns the display list into a PNG with Pillow. The draw *code* under test is the
production code; only the pixel push is replaced.

Headless probes exercise the simulation and menu hitboxes without an emulator.
They do not replace Android runtime checks, real-device performance measurement,
or a player's evaluation of feel. CI also uses an Android 9 emulator.

## What the five build stages prove

`tools/headless/build.sh` is the whole build. Each stage exists because a real
defect got past the previous one.

| Stage | Output | What it proves |
|---|---|---|
| **STUBS** | `STUBS=41` | The `android.*` stand-ins compile. They are compiled with `-bootclasspath android.jar`, so their signatures are checked against the real API 29 rather than against themselves. |
| **ANDROID_API_CHECK** | `ANDROID_API_CHECK=29` | The game compiles against **`android.jar` alone** — no stubs on the path. This catches stub-only symbols and APIs newer than 29. It does **not** prove the declared API-24 minimum; Android lint or an API-24 compatibility check is still required for that. |
| **GAME** | `GAME=64` | The game compiles against the stubs. This is the build the probes run: same sources, silent platform. |
| **HARNESS** | `HARNESS=126` | All 57 top-level probes in `tools/verify` compile against the game. |
| **TESTCHECK** | `TESTCHECK=17` | The Robolectric sources in `app/src/test` still **compile** against the engine, using the JUnit/Robolectric annotations in `tools/headless/fakes`. |

Stages 1, 3, 4 and 5 run every time; stage 2 fails on accidental API-30+
usage. Because the app supports API 24, CI should also run Android lint to catch
unguarded API-25..29 calls that this API-29 compile intentionally cannot detect.

### The stub library

`tools/headless/stubs/` — 41 small files. Their job is to be *real where the game
reads state* and *silent where it talks to the device*:

- **Real state:** `Canvas` (forwards to a sink), `Paint` (colour, alpha, stroke,
  text size, align, shader), `Path` (points as flat arrays, so the display list
  and the allocation probe can read them), `RectF`/`Rect`, `Color`,
  `LinearGradient`, `Typeface`, `SharedPreferences` (in-memory, so `Profile`
  persists within a run), `Build.VERSION.SDK_INT = 29`.
- **Counted:** `Paint.ALLOCATED`, `Path.ALLOCATED`, `RectF.ALLOCATED` are
  incremented in every constructor. `tools/verify/Draw` uses them to prove the
  draw path allocates nothing per frame.
- **Silent:** `Vibrator`, `SoundPool`, `TextToSpeech`, `Log`, `SurfaceView`,
  `Activity`, `FrameLayout`, `MotionEvent`, `View`, plus the diagnostics
  transport stubs `Intent`, `Uri`, `ContentResolver` and `Toast`.

If a stub is missing a member, stage 3 fails with the exact signature — add it
to the stub, not to the game. Never weaken the game to fit the stubs; the stubs
are compiled against `android.jar` precisely so they cannot drift.

## Running things

```bash
tools/headless/probe Harness                 # one probe
tools/headless/probe Soak 100                # with arguments
tools/headless/probe Shots /tmp/shots 1600 720
tools/headless/probe LayoutAudit
tools/headless/battery                       # everything, ~75 s
```

`tools/headless/probe` is a one-line wrapper around:

```bash
$JRE -cp ~/.toolchain/stubs/classes:~/.toolchain/game:~/.toolchain/harness <Probe> [args]
```

Probes print `checks=N failures=M` (or `matches=`, `frames=`, `stalls=`) and
`battery` greps that line. Passing probes stay one row each; for a failure the
battery now also prints the complete probe output so the assertion is preserved.

`parity-baseline` compares the same seeded combat on a wide, flat custom stage
in both versions, isolating combat rules from the intentional v0.4.2 arena
expansion. Set `DUELIST_PARITY_BASE=<commit>` to compare another revision. To
inspect actual City Rooftop changes instead, set `DUELIST_PARITY_STAGE=curated`;
those traces are expected to differ when fighters reach the newly expanded edge.
These representative traces are not an exhaustive proof of combat equivalence.

### What the probes cover

The regression-first `battery` includes the `PaceAudit` alongside the other headless probes. The four native-pixel `RenderSurfaceTest` methods require Android/Robolectric rather than the no-pixel headless JUnitSuite.

| Probe | Subject |
|---|---|
| `Harness` | every arena resolves, knockback, hitlock, sword dash |
| `PickerFlow` | the whole menu → weapon picker → arena → match flow, buy rules, BACK chain |
| `MenuGraph` | every screen and every legal transition between them |
| `LayoutAudit` | every hitbox on screen and non-overlapping at 10 window shapes |
| `PaceAudit` | character and pace touch paths, fixed-step timing, a real JVM game thread, and concurrent surface callbacks |
| `InputAudit` | taps, drags, repeat purchases, edge taps |
| `ModeAudit` | mode state machines, scores and reward accounting |
| `GameplayRegressions` | Crown Rush K.O. forfeiture/attribution, Arms Race timeout scoring, one-commit match rewards |
| `Draw` | draw-path graphics-object allocation per frame; hitboxes still live after 40 pooled draws |
| `AllocAudit` | allocation-budget gate: heap bytes per real title/duel/4P draw call, including HUD strings |
| `ControlConfigAudit` | Config B is active only in 1P combat; football/local/party fall back to Config A |
| `BurstRegressions` | once-per-round Burst Escape survives respawns and is re-armed at round/match boundaries |
| `FrameHealthAudit` | loop-work percentiles, over-budget counts and report fields |
| `DiagnosticsAudit` | JSONL soak recorder: meta header, parsed reports, events and SAF export |
| `QualityAudit` | adaptive tier response, backdrop operation counts, small-screen floor and fixed modes |
| `SmartCameraAudit` | living fighters, falls, edge overscan, aspect ratios, smooth tracking and Party framing |
| `ArenaExpansionAudit` | all 36 wings, mirrored features, functional interactions, custom/football geometry and draw culling |
| `SurfacePerformanceAudit` | direct Surface scaling, fallback, resize/recreation, touch and lean hit effects |
| `MultiTouchAudit` | four simultaneous pointers in 4P Party with random cancels/resizes |
| `ControlsAudit` | stick gesture thresholds, released-skill arming, pause target, safe-area layout, input-queue coalescing and loop wake-up |
| `StickPlacement` | the player-placed joystick: settings row, placement editor drag/clamp/SAVE/BACK, offset persistence, every mode's layout, and a fixed stick grabbable right of centre |
| `ControlLayout` | full control editor, independent positions/scales, opacity, presets, mirroring, persistence and density-independent 48 dp targets |
| `Fuzz` | four-pointer random input/state validation over 57,600 frames |
| `TestMirror` | the invariants the Robolectric suite asserts, mirrored headlessly |
| `WeaponHandling`, `ShieldTests`, `ClockTests`, `CpuClimb`, `CpuHazardAudit`, `Countdown` | weapon rules, shield regen/break, match clocks, CPU engagement/hazard safety, the 3-2-1 |
| `Zoom`, `MapAudit` | camera framing on every arena |
| `Timing`, `Persist`, `ProbeFair`, `Risky` | frame pacing, saved profile, symmetric physics, hazard behaviour |
| `Balance` | time-to-kill spread across weapons |
| `Economy`, `Measure`, `Audit`, `Audit2`, `Audit3`, `Shield` | one-off studies; kept for reference |
| `Sweep`, `ModeSweep`, `Stall`, `Clock`, `Soak` | volume: seeded sweeps, newer-mode termination, stall hunting, long soaks |
| `Fuzz` | 57,600 frames of random input across window sizes |

Expected numbers on a healthy tree — if you see these, the engine is the same one
this documentation was written against:

```
Harness 41/0    BugRegressions 97/0    JUnitSuite 196/0    PickerFlow 88/0
LayoutAudit 120/0    InputAudit 33/0    ModeAudit 59/0    GameplayRegressions 11/0
Draw 2/0 (0.00 objects/frame)    TestMirror 23/0    WeaponHandling 13/0
ShieldTests 4/0    ClockTests 7/0    CpuClimb 217/0    CpuHazardAudit 1/0
DiagnosticsAudit 22/0    FrameHealthAudit 8/0    MultiTouchAudit 5/0
RealismAudit 25/0    CombatFeelAudit 49/0    QualityAudit 43/0
SmartCameraAudit 13/0    ArenaExpansionAudit 14/0
SurfacePerformanceAudit 20/0    AllocAudit 5/0
Countdown 186/0  Timing 10/0  Persist 45/0  Risky 139/0
Zoom 0/5734     MapAudit 0    MenuGraph 0    ProbeFair SYMMETRIC
Sweep matches=1080 stalls=0    ModeSweep checks=45 failures=0    Stall 0/1080
Clock football local ENDED after 124s
Balance 4.8s .. 9.0s = 1.9x
Fuzz frames=57600 failures=0
Soak checks=6 failures=0
```

## Screenshots and the renderer

```bash
tools/headless/probe Shots /tmp/shots 1600 720   # writes a display list per screen
python3 tools/verify/render_menu.py /tmp/shots   # writes a PNG per display list
```

`Shots` installs `RasterDump` as `Canvas.SINK`, sets `Canvas.WIDTH/HEIGHT`, draws
each screen with the production code, and writes `.txt` display lists.
`render_menu.py` rasterises them with Pillow (SS=4 supersampling).

The **committed** screenshots in `docs/screenshots` are not from this path: they
are real Android canvas renders produced by the Robolectric suite in CI, and the
workflow commits them back with `[skip ci]`. Use the Pillow path for fast
iteration, and treat CI's output as the reference when they disagree — they did
disagree once, on the background gradient.

Pillow must be installed: `pip install --break-system-packages pillow`.

## What this cannot do — and what to do instead

| Cannot | Why | Do this instead |
|---|---|---|
| Run the Robolectric tests | They need Gradle's dependency graph (JUnit 4, Robolectric, the Android framework jars). Maven Central is not reachable from the sandbox. | Push, then read the CI result. `TESTCHECK` at least proves they compile. |
| Produce an APK | Same reason: the Android Gradle plugin and build tools are not here. | CI assembles the debug APK and uploads it as an artefact. |
| Run a real Android `Canvas` | No `android.jar` implementation, only stubs. | CI's Robolectric lane renders the real canvas. |
| Touch the game | There is no display. | Live preview / device, or the Pillow renders. |

**The honest limit of the offline toolchain:** it proves the code compiles, the
engine behaves, and the arithmetic is right. It does **not** prove the Robolectric
tests still hold — those encode test assumptions that only real assertions catch.
In 0.3.12 four of them failed in CI after a menu rewrite even though everything
here was green: a test tapped action 200 and called it "the sword", another
asserted the starter weapon was locked, and two tapped hard-coded pixels. Run the
probes, push, then **read the CI result**. Never claim a round is green on the
strength of the offline battery alone.

## CI, for reference

`.github/workflows/android.yml` runs on every push and PR to the roadmap branch:
JDK 17 + Gradle, then `gradle assembleDebug testDebugUnitTest`. On success it
uploads the APK and the test reports; on a non-PR push it also copies
`app/build/screenshots/*.png` into `docs/screenshots` and commits them as
`docs: refresh screenshots [skip ci]`, which is why those commits appear out of
nowhere and why a PR head can lag the last tested commit. To get CI to run on
such a head, push an empty commit (`git commit --allow-empty`): workflow dispatch
is not permitted for this token.

## Troubleshooting

Every error below was actually hit while building this repository.

| Symptom | Cause | Fix |
|---|---|---|
| `tools/headless/build.sh: no java at ...` | Fresh sandbox, toolchain gone | `tools/headless/bootstrap.sh` |
| `NullPointerException ... Locations.getPathEntries` | `javac` 1.8 with no boot classpath on JDK 25 | always pass `-bootclasspath android.jar` |
| `Fatal Error: Unable to find package java.lang` | Boot classpath is empty or a directory with no classes | point it at `android.jar`, not a directory |
| `cannot find symbol` in stage 3 | A stub is missing a member the game uses | add it to `tools/headless/stubs`, then rebuild |
| `possible lossy conversion from long to int` | The allocation counters are `int` on purpose (`Draw` stores them in an `int[]`) | keep them `int` |
| `raw.githubusercontent.com` fails | Only some hosts are reachable | use `codeload.github.com` tarballs, or a sparse `git clone` |
| `git fetch origin` leaves the branch stale | The sandbox may re-clone; local git can sit at an old base while the files on disk are newer | `git fetch origin <branch>:refs/remotes/origin/x` then `git reset --hard origin/x`; compare `git write-tree` with the remote tree before trusting either |
| A probe reports `unknown screen id [8]` or similar | A new screen was added and the probe still bounds-checks the old maximum | raise the bound in the probe |
| `ModuleNotFoundError: No module named 'PIL'` | Pillow is not preinstalled | `pip install --break-system-packages pillow` |

## Adding a probe

1. Drop a `public final class MyProbe { public static void main(String[] a) ... }`
   in `tools/verify/`.
2. Construct the engine directly:
   `Game g = new Game(new android.content.Context(), host)` — `Game.Host` is an
   interface with `announce`, `setBright`, `vibrate`, `sfx`; a no-op host is fine.
3. **Draw before tapping.** Hitboxes are built by the draw pass; `debugBtnCenter`
   and `uiBtns` are empty until `g.draw(canvas)` has run. Call it first, or the
   tap goes nowhere.
4. Taps are in surface pixels: virtual units × `(surfaceHeight / 540f)`.
5. Print `checks=N failures=M` so `battery` can read it, and add the probe to
   `tools/headless/battery`.

`Game` exposes test hooks for exactly this: `debugScreen()`, `debugBtnCenter(int)`,
`debugSelectWeapon(int)`, `debugWeaponCursor()`, `debugStartMatch(int,int)`,
`debugStartFight()`, `debugFighter(int)`, `debugPaused()`, `debugShotCount()`.
