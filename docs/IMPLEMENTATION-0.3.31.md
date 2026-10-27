> **Historical note (v0.3.33):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.33.md`. Do not use the numbers below as current totals.

# Implementation Notes — `v0.3.31` (`versionCode 35`)

This round closes the remaining problems from [`BUG-HUNT-CURRENT.md`](BUG-HUNT-CURRENT.md): allocation-free UI text, Config B's 1P-only scope, once-per-round Burst Escape, four-pointer fuzz coverage, bounded persisted ordinals, Crown Rush K.O. attribution, historical-doc banners and on-device frame telemetry.

## Changes

- **Allocation-free HUD/menu text.** Added `TextBuf` (reusable `CharSequence`) and `Painter`/stub `Canvas`/`Paint` overloads for `CharSequence` and `char[]` text. `Game` now builds dynamic labels in two reusable buffers; title-chip/how-to/editor arrays are `static final`. `clockText()` / `ammoLabel()` are no longer used by the draw path.
- **Config B is 1P-combat-only.** `layoutControls()` uses `configBActive()`; football, local duel, 2P objective modes and 2–4-human Party always use Config A. Settings, lobby, how-to, README and prompt state the scope. `readControls()` only passes action buttons when Config B is active.
- **Burst Escape semantics.** `Fighter.reset()` preserves `burstReady`; `Game.grantRoundBursts()` re-arms it at match/round/wave/boss boundaries.
- **Crown Rush K.O. attribution.** `Fighter.kill()` clears `lastHitBy`; `recordCombatHit()` attributes opponent damage; `updateCrownRush()` pays `+2.5s` only for attributed K.O.s.
- **Safer persistence.** `Profile` clamps `difficulty`, `hairStyle` and `p2HairStyle` on load; `Persist` includes a corrupt-prefs case.
- **Device telemetry.** `FrameHealth` logs p50/p95/p99 frame time, dropped frames, GC deltas, battery and thermal state every five seconds; `GameView` feeds it one sample per frame.
- **Multi-touch coverage.** `Fuzz` uses four pointer IDs, random cancels/resizes and `debugActiveFighterCount()` invariants; `MultiTouchAudit` pins a 4-human Party soak.
- **Docs.** Historical `IMPLEMENTATION-*` notes and `BUG-HUNT-0.3.30.md` are bannered; `README`, `prompt.md`, `HEADLESS.md`, `tools/verify/README.md` and `FIDELITY-AUDIT.md` refreshed. Added [`DEVICE-VALIDATION.md`](DEVICE-VALIDATION.md).

## Evidence

| Check | Result |
|---|---|
| `tools/headless/build.sh` | `STUBS=32 ANDROID_API_CHECK=29 GAME=45 HARNESS=90 TESTCHECK=7` |
| `tools/headless/battery` | **36/36 probes green** |
| `JUnitSuite` | `checks=146 failures=0` |
| `BugRegressions` | `checks=90 failures=0` |
| `GameplayRegressions` | `checks=11 failures=0` (Crown forfeiture + attribution, Arms Race, one-commit rewards) |
| `AllocAudit` | title / duel / 4P all `16.0 bytes/frame`; 3/3 budgets pass |
| `ControlConfigAudit` | `checks=73 failures=0` |
| `BurstRegressions` | `checks=8 failures=0` |
| `FrameHealthAudit` | `checks=8 failures=0` |
| `MultiTouchAudit` | `checks=5 failures=0` |
| `Draw` | `checks=2 failures=0`; zero graphics-object allocations/frame |
| `Fuzz` | `frames=57600 failures=0` with four pointer IDs |
| `Sweep` | `matches=1080 stalls=0` |
| `CpuHazardAudit 200` | 0 CPU opening self-deaths |
| `ModeSweep` | `checks=45 failures=0` |
| `Persist` | `checks=36 failures=0`, including corrupt ordinals |
| `Balance` | `4.7s .. 8.8s = 1.9x` |
| Version metadata | `versionCode 35`, `versionName 0.3.31` |

Physical-device frame pacing, GPU raster cost, OEM TTS/SoundPool and real touch feel are still release gates; the protocol is in `DEVICE-VALIDATION.md`.
