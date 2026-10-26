> **Historical note (v0.3.31):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.31.md`. Do not use the numbers below as current totals.

# Stick Duelist `v0.3.26` (`versionCode 30`) — Phase 16: Joystick Double-Move Evasion Techniques, Perfect Dodge Counter Surge, Patrolling Plasma Sawblades, 3-Slot Map Editor & Daily Bounty

## Overview

Phase 16 introduces responsive **one-stick Evasion Techniques** triggered by moving the joystick twice quickly, alongside **Perfect Dodge Counter-Strike Surges**, **Patrolling Plasma Sawblades** (`Maps.SawBlade`), **4 new curated arenas** (`32..35` → `36` total), **3 Custom Map Save Slots**, and a daily curated **Daily Bounty Bout** (`+150` coins), while preserving `0.00` per-frame heap allocations (`Draw`), `1.7x` fair-TTK weapon balance across all `50` weapons, and `100%` pass rate across all `27` headless probes and `142` Robolectric/JUnit checks:

1. **Dual-Path Joystick Double-Move Evasion Engine (`Game.java`, `Fighter.java`):**
   - **Two seamless touchscreen gestures on the single combat stick:**
     1. **Held-Thumb Double-Nudge:** Push left/right (`|jx| >= 0.48`), relax briefly toward stick neutral (`|jx| <= 0.25 && mag < 0.46` within `<= 0.24 s`) **without lifting your thumb**, then push the same horizontal direction again (`<= 0.32 s`). Because the thumb never lifts, players can evade freely even while the outer skill ring is `100%` gold without accidentally firing their release skill.
     2. **Quick Lift-and-Flick Double-Tap:** Flick left/right (`<= 0.15 s` hold), release, and flick the same direction again within `<= 0.28 s` (automatically disarmed if the first release fired a weapon skill).
   - **Three Context-Sensitive Evasion Techniques (`1.25 s` cooldown, `0.90 s` under `Turbo` modifier, cliff-safe ground braking, fighter body-push phase-through, and zero-allocation cyan ghost afterimages):**
     - **Ground Phantom Roll (`evadeKind = 0`):** Low-profile `0.24 s` (`695 px/s`) combat roll / sidestep with `0.21 s` invulnerability frames that crosses cleanly through enemy bodies, melee swings, bullets, bombs, active Laser Gates, and Plasma Sawblades while braking safely at unguarded outer cliff lips.
     - **Guard-Cancel Vault Roll (`evadeKind = 1`):** Double-moving sideways out of an active Energy Shield (`shieldOn` or `0.28 s` guard-cancel window) vaults out of block pressure (`655 px/s`, `-95 vy`) without spending shield HP.
     - **Aerial Phantom Air-Dash (`evadeKind = 2`):** Airborne horizontal burst (`645 px/s`, `0.21 s`) with brief gravity arrest (`1` air-dash per jump/airtime, resetting upon landing or ledge mantle).
   - **Live Joystick HUD Feedback:** Crisp cyan side chevrons flank each fighter's joystick ring when evasion is ready, pulsing bright sky-cyan (`#38BDF8`) during an active evade or Counter-Strike Surge.

2. **Perfect Dodge & `+25%` Counter-Strike Surge:**
   - Phasing narrowly through an active enemy melee swing, hostile projectile, active `Plasma Laser Gate`, or spinning `Plasma Sawblade` triggers **`PERFECT DODGE!`** (`rewardPerfectDodge`):
     - Refunds **`1.15 s`** of weapon Special Skill cooldown (`abilityT`),
     - Arms a **`0.65 s` Counter-Strike Surge** (`counterSurgeT`, rendered as dual cyan-gold hand halos) that boosts the fighter's next unshielded melee or projectile hit by **`+25%` damage** (`COUNTER!`),
     - Trims basic attack recovery (`cooldown <= 0.05 s`) for an immediate punish, and tracks `profile.perfectDodges`.

3. **Tactical CPU Evasion (`Cpu.java`):**
   - `NORMAL..IMPOSSIBLE` (`tier >= 1`) CPUs phantom-dodge through approaching `Plasma Sawblades` (`safeEvadeDir` verifies arena bounds, pit/lava safety, and landing footing).
   - `HARD..IMPOSSIBLE` (`tier >= 2`) CPUs tactically evade imminent projectiles (`shotThreatT <= 0.18..0.24 s` when guard is low/broken or mixing up defense) and cross-up enemy release-skill lunges.

4. **Patrolling `Plasma Sawblades` (`Maps.SawBlade`) + 4 New Arenas (`32..35` → `36` Stages) + 3-Slot Map Editor (`SAW` Brush `11`):**
   - Deterministic rail-mounted spinning sawblades (`xAt`/`yAt`) dealing `15` slice damage + lateral knockback (`0.72 s` `sawHitCd` immunity), blockable with Energy Shield (`SAW GUARD`) or phaseable via Evasion for a `PERFECT DODGE!`.
   - **4 New Stages (`Maps.ALL` expanded from `32` → `36`, symmetric `9×4` / `6×6` grid):**
     - `32` **Phantom Dojo** — Moonlit cyber-dojo rooftop with twin floor-skimming sawblades and central Skill Pylon.
     - `33` **Sawblade Sanctum** — Multi-tier forge pairing patrolling sawblades, shock bumpers, and central Laser Gate.
     - `34` **Mirage Rift** — High-mobility warp & updraft canyon with vertical and upper-deck sawblade rails.
     - `35` **Eclipse Bastion** — Grand 36th milestone fortress combining twin alternating Laser Gates, dual sawblade rails, warp portals, and hyper-pylon.
   - **Custom Map Editor Upgrades:** Added `12`th brush **`SAW`** (`;S,baseX,baseY,ampX,ampY,freq100,phase100,r,color` codec) plus **`SLOT 1..3`** (`A_ED_SLOT`) in the top toolbar so players can build and persist **3 independent custom arenas**.

5. **Daily Bounty Bout (`A_DAILY_BOUNTY`) & `12` Claimable Achievements (`Profile.java`):**
   - Launched from the **Trophies & Daily** modal (`FIGHT +150`), curating a daily arena, battle modifier, and high-tier rival loadout from `currentEpochDay()` and awarding **`+150` bonus coins** upon first daily clear (`REPLAY` available anytime afterward).
   - Expanded Trophies grid to `2×6` (`Profile.ACH_COUNT = 12`):
     - **Phantom Dancer** (`+200` coins) — *Land 5 Perfect Dodges in battle.*
     - **Bounty Hunter** (`+180` coins) — *Win a Daily Bounty challenge bout.*

## Verification Summary

- `tools/headless/build.sh` — `0` errors across API 29 `android.jar`, `39` game classes, `69` probe classes, and Robolectric test sources.
- `tools/headless/battery` — **`27/27` probes green**:
  - `JUnitSuite`: `142/142` checks passed (`0` failures)
  - `LayoutAudit`: `120/120` checks (`0` overlaps / `0` overflows across all `10` viewports including `540×540`)
  - `PickerFlow`: `88/88` checks (`50/50` weapons reachable)
  - `CpuClimb`: `145/145` platform climbs across all `36` stages (`0` failures)
  - `Sweep` & `Stall`: `1,080/1,080` matches across all `36` stages (`0` stalls, `0` CPU self-deaths)
  - `Balance`: `5.7s (fastest) .. 9.9s (slowest) = 1.7x` fair-TTK spread across all `50` weapons
  - `Draw`: `0.00` per-frame `Paint`/`Path`/`RectF`/`LinearGradient` allocations
