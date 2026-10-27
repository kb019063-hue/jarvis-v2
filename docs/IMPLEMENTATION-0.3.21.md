> **Historical note (v0.3.33):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.33.md`. Do not use the numbers below as current totals.

# Stick Duelist `v0.3.21` (`versionCode 25`) — Phase 12 Implementation Notes

## Summary

Phase 12 delivers four major *Supreme Duelist Stickman* expansions while preserving `0.00 objects/frame` draw allocation, `0/600` match-sweep stalls, and `27/27` green headless verification probes:

1. **`Crown Rush` (`M_CROWN = 8`, `A_CROWN = 645`) Objective Minigame Mode**
   - **Physical Golden Crown + `12.0s` Hold Objective (Best-of-3 Rounds)**: A gleaming jeweled Golden Crown spawns at center stage. Claiming it mounts the Crown atop the carrier's head and fills their `CROWN 0.0s / 12s` HUD gauge; first fighter to reach `12.0s` (or lead when the round clock expires) wins the round.
   - **Knock-Off Steals & Continuous Mid-Round Respawns**: Any unshielded heavy strike (`>= 9` damage), knockdown, or K.O. launches the Crown loose across the arena (`0.42s` steal cooldown) with platform bounce and automatic hazard rescue. Scoring a K.O. awards `+2.5s` bonus Crown Time to the survivor while respawning the rival in `1.35s`.
   - **1P vs CPU & 2P Local Support**: Exposed in the Title Screen's `3x2` mode chip grid (`CROWN | KOOUT | PARTY` / `BOSS | FOOTBALL | 2P BALL`), defaulting to **Warp Citadel** (`16`) with an in-lobby `CROWN · 1P VS CPU` / `CROWN · 2P LOCAL` toggle (`A_CROWN_HUMANS = 646`) and CPU loose-Crown pursuit AI.

2. **Warp Portals & Aerodynamic Wind-Tunnel Arenas (`16 -> 20` Curated Stages)**
   - **Bidirectional Warp Portals (`Maps.PortalPair`)**: Color-coded twin energy vortices teleport fighters, projectiles, and volatile fusion barrels across the stage with per-entity warp cooldowns (`portalCd`) and spark/ring FX.
   - **Aerodynamic Wind Tunnels (`Maps.WindZone`)**: Two-stage updraft/gale volumes boost rising jumps against gravity (`vy < -40 px/s`) and transition into smooth hang-glider descent (`0.52x` lift) after apex so fighters never hover-stall in mid-air.
   - **4 New Stages (`5x4` Wide / `4x5` Compact Arena Grid)**:
     - `16` **Warp Citadel** — twin outer & inner aerial portal pairs + flanking jump pads over water moats.
     - `17` **Cyclone Spire** — dual vertical updraft columns lifting combatants onto tiered mountain spires.
     - `18` **Quantum Lab** — linked floor-to-top-altar portals + opposing floor conveyors + oscillating reactor bridge over lava.
     - `19` **Sky Gale** — central updraft + edge recovery gales + dual oscillating cloud decks + jump pads.

3. **Arsenal Expanded `30 -> 36` Iconic *Supreme Duelist* Weapons (`9x4` Wide / `6x6` Compact Arsenal Grid)**
   - `30` **Nunchucks** (`440c`, `MELEE`) — ultra-fast twin hardwood batons with live chain whip & projectile parry; release triggers a **Dragon Flurry** dash-shockwave combo.
   - `31` **Yo-Yo** (`540c`, `THROW`, `special = 10`, `3` ammo) — taut white-string trick disc that reverses at `0.42s`, yanks foes inward on return, and charges your weapon skill (`-0.85s` `abilityT`) when caught; release throws a twin **Around-the-World** orbit with agile hop.
   - `32` **Paint Brush** (`680c`, `MELEE`, `special = 11`) — oversized artist brush applying chromatic ink slow (`chillT`) on melee sweeps; release slashes + launches a rainbow **Chromatic Wave** splatter.
   - `33` **Chainsaw** (`840c`, `MELEE`) — two-handed motorized saw with animated teeth that shreds `+14` bonus Energy Shield on guarded foes; release triggers a **Rev-Dash** shockwave.
   - `34` **Sniper Rifle** (`1160c`, `RANGED`, `special = 12`, `3` ammo) — two-handed scoped rail rifle with live red laser sight and high-velocity `78px`-tracer rounds; release fires an overcharged **Deadeye** round while recoil-vaulting backward (`-350 vx, -330 vy`).
   - `35` **Titan Gauntlet** (`1480c`, `MELEE`) — golden 6-gem cosmic gauntlet (`isFistStyle()`); release unleashes a `156px` **Cosmic Snap** nova that damages, chills, and reflects nearby enemy projectiles (`deflected = true`).
   - `WEAPON_PRICE_ORDER` strictly ascends `0 -> 1500` (`36` entries) with `Energy Blade` (`1500c`) anchored last; side weapon drawers use `rowH = 36f, rowGap = 2f` and `274f` scroll step for zero-seam 4-tap traversal.

4. **8 Animated Wings & Back Gear Styles (`Profile.backGear` / `p2BackGear` `0..7`)**
   - Zero-allocation procedural back cosmetics rendered behind fighter torsos in `Fighter.drawBackGear`: `0` **Verlet Scarf**, `1` **Royal Cape**, `2` **Angel Wings** (flapping white feathers), `3` **Demon Wings** (crimson/obsidian bat wings), `4` **Cyber Jetpack** (animated thruster flames on jump), `5` **Crossed Katana Scabbards**, `6` **Raijin Thunder Ring** (halo + 4 drums), `7` **Minimalist / None**.
   - Selectable per player (`1P` / `2P`) in the expanded 3-tier **Customize** wardrobe (`A_BACK_GEAR_BASE = 420..427`), persisted in `Profile`, and automatically paired with Bosses (`BOSS_BACK_GEAR`) and CPU weapon archetypes.

## Verification Evidence

- `tools/headless/build.sh && ANDROID_API_CHECK=29 tools/headless/battery`: **27/27 probes green** (`JUnitSuite` `128/128`, `PickerFlow` `88/88`, `LayoutAudit` `120/120`, `ModeAudit` `51/51`, `Draw` `0.00 objects/frame`, `MapAudit` `0` framing failures, `CpuClimb` `81/81`, `Sweep` `600` matches `0` stalls, `Balance` `5.9s..15.8s = 2.7x`, `Fuzz` `57,600` frames `0` failures).
