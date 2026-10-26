> **Historical note (v0.3.31):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.31.md`. Do not use the numbers below as current totals.

# 0.3.10 — the bug-hunt checkpoint

No new content this pass. Before adding anything else, the game was audited
end to end: every mode played to completion, every screen walked by tapping its
real hitboxes, every window shape it can be handed, every persisted field, and
the simulation run at four frame rates and in a 57,600-frame input monkey.

Three defects survived. Two are real; one is a leftover from 0.3.8.

## 1. Menus overflowed narrow windows

The menus are laid out in a fixed 540-unit-tall virtual space, so a window that
is not 16:9 has less horizontal room than the 1600x720 the coding environment
renders. Three screens placed things at fixed coordinates and simply ran off
the edge of the world.

Measured with `tools/verify/LayoutAudit.java`, which draws each screen, reads
the real hitboxes and checks they are on screen and do not overlap:

| Screen | What was off screen | At |
|---|---|---|
| Title | the `?` (how to play) button at x = **-24** | 720x720 window |
| Settings | CPU-difficulty button ended at x = 414; reset at x = 484, for a view only 304 wide | narrow window |
| Customize | 5 of 8 colour swatches, 2 of 4 hair buttons | narrow window |

22 failing checks across the sizes tested. After the fix: **80 checks, 0
failures** over ten window shapes from 800x480 to 3840x2160, including square
split-screen windows.

The fix follows the pattern `drawMaps` already used — compute from `viewW`
instead of hard-coding:

- **Title** collapses from the two-column layout to a two-column grid of
  shorter labels below 820 world units, so no button can leave the screen.
- **Settings** stacks the label above its button below 420 units of row width,
  instead of beside it.
- **Customize** wraps swatches and hair buttons onto as many rows as the width
  needs.

All three branches only engage below the widths where the old layout already
fit, so at 1600x720 and every real landscape device the rendering is unchanged.

## 2. Hit-stop froze the match clocks

The round clock and the football clock were decremented inside `stepFight` and
`stepFootball`. `stepMatch` returns early while hit-stop is running, so every
blow that landed froze the clock for the frames it froze the world. A "90
second" round therefore lasted longer — and, because hit-stop is consumed in
whole frames, by an amount that depended on the frame rate.

Measured with `tools/verify/Timing.java`, 10 s of a seeded sword duel:

| Frame rate | Round clock remaining, before | after |
|---|---|---|
| 30 fps | 81.0 | **80.00** |
| 60 fps | 80.3 | **80.00** |
| 120 fps | 81.1 | **80.00** |
| 144 fps | 81.2 | **80.00** |

Up to 0.9 s of drift in ten seconds. With the fighters idle and no combat the
clock was already exact (80.00 at every rate), which is what isolated hit-stop
as the cause rather than the integrator.

The clock now ticks at the top of `stepMatch`, before the hit-stop early return,
and the timeout checks stay where they were.

## 3. A per-frame allocation survived 0.3.8

`updatePickups` allocated a `boolean[2]` on every frame — 60 arrays a second,
for the lifetime of a match. The 0.3.8 probe only counts `Path`, `RectF` and
`Paint`, so it could not see it. It is now a field (`pickupGrab`).

## What was audited and found clean

Every probe below was written for this pass and lives in `tools/verify`.

| Probe | Checks | Result |
|---|---|---|
| `ModeAudit` — every mode played to its result screen | 43 | 0 failures |
| `MenuGraph` — every screen, every button, every exit | 8 screens, 80 taps | 0 failures |
| `LayoutAudit` — hitboxes on screen and non-overlapping | 80 | 0 failures |
| `InputAudit` — stuck sticks, countdown releases, two thumbs, purchase charging, resize | 20 | 0 failures |
| `Persist` — every profile field, purchase safety | 18 | 0 failures |
| `Timing` — 30/60/120/144 fps, extreme steps | 10 | 0 failures |
| `Fuzz` — random taps and drags, 4 seeds x 4 window sizes x 240 s | 57,600 frames | 0 failures |

Concretely, the audit confirmed:

- **Scoring pays once.** Two K.O.s win and count one win; two player K.O.s
  count one loss and reset the streak; a double K.O. awards no point and
  replays; six drawn rounds end the match as a draw rather than looping.
- **Survival and boss progression.** Waves advance one per takedown, the run
  ends on the player's death, and all five bosses spawn in order and end the
  tournament.
- **Football terminates.** The clock ends a 0-0 match as a draw.
- **No screen traps the player.** Back pauses a live match, and a second press
  leaves it; every menu returns to the title.
- **Input cannot get stuck.** A stick held through a pause releases, resuming
  does not inherit the old direction, and a release during the countdown does
  not spend the skill.
- **Buying is safe.** An unaffordable weapon is never bought, a purchase at
  exactly the price succeeds and leaves 0 coins, and three taps on a bought
  weapon charge once.
- **Frame-rate independence.** Jump apex varies by 11 px across 30-144 fps, and
  6 s of sword damage is identical (34.0) at every rate.
- **The simulation never destabilises.** Steps of 0.05 s, 0.2 s and 1.0 s and
  57,600 fuzzed frames produced no NaN, no infinite value, no fighter outside
  the world and no unbounded list.

## Corrections to my own measurements

Four "failures" during this pass were faults in my probes, not the game, and
are recorded here so the numbers above are not taken on trust:

- `InputAudit` reported a skill spent during the countdown. `giveWeapon()` arms
  a 0.35 s grace period, so `abilityT = 0.3167` was that grace period minus two
  frames, not a skill. The check now compares against the value before release.
- `InputAudit` reported both fighters moving from one stick. The probe pushed
  the right stick left on purpose; each fighter correctly followed its own
  stick. The assertion now checks the directions are independent.
- `MenuGraph` flagged RESTART as a dead button: it restarts the match without
  changing screen, which is correct.
- `MenuGraph` flagged a live match not pausing on back: the probe had already
  opened the pause menu before testing.

I also initially audited portrait windows, which the manifest's
`sensorLandscape` makes unreachable — Android letterboxes rather than handing a
tall surface to a landscape activity. The audit is now scoped to the shapes the
app can actually receive.

## Still open

Unchanged by this pass and still known: the CPU never raises its shield
(deferred to the difficulty pass by request), there is no weapon-clash
mechanic, content volume is ~a fifth of the original, and nothing has been
tested on a physical device.

Version 0.3.10, versionCode 14.
