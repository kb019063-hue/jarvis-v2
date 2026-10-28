# Bug Hunt & Performance Audit — v0.3.33 (historical snapshot)

> v0.4.0 implements the combat-feel track described as pending below. See [`IMPLEMENTATION-0.4.0.md`](IMPLEMENTATION-0.4.0.md) for the current implementation and checks. The HUAWEI re-soak remains outstanding; no device FPS improvement is claimed.

**Date:** 2026-10-27 · **Branch:** `arena/6de1ac53-jarvis-v2` · **Scope:** correctness, gameplay fairness, input, lifecycle, persistence, frame performance, validation coverage and maintainability.

This report supersedes the "remaining problems" section of the previous audits. It keeps the earlier fixed-defect record, then documents the `0.3.31` round, the `0.3.32` in-app diagnostics recorder and the `0.3.33` device-report-driven performance / input fixes. [`BUG-HUNT-0.3.30.md`](BUG-HUNT-0.3.30.md) and earlier implementation notes are historical.

> **Verdict:** all previously confirmed code defects are fixed, and the first **real-device report has now been retrieved and analysed** ([`ANE-LX1-20261026-analysis.md`](device-reports/ANE-LX1-20261026-analysis.md)). That report exposed two genuine problems that headless testing could never see: **~23 fps / 100 % dropped frames** on a HUAWEI ANE-LX1 at 2280x1080, and a **special-skill button that silently discarded presses during hitstun**. `v0.3.33` fixes both with an adaptive render scale (AUTO / HIGH / BALANCED / PERFORMANCE), low-detail drawing, and a 0.45 s human skill input buffer with visible QUEUED / COOLDOWN feedback. The **39-probe** headless battery is green. The remaining work is a **physical-device re-soak to confirm the fps gain**, plus a **design-first combat-feel track** that has not been implemented yet ([`COMBAT-FEEL-PROPOSAL.md`](COMBAT-FEEL-PROPOSAL.md)). See [`DEVICE-VALIDATION.md`](DEVICE-VALIDATION.md).

---

## 1. Validation performed

| Command | Result after `0.3.33` |
|---|---|
| `tools/headless/bootstrap.sh && tools/headless/build.sh` | `STUBS=36 ANDROID_API_CHECK=29 GAME=52 HARNESS=96 TESTCHECK=7` |
| `tools/headless/battery` | **39/39 probes green** (~73 s) |
| `tools/headless/probe JUnitSuite` | `checks=150 failures=0` (repeated 3× clean) |
| `tools/headless/probe BugRegressions` | `checks=90 failures=0` |
| `tools/headless/probe GameplayRegressions` | `checks=11 failures=0` |
| `tools/headless/probe AllocAudit` | title 20.6 B/frame, duel / 4P HUD **16 B/frame** (JVM measurement floor), 3/3 budgets pass |
| `tools/headless/probe ControlConfigAudit` | `checks=73 failures=0` |
| `tools/headless/probe BurstRegressions` | `checks=8 failures=0` |
| `tools/headless/probe FrameHealthAudit` | `checks=8 failures=0` |
| `tools/headless/probe DiagnosticsAudit` | `checks=18 failures=0` |
| `tools/headless/probe MultiTouchAudit` | `checks=5 failures=0` |
| `tools/headless/probe Draw` | `checks=2 failures=0`; zero graphics-object allocations/frame |
| `tools/headless/probe Fuzz` | 57,600 frames, 4 pointer IDs, 0 failures |
| `tools/headless/probe Sweep` | 1,080 matches, 0 stalls, 0 CPU self-deaths |
| `tools/headless/probe CpuHazardAudit 200` | 200 seeds, 0 CPU opening self-deaths |
| `tools/headless/probe ModeSweep` | 45 checks, 0 failures |
| `tools/headless/probe QualityAudit` | `checks=39 failures=0` (6 clean repeats) |
| `tools/headless/probe SkillReliabilityAudit` | `checks=27 failures=0` (6 clean repeats) |
| `tools/headless/probe Balance` | `4.7s .. 8.8s = 1.9x` (unchanged) |

New or expanded coverage across these rounds: `AllocAudit` became a pass/fail allocation-budget gate; `ControlConfigAudit`, `BurstRegressions`, `FrameHealthAudit`, `MultiTouchAudit` and `DiagnosticsAudit` are new; `Fuzz`, `GameplayRegressions`, `Persist` and `SmokeTest` were extended. `QualityAudit` and `SkillReliabilityAudit` are new in `0.3.33`. All are in `tools/headless/battery` / `JUnitSuite`.

---

## 2. Defects already fixed before this round

These were fixed in the prior `v0.3.30` cycle and remain green:

1. **[HIGH] Crown Rush carrier death kept banked objective time.** `updateCrownRush()` now forfeits `crownHold[i]` on every carrier death before dropping the crown. The earlier partial hazard-only fix was replaced with a single path.
2. **[HIGH] Arms Race timeout used dead code and almost always drew.** Timeout now resolves by higher tier → damage dealt → remaining health → draw, using `matchDamageDealt` / `matchDamageTaken`.
3. **[MEDIUM] Three JUnit tests were flaky.** `poiseBreaksAfterFourJabs`, `cpuDoesNotSuicideInAnyHazardArenaOpening` and `radioactiveAndRandomGravityModifiersTransformCombatPhysics` are seeded; `CpuHazardAudit` sweeps deterministic seeds.
4. **[MEDIUM] Render thread busy-looped when over budget.** `GameView` calls `Thread.yield()` in the over-budget branch.
5. **[MEDIUM] Confetti eviction was O(n²) with 120 temporary arrays.** `Particles.make()` uses round-robin tail-swap eviction; `Painter.hsv()` is allocation-free.
6. **[MEDIUM] Match results wrote the profile three times.** `Profile.grantMatchRewards()` produces exactly one synchronous commit for victory and draw.

---

## 3. New fixes in v0.3.31

### 3.1 [MEDIUM] HUD/menu text no longer allocates per frame

`Draw` only counted `Path`/`RectF`/`Paint`/`LinearGradient`, so it stayed at zero while `String`/`StringBuilder` churn continued. Before this round `AllocAudit` measured about **640 B/frame on title**, **0.56–0.73 KB/frame in a duel** and **1.4–1.5 KB/frame in 4P Party**.

**Fix:**

- Added `TextBuf`, a reusable `CharSequence` with an internal `char[]`. `Painter` gained `CharSequence` draw/measure overloads backed by Android's `Canvas.drawText(CharSequence, …)` / `Paint.measureText(char[], …)`.
- `Game` owns two buffers and rewrites every dynamic HUD/title/menu label through `append`, `appendPadded2` and `appendTenths`; `clockText()` and `ammoLabel()` remain only as legacy String helpers and are no longer called by the draw path.
- Local title-chip arrays, how-to lines and editor tool colours became `static final` fields instead of per-frame array literals.
- `AllocAudit` is now a CI gate with budgets of 32/64/128 B/frame. Actual result: **16 B/frame** on all three measured scenes, i.e. the JVM's empty-loop measurement floor.

### 3.2 [MEDIUM] Config B is intentionally 1P-combat-only

The earlier report flagged Config B being ignored in 3P/4P Party as a defect. The user clarified that this is **intentional**: Config B should work only in 1P mode.

**Fix:**

- Added `isSinglePlayerCombat()`, `configBActive()` and `pendingModeUsesConfigB()`. Config B is active only when the profile selects it **and** the current mode is a single-player combat mode.
- `layoutControls()` now removes the old 2P-local Config B button cluster. Football (`M_FOOTBALL_CPU` / `M_FOOTBALL_LOCAL`), `M_LOCAL`, 2P objective modes and `M_PARTY` with 2–4 humans all disable every action button and use Config A joystick controls.
- `readControls()` passes `null` action buttons unless `configBActive()` is true, so hidden buttons can never leak state.
- Settings cards, the lobby subtitle, the how-to screen, the title footer, `README.md` and `prompt.md` now state the 1P-only scope. `ControlConfigAudit` proves 8 single-player cases keep Config B and 10 multiplayer/football cases fall back to Config A without mutating the saved setting.

### 3.3 [LOW] Burst Escape is once per round, not once per life

`Fighter.reset()` used to set `burstReady = true`, so Crown Rush and Arms Race mid-round respawns refreshed the breaker.

**Fix:** `Fighter.reset()` now preserves `burstReady`; a new `grantBurst()` method is called only from `Game.grantRoundBursts()` at match, round, wave and boss boundaries. `BurstRegressions` proves a spent burst survives a real Crown Rush respawn and is re-armed by `nextRound()` / `resetMatch()`.

### 3.4 [LOW] Fuzz now exercises true four-pointer multi-touch

`Fuzz` used one pointer ID and checked only fighters 0/1.

**Fix:** `Fuzz` now drives four simultaneous pointer IDs, random `pointerCancel()`, random `resize()` and invariants over `debugActiveFighterCount()`. A new `MultiTouchAudit` pins a 4-human Party match with four corner sticks, random cancels/resizes, finite-state checks on all four fighters and stale-pointer checks after `pointerCancel()`.

### 3.5 [LOW] Persisted enum-like integers are bounds-checked

`difficulty`, `hairStyle` and `p2HairStyle` were loaded without clamping.

**Fix:** `Profile` now exposes `DIFFICULTY_COUNT` / `HAIR_STYLE_COUNT` and clamps all three on load, alongside the already-clamped `backGear`, `p2BackGear`, `controlConfig`, `customMapSlot` and `starter`. `Persist` includes a corrupt-prefs case that verifies no ordinal can index `DIFF_NAMES` or `HAIR_NAMES` out of range.

### 3.6 [LOW] Historical docs are marked as historical

Older `IMPLEMENTATION-0.3.*.md` notes and `BUG-HUNT-0.3.30.md` now carry a banner pointing to `README.md`, `docs/HEADLESS.md`, `docs/DEVICE-VALIDATION.md` and this report for current claims. `README.md`, `prompt.md`, `docs/HEADLESS.md`, `tools/verify/README.md` and `docs/FIDELITY-AUDIT.md` were refreshed at the time to `v0.3.32` / `versionCode 36` (45 probe sources, 37-probe battery, 147 JUnit checks at the time); they have since been refreshed again for `v0.3.33` / `versionCode 37` (47 sources, 39-probe battery).

### 3.7 [LOW] Crown Rush `+2.5s` bonus now requires K.O. attribution

The residual design note is closed. `Fighter.kill()` clears `lastHitBy` / `lastHitT`; `Game.recordCombatHit()` re-arms attribution when an opponent's damage caused the death. `updateCrownRush()` pays the bonus only when `lastHitBy == rival && lastHitT > 0`. `GameplayRegressions` proves an attributed K.O. pays the bonus and a self-inflicted/environmental death does not.

### 3.8 [INFO] Device-level telemetry and protocol added

Physical-device validation still requires real hardware. `FrameHealth` samples every rendered frame into a preallocated ring buffer and logs p50/p95/p99 frame time, dropped frames, ART GC deltas, battery percent and thermal status every five seconds. `FrameHealthAudit` covers the maths headlessly. In `v0.3.32`, `Diagnostics` is an optional file sink for those snapshots plus lifecycle/touch/audio/user events, exposed through **Settings → DIAGNOSTICS → RECORD / SAVE REPORT**. [`DEVICE-VALIDATION.md`](DEVICE-VALIDATION.md) contains the 30-minute, two-OEM, 4P Party + max FX + hazard-heavy soak, the no-ADB JSONL workflow (commit to `main`, agent retrieves with `git show`), Perfetto/atrace commands, TTS/SoundPool checks and suggested acceptance gates. Running that soak is the remaining release-gate task; it cannot be completed inside the headless sandbox.

---

## 3A. New in v0.3.32 — exportable on-device recorder

The one practical gap after `0.3.31` was that the soak still required a PC with `adb logcat`. `v0.3.32` removes that requirement:

- **`Diagnostics.java`** implements `FrameHealth.ReportSink`. It writes a JSON Lines file to `getExternalFilesDir(null)/diagnostics/` on a daemon thread, with a meta header (version, device, API, refresh rate, session), one report row per five seconds, and event rows for pause/resume, surface changes, `ACTION_CANCEL`, TTS/SoundPool failures and user marks.
- **Settings → DIAGNOSTICS** opens a modal with RECORD / STOP, SAVE REPORT, MARK LAG and CLOSE. `Game.Host` gained **default** diagnostics methods so no existing headless/test host needed rewriting.
- **SAVE REPORT** stops recording and launches `ACTION_CREATE_DOCUMENT`. On Android 9 the file is also directly visible at `Android/data/com.arena.duelist.debug/files/diagnostics/`. No permissions, no AndroidX, no `FileProvider`, no ADB.
- The user commits the `.jsonl` to `docs/device-reports/` on `main`; the agent runs `git fetch origin main && git show origin/main:<path>` and analyses it.
- `DiagnosticsAudit` (18 checks) and a new `SmokeTest` method (147 JUnit checks total) prove the file format, `FrameHealth → sink` path, events and byte-for-byte SAF export.

Full detail: [`IMPLEMENTATION-0.3.32.md`](IMPLEMENTATION-0.3.32.md) and [`DEVICE-VALIDATION.md`](DEVICE-VALIDATION.md).

---

## 4. Prior audit claims that are now stale

Do **not** re-report these from `BUG-HUNT-0.3.30.md` without rechecking current source:

- Balance `4.5..15.0 = 3.4x` → current `Balance` is `4.7..8.8 = 1.9x`, matching README.
- IMPOSSIBLE CPU poise/damage armor extreme stacking → poise is decoupled in `Fighter.damage()` and damage armor is `0.52` rather than `0.36`.
- Bomb Tag `1.18x` carrier haste → now `1.10x`.
- Fixed-stick re-anchor bug → `grabFixed()` resets `baseX/baseY` to `homeX/homeY`.
- `pointerCancel()` clears CPU skill buffers → now human-owned controls only.
- Ragdoll quiet detection Manhattan distance → now Euclidean.
- `Profile.save()` uses async `apply()` and can lose purchases → now `commit()`, with one commit per match result.
- `SoundFx` writes WAV directly without temp file → now writes `.tmp` then renames.
- Crown Rush and Arms Race timeout issues are fully fixed, including K.O. attribution.
- Config B in 3P/4P Party is **not** a bug: it is intentionally disabled because Config B is 1P-combat-only.

---

## 5. Real-device findings and open work

### 5.1 First device report (2026-10-26, HUAWEI ANE-LX1 / Android 9)

A 13.8-minute 1P Quick Fight on Rooftop Dusk produced a complete JSONL report — see [`device-reports/ANE-LX1-20261026-analysis.md`](device-reports/ANE-LX1-20261026-analysis.md). Headline numbers: **23.2 fps**, p50 39.5 ms, p95 61.2 ms, p99 74.4 ms, **19,195 / 19,195 = 100 % dropped frames**, 0 GC events, 0 audio failures, one clean pause/resume, no thermal drift. The device was charging (75 % → 79 %), so battery drain is not measurable from this run, and `thermal=-2` is expected on API 28.

The recorder itself is a success: a real Android 9 phone produced a parseable report with no ADB, and the agent retrieved it from `main` with `git show`.

### 5.2 Still open

1. **Confirm the render-scale win on the phone.** Headless proves the maths, the fallback and unchanged hitboxes; it cannot measure GPU raster cost. Re-run the soak on the same ANE-LX1 with `GRAPHICS: AUTO` and compare p50/p95/dropped. The new `quality_auto_*` events show which tier AUTO settled on.
2. **Verify the skill fix on the phone.** The new `skill_fire` / `skill_buffered` / `skill_buffered_fire` / `skill_denied_cooldown` events quantify how often presses were previously lost.
3. **Combat feel is design-gated.** The player reports that killing an opponent is not exciting and that fighter animation/movement needs improvement, without asking for a difficulty nerf. [`COMBAT-FEEL-PROPOSAL.md`](COMBAT-FEEL-PROPOSAL.md) is a deliberate design-first proposal (impact, K.O. finisher, procedural animation, tension, readability) awaiting agreement. **No combat-feel code has been written.**
4. Longer-term soak coverage: a second OEM and a 4P Party run with heavy effects, once the fps gain is confirmed.

No other confirmed code defect, exploit, data-loss path, crash, unbounded-list condition or per-frame allocation source remains in the repository after `v0.3.33`.

---

## 6. New fixes in v0.3.33

### 6.1 [HIGH] Full-resolution Canvas rasterisation cost ~40 ms/frame on mid-range hardware

The ANE-LX1 report showed a steady ~23 fps with every frame over the 16.7 ms budget. The game draws ~240–300 anti-aliased primitives at `scale = 2.0` (1080p) through a software-backed `SurfaceView` Canvas. GC, memory, audio and lifecycle were all healthy, so this was pure fill-rate/raster cost.

**Fix:** `Game.draw()` can now rasterise into a cached offscreen `Bitmap` at a smaller internal scale and blit it up with a filtered `Paint`. `AUTO` (default) walks `1.00 → 0.88 → 0.76 → 0.66` based on a 90-frame EMA of real `spentNs`, with hysteresis and a change cooldown; HIGH / BALANCED / PERFORMANCE are fixed. **Virtual coordinates and hitboxes are unchanged** because the extra factor is applied only to the offscreen canvas. `QualityAudit` proves identical hitboxes at five landscape sizes plus two square windows, that the target is reused between frames and recreated on resize, and that `OutOfMemoryError` falls back to full-res.

At reduced scale, `drawBackdrop()` halves its element count, hazard loops halve their iterations, and `Particles.setBudget(192)` halves the live particle cap. Measured draw calls on the city arena: **426 → 240 (−44 %)**.

### 6.2 [HIGH] Special-skill presses were discarded during hitstun

`useAbility()` refuses while `hurtT > 0`, and the old 0.22 s buffer also required `hurtT <= 0` while only accepting the last 0.20–0.25 s of cooldown. With a CPU constantly shooting, a quick tap on the skill button was silently thrown away — exactly the reported "sometimes doesn't activate".

**Fix:** a shared `queueSkill()` buffers any human press for 0.45 s (normalised aim) across hitstun, mantles, respawn protection and the cooldown tail, retried every frame by `tick()`. Holding the button refreshes the buffer. A press with more than 0.45 s of cooldown left is refused with a red **COOLDOWN** pulse instead of creating a ghost cast. A buffered press shows **QUEUED**; a finished cooldown shows a gold ready pop. The smaller skill button now needs a deliberate 0.42 drag instead of 0.24, so thumb jitter cannot steal aim. Burst Escape priority is unchanged.

`SkillReliabilityAudit` (27 checks) covers hitstun, cooldown tail, long-cooldown refusal, dead/down, `ACTION_CANCEL`, Config A stick release, drag jitter, aim preservation and held-button behaviour.

### 6.3 [LOW] Telemetry for both fixes

`host.markDiagnostics()` now emits `skill_fire`, `skill_buffered`, `skill_buffered_fire`, `skill_denied_cooldown`, `quality_auto_<pct>` and `quality_<MODE>` so the next device report answers "did it work?" directly.

Full detail: [`IMPLEMENTATION-0.3.33.md`](IMPLEMENTATION-0.3.33.md).

---

*All headless numbers in this report come from the repository's probes or direct source inspection on 2026-10-27. Device measurements in §5.1 come from a real phone; confirming the 0.3.33 fps gain remains an open validation task.*
