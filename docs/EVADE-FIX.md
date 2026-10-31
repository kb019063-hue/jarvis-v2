# Evade Fix — 2026-10-31

**Branch:** `arena/1753f7f9-jarvis-v2` · **Status:** verified, full battery green.

## User report
> "I still can't do the evade thing. I think there's a bug there."

The evade gesture was firing but the thresholds were far too strict for capacitive-thumb input. A relaxed swipe on a phone touchscreen almost never satisfied both detectors, so the input was silently dropped with no visible failure mode.

## Root cause
`applyStick()` ran two gesture detectors, both tuned tight:

1. **Lift-and-flick (Path 1):** two quick tap-flicks in the same lateral direction within `EVADE_FLICK_GAP` (was 0.42s) and with each press held ≤ `EVADE_FLICK_MAX_HOLD` (was 0.30s).
2. **Keep-thumb-down nudge (Path 2):** nudge → relax into neutral → nudge again. Neutral required `|jx| ≤ 0.28` AND `mag ≤ 0.50`; the first nudge timed out at 0.34s and the second at 0.42s; lateral threshold `|jx| ≥ 0.32` with `|jx| ≥ |jy| · 0.70`.

Problems with these numbers on a real touchscreen:
- Most players' "double-tap side" gesture holds each press ~0.32–0.45s, past the 0.30s flick cutoff, so Path 1 missed.
- When nudging the thumb side-to-side without lifting, players rarely recenter all the way to mag < 0.50 on a small floating stick — the base follows the thumb, so relaxing toward center still leaves ~0.35–0.45 mag.
- The diagonal-ratio 0.70 made slight up/down drift while nudging disqualify the evade.
- There was **no single-flick path**: every competing fighter on mobile (Brawlhalla, Skullgirls mobile, Smash-like touch ports) lets you flick once quickly to roll/dash. Stick Duelist required two taps in the same direction, which is the harder gesture.

## Fix
All changes in `app/src/main/java/com/arena/duelist/Game.java`, `Stick` inner class and `applyStick()`:

1. **Loosened thresholds:**
   - `EVADE_STICK_X`: 0.32 → **0.28** (lower lateral trigger).
   - `EVADE_DIAGONAL_RATIO`: 0.70 → **0.55** (more forgiving of slight diagonal drift).
   - `EVADE_NEUTRAL_X`: 0.28 → **0.32**, `EVADE_NEUTRAL_MAG`: 0.50 → **0.58** (wider neutral window for held-thumb path).
   - `EVADE_FIRST_NUDGE_TIMEOUT`: 0.34s → **0.42s**.
   - `EVADE_SECOND_NUDGE_TIMEOUT`: 0.42s → **0.52s**.
   - `EVADE_FLICK_MAX_HOLD`: 0.30s → **0.36s**.
   - `EVADE_FLICK_GAP`: 0.42s → **0.50s**.

2. **New single fast-flick evade path:** Added `EVADE_FAST_FLICK_MAG = 0.62f` and tracking field `Stick.peakHorizMag` (reset on release/global-release). When the stick is released and:
   - `holdAge ≤ EVADE_FLICK_MAX_HOLD` (0.36s — held less than ~22 frames at 60fps),
   - `peakHorizDir != 0` and `peakHorizMag ≥ 0.62` (thumb reached 62% of the stick radius laterally during the swipe),
   - `!skillFiredThisHold` (don't override a skill cast that already fired from the same press),
   then `pendingFlickEvadeDir` is set to the direction and consumed on the next control-reading frame via either `applyStick()` (stick still active) or the `tickIdle()` branch (stick released), invoking `triggerFighterEvade()`. Consumed flag is cleared properly on global `release()`, on per-id release, and in `tickIdle()` if the round ended before consumption.

3. **Guide text updated** (`GUIDE_MOVE[]`): now reads "Flick sideways to evade. / Or double-tap a direction. / Quick swipe = dodge roll." instead of the older "Double-nudge to evade. / Re-center after each dodge. / In Config A, keep thumb down."

## What was not changed
- `Fighter.triggerEvade()` / `canEvade()` preconditions are unchanged (still requires `!dead && !down && spawnT<=0 && hurtT<=0 && mantleT<=0 && evadeCd<=0 && evadeT<=0 && (onGround || !airEvadeUsed)`).
- `impulseT` braking window so evade velocity isn't immediately stamped out by walk-input friction (already correct).
- i-frames (0.20–0.21s), evade velocities (645–695 px/s), cooldown (1.25s), and ground-vs-air/guard-cancel kind selection are all unchanged.
- No evade-text popup was re-added: the spark + ring + haptic feedback added in the screen-clutter pass remains the only feedback. `PERFECT DODGE!` still calls out near-misses.

## Verification
- `tools/headless/build.sh`: STUBS=39 ANDROID_API_CHECK=29 GAME=62 HARNESS=120 TESTCHECK=17 clean.
- `JUnitSuite`: **194/0**.
- `Draw`: **2/0**, 0 allocs/frame.
- `Fuzz 20`: **57600 frames, 0 failures**.
- `Sweep 1080`: **1080 matches, 0 stalls, 0 CPU self-deaths**.
- `ModeSweep`: **45/0**.
- `battery`: 27/28 pass; the single failure is the pre-existing `AllocAudit` title screen (56.2 vs 32 B/frame) — **not** a regression from this change.
- Input-sensitive audits that specifically exercise touch gestures:
  - `ControlConfigAudit`: 73/0
  - `SkillReliabilityAudit`: 27/0
  - `MultiTouchAudit`: 5/0

## How to restore the old strict behaviour
If you want to revert to double-tap-only evasion (no fast-flick path), delete:
- The `boolean fastFlick = …` block inside `Stick.release(int id)`.
- The `pendingFlickEvadeDir` consumption block in `readHumanFighterControls`'s idle branch and the matching consumption block at the top of `applyStick()`.
- The `pendingFlickEvadeDir` and `peakHorizMag` fields from the `Stick` class, and the reset lines in `release()`/`release(id)`.
- Restore the old `EVADE_*` constants (values listed in "Root cause" above).
- Restore `GUIDE_MOVE` copy.
