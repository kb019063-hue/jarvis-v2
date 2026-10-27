> **Historical note (v0.3.33):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.33.md`. Do not use the numbers below as current totals.

# Stick Duelist `v0.3.25` (`versionCode 29`) — Phase 15: Arms Race Ladder, Plasma Laser Gates, 50-Weapon Milestone & Weapon Mastery

## Overview

Phase 15 expands Stick Duelist across modes, stage hazards, weapon mechanics, custom map creation, and long-term progression while preserving zero per-frame allocations (`Draw = 0.00`), `1.7x` fair-TTK weapon balance across all `50` weapons, and `100%` pass rate across all `27` headless probes and `139` Robolectric/JUnit checks:

1. **`ARMS RACE` (`M_GUNGAME = 10` / Title `"ARMS"` Chip) — 6-Tier Gun-Game Escalation Mode:**
   - Accessible from the symmetric `4×2` Title arcade chip grid (`ARMS`), supporting both **1P vs CPU** and **2P Local** (`A_GUNGAME_HUMANS`) inside the *Supreme Duelist* matchup lobby (default showcase stage: *Laser Vault*).
   - Each match generates a deterministic 6-tier weapon ladder drawn across distinct combat families (Tier 1 Agile Blades → Tier 2 Precision Ranged → Tier 3 Polearms & Chains → Tier 4 Elemental & Tech → Tier 5 Apex Power → Tier 6 **Golden Fists**).
   - Continuous `95 s` arena brawl with `1.05 s` rival respawns and suppressed sky weapon drops: every K.O. promotes the killer up a tier with floating promotion callouts, healing (`+22 HP`), and instant skill readiness, while self-destructs never gift free tier promotions to opponents.
   - Reaching Tier `6/6` equips **Golden Fists** (`goldenFists = true`: `+14%` sprint haste + radiant golden knuckle aura); landing the final Golden Fists K.O. wins the match immediately (`+85` base coins, tracked in `profile.armsWins`).
   - Live 6-pip HUD progress bar displays both fighters' current tier (`TIER X/6` / `TIER 6/6 · GOLDEN FISTS!`), and timeout tiebreakers resolve cleanly by highest tier then remaining HP.

2. **Cycling `Plasma Laser Gates` (`Maps.LaserGate`) + 4 New Arenas (`28..31` → `32` Curated Stages) + Editor Brush `10` (`LASER`):**
   - Deterministic 3-state stage hazard (`SAFE` `2.75 s` → `CHARGING` `1.0 s` blinking warning beam → `ACTIVE` `1.25 s` triple-layer plasma beam) that zaps unshielded fighters (`15` damage, lateral recoil, `1.2 s` thermal burn, and `0.85 s` `laserZapCd` per-fighter immunity) while Energy Shields absorb `85%` of the beam shock.
   - CPU tactical awareness (`Cpu.java`) reads `arena.worldTime` to pause outside charging/active beams or vault onto overhead catwalks (`Sweep = 960/960` matches across all `32` maps with `0` stalls and `0` CPU self-deaths).
   - **4 New Stages (`Maps.ALL` expanded from `28` → `32`, `8×4` / `6×6` responsive grid):**
     - `28` **Laser Vault** — Twin phase-alternating security gates flanked by overhead catwalks and a central Skill Pylon.
     - `29` **Prism Citadel** — Multi-tier crystal battlements with staggered cyan prism beams, warp portals, and updraft vents.
     - `30` **Dynamo Foundry** — Industrial conveyor floor with central plasma gate, shock bumpers, and fusion barrels.
     - `31` **Apex Colosseum** — Grand 32nd milestone tournament stadium combining alternating laser gates, twin warp portals, shock bumpers, and central hyper-pylon.
   - **Custom Map Editor Brush `10` (`LASER`):** Places up to `4` phase-alternating `Plasma Laser Gates`, renders live emitters in blueprint/preview cards, supports `ERASE` hit-testing, and persists via `;G,x,y1,y2,phase100,color` in `Maps.serializeCustom` / `deserializeCustom`.

3. **50-Weapon Milestone — `Tesla Cannon` (`48`) & `Vortex Blade` (`49`):**
   - **`Tesla Cannon` (`Weapons.TESLA_COIL = 48`, `1180` coins):** Two-handed copper-coil arc rifle firing high-velocity `1280 px/s` lightning bolts (`special = 21`) that micro-stun on impact (`0.14 s`) and **chain-shock** a second nearby enemy within `165 px` for `7.5` bonus arc damage. Release skill unleashes a 3-bolt **Storm Trident** fan plus a close-range static discharge ring.
   - **`Vortex Blade` (`Weapons.VORTEX_BLADE = 49`, `1340` coins):** Double-ended 2H gyro-glaive with bullet deflection and twin plasma arcs. Release skill triggers a **360° Cyclone Vacuum** that pulls nearby foes inward while launching a returning **Gyro Vortex Disc** (`special = 3`).
   - Arsenal (`10×5` / `7×8` responsive grid) and Lobby Drawers (`rowH = 28f`, `scrollStep = 302f`) display and scroll smoothly through all `50` weapons while keeping `Energy Blade` (`1500` coins) as the ultimate capstone unlock.

4. **Per-Weapon Mastery Progression (`Bronze` / `Silver` / `Gold`) & `10` Claimable Achievements:**
   - Every hit (`+1 XP`) and K.O. (`+5 XP`) with `1P`'s equipped weapon accumulates persistent `weaponMasteryXp[0..49]` (`wm0..wm49` in `Profile.java`), unlocking **Bronze** (`15 XP`), **Silver** (`45 XP`), and **Gold ★** (`100 XP`) ranks with live rank-up callouts, Arsenal/Drawer badges, and a **Gold Mastery weapon-tip glint** rendered in combat (`Fighter.java`).
   - Trophies Modal expanded cleanly to a `2×5` grid (`Profile.ACH_COUNT = 10`), adding:
     - **Arms Champion** (`+180` coins) — *Win an Arms Race match with Golden Fists.*
     - **Weapon Master** (`+220` coins) — *Reach Gold Mastery (100 XP) on any weapon.*

## Verification Summary

- `ANDROID_API_CHECK=29 tools/headless/build.sh` — `0` errors across API 29 `android.jar`, `38` game classes, `69` probe classes, and Robolectric test sources.
- `ANDROID_API_CHECK=29 tools/headless/battery` — **`27/27` probes green**:
  - `JUnitSuite`: `139/139` checks passed (`0` failures)
  - `LayoutAudit`: `120/120` checks (`0` overlaps / `0` overflows across all `10` viewports)
  - `PickerFlow`: `88/88` checks (`50/50` weapons reachable in `5` scroll views)
  - `MenuGraph`, `InputAudit` (`20/20`), `ModeAudit` (`59/59`), `Persist` (`32/32`): `0` failures
  - `Sweep` & `Stall`: `960/960` matches across all `32` stages (`0` stalls, `0` CPU self-deaths)
  - `Balance`: `5.7s (fastest) .. 9.9s (slowest) = 1.7x` fair-TTK spread across all `50` weapons
  - `Draw`: `0.00` per-frame `Paint`/`Path`/`RectF`/`LinearGradient` allocations
