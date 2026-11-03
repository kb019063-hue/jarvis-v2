# 0.4.8: movement polish (footstep dust, landing ripple, run streaks)

## Scope

The player asked to keep polishing "how characters move". This round adds three
purely cosmetic movement cues. None of them touches simulation state, timers,
hitboxes or the gameplay RNG:

- **Footstep dust** — while a fighter runs on the ground (`|vx| > 110`), a small
  surface-tinted dust puff spawns at each foot strike. Strike timing is derived
  from `walkPhase / PI` bucket changes (the same phase that drives the gait's
  foot lift), tracked in a new `Fighter.lastStep` field. The code path never
  calls `Game.rnd`, so authoritative traces are bit-identical.
- **Heavy-landing ripple** — landings from `preVy > 620` now also emit a soft
  white ground ring in addition to the existing dust burst and wobble.
- **Run streaks** — a fast grounded sprinter (`|vx| > 235`) trails three short
  draw-only motion lines behind the torso/hips, alpha scaling with speed. Drawn
  at the top of `drawSkeletonBase()`, so both the live fighter and the customize
  preview get them; skipped while dead/down/airborne/spawning.

## Verification and limits

- `tools/headless/build.sh` → `STUBS=39 ANDROID_API_CHECK=29 GAME=62 HARNESS=120 TESTCHECK=17`.
- **Gameplay-neutral evidence:** `tools/headless/probe GameplayParity --neutral`
  prints `Sword vs Bow … trace=8ad114b1277feb7b`, `Pistol vs Hammer … f69998fb35a823f`,
  `Spear vs Katana … e9cc847dcdeafb39` — identical to the pre-change tree (the
  `Sword vs Bow` drift versus the v0.3.33 baseline is pre-existing and unchanged:
  same attacks=23, shotFrames=501, damage=237.04688).
- Full `tools/headless/battery`: **all probes green** (~96 s), including
  `JUnitSuite` 194/194, `Fuzz` 57,600/0, `Sweep`/`Stall` 1,080/0, `Balance`
  4.8s..9.0s = 1.9x.
- `AllocAudit` 5/5 (0.0 B/frame) and `Draw` 2/2 (0 graphics objects/frame): the
  new FX use the pooled particle system and plain strokes, allocating nothing.
- Re-rendered `Shots` frames show the footstep/landing dust; run streaks appear
  only while actually sprinting, so still frames mostly show them on dash frames.

## Limits

- Footstep rate follows the gait phase, so it scales with speed automatically;
  very slow walks intentionally produce no dust.
- Streaks are horizontal lines; no directional blur or afterimage was added for
  flyers (the phantom-evade ghosts already cover airborne motion).
- No physical-device frame-rate measurement was run; the additions are a few
  pooled particles per step and three strokes per fast runner per frame.
