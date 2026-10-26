> **Historical note (v0.3.31):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.31.md`. Do not use the numbers below as current totals.

# Implementation Notes — `v0.3.30` (`versionCode 34`)

## Jump Feel Redesign

The jump used one fixed impulse (`-685 px/s`) against `1400 px/s²` gravity. Every upward push produced the same height, a late jump press was lost, diagonal takeoffs needed a very deep stick deflection, and the near-symmetric arc kept fighters airborne for about `0.97 s`. Normal takeoffs also had no sound or visual cue.

### Changes

- **Variable jump height:** a quick release-up makes a short hop; holding up through the first `0.22 s` preserves the full jump. The simulation tracks the human hold independently from the one-shot jump press, so CPU/legacy input continues to receive the full route jump.
- **Punchier arc, same route clearance:** launch speed is `728 px/s`, rise gravity `1500 px/s²`, and fall gravity `2200 px/s²`. At 60 Hz, the held human jump measures about **171 px high / 0.88 s airtime**; a one-frame up tap measures about **62 px / 0.52 s**. Full jumps still clear the intended `120–140 px` tier steps.
- **Forgiving timing:** jump presses buffer for `0.12 s` before landing, and ledge coyote time is `0.12 s` (up from `0.10 s`). A buffer expires rather than triggering later if the player pressed too early.
- **Better stick ergonomics:** the vertical trigger moved from `0.58` to `0.52` of the stick radius. This keeps the existing modest upward-aim gesture below the jump threshold while making diagonal up-forward takeoffs easier. The stick must return past `0.38` before another jump press is armed; holding up through touchdown does not auto-bunny-hop. The in-game How To Play screen now explains tap-versus-hold and diagonal takeoffs.
- **Takeoff feedback:** normal jumps play the existing synthesized jump cue and spawn a small dust puff. Jump pads keep their stronger launch intact when up is released.
- **Input hygiene:** taking damage, going down, pausing, or globally releasing controls clears stale landing buffers; externally launched pad/bumper/portal motion is not clipped by jump-cut logic.

### Regression Coverage

- Added `tools/verify/JumpFeel.java` and included it in the headless battery. It checks the modest-up non-jump threshold, diagonal takeoff, tap/full apex separation, prompt landing, exactly one takeoff cue, no held-input repeat, landing-buffer success/expiry, coyote jump and jump-pad boost preservation (**14 checks, 0 failures**).
- Added `SmokeTest.jumpSupportsShortHopsLandingBufferAndEdgeGrace` for short/full jump height, buffered touchdown input and coyote time.
- `Timing` continues to check frame-rate-independent apex (under `12 px` spread); the new arc lands in about `0.87–0.88 s` at `30–144 fps`.

No physical-device touch-feel or audio test was available in this environment. The stick threshold and hold duration still need playtesting on a range of phone sizes and touch panels.
