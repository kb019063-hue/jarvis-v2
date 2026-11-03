# 0.4.7: weapon grip presentation pass (draw-only)

## Scope

The player chose to work on how characters **hold weapons**: idle carry poses,
two-handed grips, contextual grips (shield / evade / reload) and gun stances.
Everything in this round is a **draw-only** change in `Fighter.java`: a new
`presentationAngle(base)` wrapper is used exclusively on the draw path
(`drawWeapon`, `drawOffHandWeapon`). Combat still uses `currentWeaponAngle()`,
`handX()/handY()` and `weaponReach()` untouched, and `visualContactActive()`
(melee swing or live whip/parry window) forces the drawn angle back to the exact
hit-test angle, so no hitbox, hit window, damage value, cooldown, projectile
origin or CPU decision can change.

What shipped:

- **Idle carry poses** — `idleCarry()` detects a pure carry state (alive,
  standing, not attacking/shielding/whipping/casting/mantling/spawning, outside
  every contact window) and `carryBias()` adds a per-weapon-family rest angle:
  blades forward with tip low, polearms/staffs shouldered up, heavy tools and
  thrown gear carried low, guns and launchers lowered, bow dipped. The sword no
  longer rests sweeping back over the shoulder.
- **Two-handed grip polish** — `isTwoHanded()` marks the 30 weapons whose
  off-hand braces on the same weapon; `drawWeapon()` now draws dark grip-wrap
  bands (with a colored cord) at the main hand and at the off-hand's shaft
  position (computed in weapon-local space, exactly like the bow-string
  transform). The fist circles drawn later in `drawForegroundGrip()` sit on top,
  so both hands read as gripping the shaft.
- **Contextual grips** — while shielding, the weapon is braced back-and-up
  behind the Aegis dome; during a phantom evade the weapon lags behind the roll
  (`evadeDir` bias over `EVADE_DUR`); the existing mantle hand-plant and skill
  cast stances are unchanged.
- **Gun stances** — ranged reloads dip the weapon down mid-cycle
  (`reloadT / Weapons.reloadTime`), and ranged attacks get a small draw-only
  recoil kick. Ranged swings have no melee window, so these biases can never
  coincide with a hit test.

## Verification and limits

- `tools/headless/build.sh` → `STUBS=39 ANDROID_API_CHECK=29 GAME=62 HARNESS=120 TESTCHECK=17`.
- **Gameplay-neutral evidence:** `tools/headless/parity-baseline` (neutral
  stage) prints the identical current trace `Sword vs Bow … trace=8ad114b1277feb7b`
  both with and without this change (verified by `git stash` / rebuild / rerun);
  `Pistol vs Hammer` and `Spear vs Katana` match the v0.3.33 baseline exactly.
  The pre-existing `Sword vs Bow` hash drift versus the v0.3.33 baseline exists
  on the clean tree too (attacks/shotFrames/damage identical), so it is not from
  this round.
- Full `tools/headless/battery`: **all probes green** (~69 s), including
  `JUnitSuite` 194/194, `RealismAudit` 25/25, `CharacterMotionAudit` 24/24
  (identical live combat/movement/hitbox/CPU traces across all 4 character
  styles), `CombatFeelAudit` 49/49, `WeaponHandling` 13/13, `Fuzz` 57,600/0,
  `Sweep`/`Stall` 1,080/0.
- `AllocAudit` 5/5 (0.0 B/frame on all measured scenes) and `Draw` 2/2
  (0 graphics objects/frame on the match draw path): the grip bands use only
  reusable `rrect`/`stroke` calls and allocate nothing.
- Visual evidence: re-rendered `tools/headless/probe Shots` + `render_menu.py`.
  `grip-spear-vs-bow`, `match`, `shield-block`, `phantom-evasion-saws` and
  `customize-archetypes` show the new carry angles, braced shield pose, evade
  lag and two-handed grip wraps; `sword-deflect` shows an active swing rendering
  the exact combat angle as before.

## Limits

- Biases are per-family constants, not per-weapon hand-tuned arcs; individual
  exotic weapons (e.g. Battle Guitar) share their family's carry angle.
- The reload dip and recoil kick are visible in motion; single still frames
  only show them mid-cycle.
- No physical-device frame-rate measurement was run; this round adds only a
  handful of stroke calls per fighter per frame and `Draw`/`AllocAudit` prove
  zero new allocations.
