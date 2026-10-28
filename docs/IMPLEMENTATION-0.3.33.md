# Implementation — v0.3.33 (`versionCode 37`)

**Date:** 2026-10-27 · **Branch:** `arena/6de1ac53-jarvis-v2`
**Trigger:** the first real-device JSONL soak, [`device-reports/ANE-LX1-20261026-analysis.md`](device-reports/ANE-LX1-20261026-analysis.md), plus the player's note that the special-skill button "sometimes doesn't activate".

## What the device report proved

A 13.8-minute 1P Quick Fight on a HUAWEI ANE-LX1 (Android 9, API 28, 2280×1080, 60 Hz) produced:

| Metric | Value |
|---|---|
| Effective frame rate | 23.2 fps |
| p50 / p95 / p99 frame time | 39.5 / 61.2 / 74.4 ms (medians of 165 windows) |
| Dropped frames | 19,195 / 19,195 = **100 %**, in all 165 windows |
| GC events | 0 |
| TTS / SoundPool failures | 0 |
| Lifecycle | one clean pause/resume, no duplicate loop |

**Measurement correction (v0.4.1):** `FrameHealth` measures simulation + `lockCanvas` + draw + `unlockCanvasAndPost`, excluding the loop's explicit sleep. Surface locking and posting can themselves wait for buffers or display pacing, so the ~40 ms figure cannot isolate CPU rasterisation, GPU/compositor work, or vsync. The field called `dropped` counts measured work intervals above the target; it is not a platform display-present counter. Rendering is a plausible cost, not a proven sole cause. The report showed no GC or audio failures and no clear progressive p50 slowdown; it could not directly measure thermal throttling on Android 9.

## Changes

### 1. Adaptive render scale (the main lever)

`Game.draw(Canvas)` now optionally rasterises into a smaller offscreen `Bitmap` and blits it up to the surface with a filtered `Paint`:

```
AUTO tiers:      1.00 → 0.88 → 0.76 → 0.66
BALANCED fixed:  0.82
PERFORMANCE:     0.66
HIGH fixed:      1.00
```

At 0.66 the fragment work is ~44 % of full resolution. **All virtual coordinates, hitboxes and pointer maths still use the full-resolution `scale`**: the extra factor is applied only to the offscreen `Canvas`, so gameplay is bit-for-bit unchanged. `QualityAudit` proves that every UI hitbox is identical at five window sizes from 800×480 to 2400×1080 and two square windows.

`AUTO` is the default. `GameView` feeds real `spentNs` into `Game.noteFrameTime()` every frame. A 6 % EMA is evaluated in 90-frame windows; a tier changes only when the EMA is above 20.5 ms (down) or below 12 ms (up), with a 2–3 window cooldown, so it cannot oscillate. One fast frame cannot bounce the scale back.

The setting lives in **Settings → GRAPHICS: AUTO** and cycles `AUTO → HIGH → BALANCED → PERFORMANCE`. It is persisted as `Profile.quality` with clamped ordinals, like difficulty and control config. `releaseOffscreen()` drops the cached bitmap on resize, on mode change and on `OutOfMemoryError` (which falls back to full-res rendering rather than crashing).

### 2. Low-detail drawing

When the effective scale is below 0.90 the decorative draw path thins out:

- `drawBackdrop` draws each hill/building/tree twice as wide but half as often, and drops inner window highlights. On the city arena this takes a frame from **426 → 240 paint ops** (−44 %).
- Hazard water/lava/spike loops halve their iteration counts.
- `Particles.setBudget(192)` halves the live particle cap at the lowest tier and restores 384 when scale returns to 1.0. Eviction stays O(1) round-robin.

### 3. Special-skill button reliability

The report "they keep shooting me and the special skill button sometimes doesn't activate" was a real input bug, not just feel. In 0.3.32 `useAbility()` refuses while `hurtT > 0`, and the old 0.22 s buffer *also* required `hurtT <= 0` and only accepted the last 0.20–0.25 s of cooldown. A quick tap during projectile hitstun was silently discarded — under constant CPU fire, very often.

0.3.33 adds a shared `queueSkill()` used by both control schemes:

- Any human skill press is buffered for **0.45 s** (normalised aim direction) when the fighter cannot act: hitstun, mantle, respawn protection, or the last 0.45 s of cooldown.
- `tick()` retries the buffer every frame and fires the moment every gate clears.
- Holding the dedicated button refreshes the buffer, so a long combo stun cannot expire it.
- A press with more than 0.45 s of cooldown left is **not** queued (no ghost cast half a second later). Instead the button shows a red **COOLDOWN 2.3s** pulse explaining the refusal.
- A buffered press shows a cyan **QUEUED** ring; a completed cooldown gives a gold "ready" pop.
- `ACTION_CANCEL`, death, knockdown and round reset still clear the buffer.
- The smaller skill button now needs a deliberate pull (0.42 of travel) before it counts as an aim drag; ordinary thumb jitter no longer steals the aim or suppresses hold-to-fire.
- Burst Escape (Skill+Shield while hurt) keeps its priority — unchanged by design.

New JSONL events let the next device soak prove the fix: `skill_fire`, `skill_buffered`, `skill_buffered_fire`, `skill_denied_cooldown`, and `quality_auto_<pct>` / `quality_<MODE>`.

## Validation

```
tools/headless/build.sh   STUBS=36  ANDROID_API_CHECK=29  GAME=52  HARNESS=96  TESTCHECK=7
tools/headless/battery    39/39 probes green
QualityAudit              39 checks / 0 failures
SkillReliabilityAudit     27 checks / 0 failures
JUnitSuite                150 checks / 0 failures, 3 clean repeats
Robolectric sources        150 @Test methods (3 new v0.3.33 tests, typechecked by build.sh)
AllocAudit                title 20.6 B/frame · duel 16.0 · 4P 16.0 (all inside budget)
Draw                      0.00 graphics objects/frame on title / duel / lobby
Fuzz                      57,600 frames / 0 failures
Sweep                     1,080 matches / 0 stalls
Balance                   4.7 s .. 8.8 s = 1.9×
git diff --check          clean
```

The battery grew from 37 to 39 probes (`QualityAudit`, `SkillReliabilityAudit`); the harness now compiles 96 classes from 47 probe sources.

## What this does **not** claim

Headless verification cannot measure GPU raster cost, ART/JIT behaviour or real touch feel. The 0.66 scale should cut fragment work by ~56 %, but only a physical-device re-soak can confirm the fps. **Re-record with Settings → DIAGNOSTICS → RECORD on the same ANE-LX1 and compare p50/p95/dropped.** The report will now also contain `quality_auto_*` and `skill_*` events.

The combat "excitement" work (animation, movement feel, KO payoff) is deliberately **not** in this release. It is a design-first track: see [`COMBAT-FEEL-PROPOSAL.md`](COMBAT-FEEL-PROPOSAL.md).
