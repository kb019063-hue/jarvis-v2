> **Historical note (v0.3.33):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.33.md`. Do not use the numbers below as current totals.

# Implementation Notes — v0.3.15 (`versionCode 19`)

## Summary

`v0.3.15` overhauls **character visual design, silhouette identity, and motion fluidity** across `Fighter.java`, `Ragdoll.java`, `Game.java`, and `Profile.java` so fighters no longer look stiff, identical, or featureless:

1. **Fluid Martial-Arts Stances & 2-Bone Forward Leg IK (`Fighter.poseNow` / `legPose`):**
   - **Asymmetric Ready Stance & Idle Breathing:** Idle fighters stand in a poised martial-arts fighting stance (lead foot forward, rear foot braced back, forward weight lean) with live chest/shoulder breathing and head gaze tracking toward `(aimX, aimY)`.
   - **Elliptical Sprint Stride & Real Foot-Lift:** Running fighters lift the forward-swinging foot clear of the platform (`lift` up to `6.5 px`) instead of sliding both feet horizontally along `FEET`.
   - **Exact 2-Bone Knee IK:** Solves anatomically forward-flexed knees (`L1 = 14.4`, `L2 = 11.6`, matching `Ragdoll` rest lengths to `< 0.15 px`) so standing `poseError` stays well below `Ragdoll` limits while knees bend naturally during stances, sprints, jumps, and landings.
   - **Airborne Jump Tuck & Landing Knee-Squash (`landSquashT`):** Ascending jumps tuck the lead knee high with a trailing rear leg; touchdowns trigger a cushioned knee-compression spring (`landSquashT`).

2. **Zero-Allocation Verlet Secondary Motion (`Fighter.stepScarf` / `drawScarf`):**
   - A preallocated 5-node Verlet cloth/ribbon chain (`0.00 objects/frame`) trails behind flowing shinobi headbands (`Ninja`), helm plumes (`Knight`), royal scarves (`Crown`), and martial-arts waist sashes (`Classic`, `Spiky`, `Cap`, `Ronin`, `Visor`), reacting to velocity, jump lift, and wind flutter both in live matches and on menu pedestals.

3. **Expressive Anatomy & 8 Iconic Archetype Styles (`Fighter.drawCharacterHeadAndGear` & `Ragdoll.draw`):**
   - **Silhouette & Face:** 2.5D specular head highlight, gaze-tracking eyes with dynamic battle brow, `> <` impact wince (`hurtT`), `X X` ragdoll KO eyes, tapered V-torso, shoulder breadth bar, accented waist belt, and directional martial-arts boots.
   - **8 Distinct Styles (`0..7`):** `0: CLASSIC`, `1: SPIKY` (facing-swept 5-spike anime hair), `2: NINJA` (shinobi headband + metal forehead plate + twin streamers), `3: CAP` (street brawler cap), `4: RONIN` (wide-brimmed samurai kasa hat), `5: KNIGHT` (crested steel gladiator helm + cheek guard), `6: VISOR` (glowing neon cyber visor + ear-fin), and `7: CROWN` (3-spire golden champion crown + jewel).
   - **Distinct Bosses, CPU Rivals & Survival Waves (`Game.java`):**
     - `IRONCLAD` -> `Knight Helm` (`5`), `SKY LANCER` -> `Ronin Kasa` (`4`), `NIGHTFALL` -> `Ninja Band` (`2`), `VOID WITCH` -> `Cyber Visor` (`6`), `THE OVERLORD` -> `Royal Crown` (`7`).
     - 1P CPU opponents and Survival waves equip weapon-matched headgear and rotating rival palettes instead of repeating bald clones.
     - Added `STYLE · <NAME>` quick-cycle pills directly beneath the `1P` and `2P` pedestals in the Supreme Duelist Matchup Lobby (`S_LOADOUT`), and expanded `CUSTOMIZE` (`S_STYLE`) to all 8 styles across every aspect ratio (`720x720` through `3840x2160`).

## Verification

- `tools/headless/build.sh` — clean compile against real Android API 29 (`0` warnings/errors).
- `tools/headless/battery` — **27/27 probes green (`0` failures)** including `JUnitSuite` (`109/109`), `LayoutAudit` (`120/120`), `Draw` (`0.00 objects/frame`), `ProbeFair` (`SYMMETRIC`), `WeaponHandling` (`13/13`), `ShieldTests` (`4/4`), `Sweep` (`300` matches / `0` stalls), and `Fuzz` (`57,600` frames / `0` failures).
