> **Historical note (v0.3.31):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.31.md`. Do not use the numbers below as current totals.

# Stick Duelist `v0.3.24` (`versionCode 28`) — 48-Weapon Bug-Fix & Balance Overhaul

## Overview

Before beginning Phase 15, all `48` weapons (`Weapons.java`, `Fighter.java`, `Game.java`, `Projectile.java`, and `Cpu.java`) underwent a deterministic mechanical diagnostic, hitbox/trajectory audit, and symmetric 1v1 + dodging-TTK balance pass.

- **Fair-TTK Spread (`Balance` probe across all `48` weapons, 9 seeds each):** tightened from **`5.7s .. 14.5s (2.6x)`** (with spike outliers up to `23.3s`) down to **`5.7s .. 10.2s (1.8x)`**.
- **Alternating Swing Accuracy (`48/48` weapons at `72 px`):** `100%` hit reliability across both `punchHand = 0` and `punchHand = 1`, with `0.0` self-damage on all basic attacks and release skills.

## Weapon Bugs Uncovered & Fixed

1. **50% Alternating Left-Jab Whiff on `Fists`, `Gauntlets`, and `Hover Boots` (`Fighter.java`, `Game.java`):**
   - `startAttack()` alternates `punchHand` each swing; on `punchHand == 1`, `HAND_R` retracted to `14 px` while `HAND_L` was clamped to `23 px` and ignored by `resolveMelee`, missing every odd punch at normal engagement range (`72 px`).
   - **Fix:** Extended `HAND_L` to full `32 px` reach during `punchHand == 1` jabs, routed `offTipX()`/`offTipY()` for `isFistStyle()`, and added `offHand -> offTip` + `Hover Boots` thruster-kick contact checks in `resolveMelee`.

2. **`140°` Over-Rotation & Backward Knockback on `Dual Sabers`, `Nunchucks`, and `Cyber Tonfa` (`Fighter.java`, `Game.java`):**
   - `+2.45 rad` (`+140°`) swing offset wrapped weapons behind the attacker's legs at peak active frames (`cos(2.45) = -0.77`), pulling hit enemies backward into the attacker.
   - **Fix:** Tuned dual-wield/baton arcs to `-0.68 .. +1.46 rad` (`-39° .. +45°`) and anchored horizontal melee knockback sign away from the attacker (`forwardCos >= 0.36f`).

3. **`Bomb` `90.6` Self-Damage Cluster Suicide & Missing Sight-Loft (`Game.java`):**
   - Cluster Bomb skill (`3` bombs) detonating on a nearby enemy dealt `90.6` self-damage in one frame, and horizontal basic throws had zero upward loft.
   - **Fix:** Added parabolic sight-loft (`vy -= 175f * |dirX|`) in `spawnShot` and exempted the thrower and teammates from friendly bomb HP damage in `explode()`.

4. **Unsafe Pit/Block Teleports & Post-Blink Whiffs on `Blink Dagger`, `Portal Gun`, and `Ninja Scroll` (`Game.java`):**
   - `ty + FEET > hr.top - 24f` failed when blinking horizontally off elevated platforms over floor hazards and ignored tall solid `BLOCK` walls; `Blink Dagger` slid away (`vx = dirX * 260f`) after turning; `Ninja Scroll` blinked past close enemies and fired all 3 talismans away from them (`0.0` skill damage at `140 px`); `Portal Gun` basic hits launched foes `-48 px` up (`vy = -320f`) out of follow-up shots.
   - **Fix:** Added `findSafeBlinkPoint()` verifying solid-block clearance and hazard-free floor support; anchored `Blink Dagger` into a forward backstab lunge; added tactical spacing/escape blink + post-blink target acquisition on `Portal Gun` and `Ninja Scroll`; tuned basic `Portal Gun` hits to a chest-level Rift Jolt (`-12 px`, `vy = -125f`) while keeping empowered skill warps airborne.

5. **Passive Held-Blade `CLANG!` Auto-Immunity & Non-Bullet Deflection Bugs (`Game.java`):**
   - `passiveBlockCd = 0.36f` (`2.8` free auto-blocks/sec) with a wide `p.r + 11f` guard allowed melee fighters walking forward without swinging or shielding to negate nearly `100%` of slower ranged weapons (including rockets, singularities, potions, hooks, and fire!). Active swings also hijacked `Boomerang`/`Yo-Yo` string ownership (`p.owner = foe.id`) and reflected `Pyro Torch` flames like bullets.
   - **Fix:** Tuned passive steel-catch to `2.15s` cooldown (`dist <= p.r + 6.5f`, physical projectiles only); made `Pyro Torch` flames bypass thin blade deflection (requiring Shield or spacing); made `Void Scepter` singularities collapse on blade contact and `Alchemist Flasks` shatter; made `Boomerang` & `Yo-Yo` reverse onto `returning = true` on blade parry or wall/floor graze without losing owner linkage; restricted auto-aimed `DEFLECT!` to bladed/canopy/plasma weapons while blunt `Nunchucks`/`Cyber Tonfa` execute `PARRY!`.

6. **Off-Hand / Rear-Blade Parry & Clash Coverage (`Game.java`):**
   - Added `Cyber Tonfa` off-hand baton to `sweptBladeShotDistance` and added dual-wield (`Dual Sabers`, `Cyber Tonfa`) + double-ended (`Plasma Glaive`) segments to `resolveBladeClash`.

7. **`Paint Brush` Basic Ink Splatter, `Rocket` Direct-Hit Scaling, `Chakram` Prism Ricochet, `Chain Hook` Whiplash, & `Engi Wrench` Turret Cap (`Game.java`, `Projectile.java`):**
   - Basic `Paint Brush` sweeps now fling a short-range chromatic ink droplet; `Rocket Launcher` deals full `100%` warhead damage on direct body impact (`d < 36f`); `Chakram Rings` bank `28%` toward nearby foes on wall/floor ricochets; `Ice Staff`, `Ninja Scroll`, and `Astral Staff` trigger elemental micro-bursts on terrain impact; `Void Scepter` implosions deal radial collapse damage; `Chain Hook` stuns on pull and performs an upward whiplash slam inside `155 px`; `Engi Wrench` recycles oldest sentry above `2` active drones.

8. **48-Weapon Magazine/Cadence Rebalance & CPU Ranged Kiting/Ballistics (`Weapons.java`, `Cpu.java`):**
   - Rebalanced damage, projectile speeds, magazine sizes, and reload times (`1.35s .. 2.15s`) across all ranged/throw weapons while keeping every melee weapon strictly `<= 31` raw DPS and `Energy Blade` `< 1.10x` `Sword` DPS (`1500` coins top price preserved).
   - Fixed `Cpu.java` projectile speed lookup (`Weapons.DEFS[w].speed`), eliminated double-lofting on `Bow`/`Kunai`/`Alchemist Flask`, widened diagonal line-of-sight ranged elevation (`225 px`), and added overhead-safe cornered vault escapes against melee rushers.
