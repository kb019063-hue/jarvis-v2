# Headless verification harness

These probes compile and exercise the real game classes without Gradle, an Android SDK install, an emulator or a device. They are useful for deterministic gameplay regressions, geometry, timing, input-state, rendering-allocation and soak checks; they do **not** establish touch feel, OEM compatibility, Android UI behavior or physical-device frame pacing.

For the current repository scope and the latest audit results, see [`docs/FIDELITY-AUDIT.md`](../../docs/FIDELITY-AUDIT.md).

## Run the checks

From the repository root:

```bash
tools/headless/bootstrap.sh   # once in a fresh environment
tools/headless/build.sh       # compile stubs, API check, game, probes and test sources
tools/headless/probe BugRegressions
tools/headless/battery        # all 49 deterministic probes
```

The toolchain is stored under `$HOME/.toolchain` by default; set `DUELIST_TOOLCHAIN` to use another location. The build checks the application sources against the real API 29 `android.jar`, then compiles/runs headless probes against hand-written Android stubs. Robolectric test sources are typechecked but cannot run in this headless toolchain. Use the Android Gradle/CI path for `assembleDebug` and `testDebugUnitTest`.

## Selected probes

There are **57 top-level Java probe sources** in this directory. The battery invokes 49 of them; individual probes can also be run through `tools/headless/probe <ClassName> [args...]`. The two native-pixel `RenderSurfaceTest` methods are typechecked here but run only under Android/Robolectric CI, not the no-pixel headless JUnitSuite.

| Probe | Coverage |
|---|---|
| `BugRegressions.java` | Focused gameplay, input, map, spawn-safety, focus-loss/pause, per-class audio rate limits, evasion, Activity keep-awake and audio/TTS regressions; currently 97 checks |
| `JUnitSuite.java` | Headless execution of 175 JUnit-style test methods mirrored from the app test suite |
| `Harness.java` | Broad deterministic gameplay checks (41 checks) |
| `Sweep.java` / `Stall.java` / `Soak.java` | Seeded full-match sweeps and long-run termination/stall checks |
| `Fuzz.java` | 57,600 frames of randomized four-pointer input/state validation, including pointer cancels and resizes |
| `InputAudit.java` | Stick cancellation, pause/resume, countdown, local two-thumb control, rapid Skill→Attack input, overlapping-finger button handoff, purchase and resize behavior |
| `JumpFeel.java` | Human stick threshold, diagonal takeoff, short/full hops, landing buffer, coyote grace, pads and takeoff feedback |
| `MapAudit.java` | Built-in arena geometry, platform reachability and camera/HUD framing |
| `Timing.java` / `Clock.java` / `ClockTests.java` | Frame-rate independence, game clocks and match termination |
| `ModeAudit.java` | Scoring, draws, Survival, boss progression, Football and rewards across modes |
| `Draw.java` | Game-side graphics-object draw allocations and menu hitbox checks |
| `Gallery.java` | Renders every weapon's arsenal icon and held silhouette to PNG display lists (`probe Gallery <dir>`, or `probe Gallery <dir> zoom "Sword,Hammer"` for one big cell each), so weapon art can be looked at instead of guessed at |
| `AllocAudit.java` | Per-thread allocation-budget gate for title/duel/4P HUD text |
| `ControlConfigAudit.java` | Config B 1P-only scope and Config A fallback in football/local/party modes |
| `ControlLayout.java` | Independent control dragging/scaling, opacity, presets, mirroring, cancel/save, density consistency and 48 dp targets |
| `BurstRegressions.java` | Once-per-round Burst Escape across respawns and round boundaries |
| `FrameHealthAudit.java` | On-device frame telemetry percentiles and report fields |
| `DiagnosticsAudit.java` | JSONL soak recorder: meta header, parsed `FrameHealth` reports, events and SAF export |
| `QualityAudit.java` | AUTO response and hysteresis, fixed modes, readability floor, offscreen fallback, low-detail draw counts, hitboxes and persisted quality |
| `SurfacePerformanceAudit.java` | Direct Surface transforms, fallback while resize is pending, resize/recreation, touch coordinates and lean impact rendering |
| `SkillReliabilityAudit.java` | 0.45 s human skill input buffer across hitstun/cooldown/mantle, both control configs, long-cooldown refusal, `ACTION_CANCEL`, drag jitter and buffered aim |
| `RealismAudit.java` | 50 weapons / eight families, authoritative active blade endpoints, non-mutating visual joints, bounded springs and 500,000 seeded rig updates |
| `CombatFeelAudit.java` | Graded effects, UI/prefs, real projectile warning/graze, rivalry, K.O. attribution, audio bounds and feel-on/off gameplay parity |
| `GameplayParity.java` / `tools/headless/parity-baseline` | Three identical touch/CPU fight traces against the shipped v0.3.33 commit |
| `MultiTouchAudit.java` | Four-pointer 4P Party soak with random cancels/resizes |
| `SoundFx` / `TextToSpeech` stubs | Deterministic callbacks for asynchronous SFX loads and TTS readiness tests |

The complete inventory is in `tools/verify/`; see `tools/headless/battery` for the exact battery order and invocation list.

## How the harness works

The game code depends on Android `Context`, graphics and platform services. The headless build compiles with a small `android.*` stub layer so it can instantiate the engine without a device; stubs provide deterministic state for preferences/graphics and no-op or controllable behavior for platform services. A separate compile against `android.jar` catches API-level mistakes.

Inputs are simulated through `Game.pointerDown`, `pointerMove`, `pointerUp` and `pointerCancel`. Deterministic probes pin randomness with `Game.debugSeed(long)` and read state through `debug*` methods or reflection. The `SoundPool` and TTS stubs expose controlled callbacks specifically for testing asynchronous readiness, without adding those test hooks to production Android code.

The headless tests complement rather than replace real Android validation: run CI/Robolectric and test lifecycle, audio/TTS, touch feel, sustained frame timing and thermal behavior on physical devices before release. Since `v0.3.32`, the APK can record that physical-device data itself (`Diagnostics.java` → JSONL → `ACTION_CREATE_DOCUMENT`); see [`docs/DEVICE-VALIDATION.md`](../../docs/DEVICE-VALIDATION.md).
