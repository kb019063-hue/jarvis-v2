> **Historical note (v0.3.33):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.33.md`. Do not use the numbers below as current totals.

# 0.3.14 — Weapon grip kinematics, live stick-whip swinging & downward torso parry

`versionCode 18`, `versionName 0.3.14`.

## 1. Realistic weapon grip & two-handed arm interaction (`Fighter.java`, `Ragdoll.java`)

Previously, `HAND_L` hung idle behind the fighter's hip for every weapon, elbows
interpolated along a flat line (`0.55f`) instead of bending, `Dual Sabers` drew
both blades on `HAND_R`, `Spear` was pinched by its very back end with one hand,
`Bow` never pulled its string, and `Pistol` flipped upside-down when aiming left.

0.3.14 reworks skeleton kinematics and weapon layering:

- **2-bone analytic elbow IK (`arm`):** Both arms bend naturally downward/back
  at `ELBOW_L` and `ELBOW_R`, and `Ragdoll` uses symmetric left/right arm bone
  lengths so two-handed poses track cleanly with minimal `poseError`.
- **Foreground grip layering (`drawSkeletonBase` / `drawForegroundGrip`):**
  Weapons sit between the rear arm and lead arm, with outlined closed grip hands
  drawn directly over hilts, shafts, strings and pistol grips.
- **Per-weapon grip stances (`poseNow` & `drawWeapon`):**
  - **Spear & Hammer:** Counter-balanced shafts extend behind `HAND_R` (with
    butt-cap / pommel) while `HAND_L` reaches forward along the shaft to grip
    the fore-wrap.
  - **Sword & Energy Blade:** Extended two-handed hilts (`-12..+2`) with
    crossguard and pommel; `HAND_R` holds behind the guard while `HAND_L` grips
    the pommel so both arms drive slashes and parries.
  - **Dual Sabers:** True dual-wielding — `HAND_R` wields the primary saber and
    `HAND_L` wields an independent off-hand saber (`drawOffHandWeapon`,
    `offHandWeaponAngle`), with both blades active in melee and bullet parries.
  - **Bow:** `HAND_R` extends forward holding the bow riser while `HAND_L` pulls
    a live two-segment elastic bowstring and nocked arrow back toward the chest.
  - **Pistol:** Upright orientation when aiming left (`scale(1, -1)` when
    `cos(angle) < 0`) so sights stay on top and the grip stays in `HAND_R`,
    supported underneath by `HAND_L` in a two-handed Weaver stance.
  - **Fists:** Martial-arts guard with both hands raised and alternating left
    jab / right cross punches.

## 2. Live stick-driven blade swinging & downward torso bullet deflection

- **Rotational stick-whip physics (`whipOffset`, `whipVel`, `bladeAngVel`):**
  Rotating or flicking the joystick injects weapon-mass-scaled angular velocity
  into held melee weapons **even when far from the opponent or while basic
  attacks are on cooldown**, rendering a zero-allocation 5-sample tapered
  motion-blur slash ribbon (`drawSlashTrail`).
- **Downward torso slash vs Energy Shield (`Game.applyStick`):**
  - When holding a melee blade/polearm, **flicking downward** (`triggerDownwardSlash`),
    **sweeping the stick**, or **holding diagonal down-forward/back** whips the
    blade downward across the front torso and legs instead of immediately hiding
    the weapon behind the bubble shield—allowing players to reactively slice and
    deflect incoming torso bullets (`DEFLECT!`) back toward the shooter.
  - Holding **straight down** past the `0.17 s` chop window seamlessly raises
    the Energy Shield dome (and floor weapon swaps still trigger on frame 1).
- **Manual kinetic stick-whip hits (`whipMeleeActive`):** Rapidly whipping a
  melee blade/polearm (`|bladeAngVel| >= 7.8 rad/s`) can also land kinetic
  strikes (`0.72x` damage) and blade-on-blade clashes between auto-swings.

## 3. Verification

All 27 headless probes pass with `0` failures, including `JUnitSuite` (`105 / 105`),
`Draw` (`0.00 objects/frame`), `WeaponHandling` (`13 / 13`), `ProbeFair`
(`SYMMETRIC`), `CpuClimb` (`41 / 41`), and `Sweep` (`300` matches, `0` stalls,
`0` `cpuSelfDeaths`).
