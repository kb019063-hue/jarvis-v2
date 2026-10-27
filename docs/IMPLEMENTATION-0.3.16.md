> **Historical note (v0.3.33):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.33.md`. Do not use the numbers below as current totals.

# Implementation Note — v0.3.16 (`versionCode 20`)

## Summary

`v0.3.16` delivers three major gameplay & roster systems on top of `v0.3.15`:

1. **True 4-Tier Tactical CPU AI (`Cpu.java`, `Game.java`)**
   - Expanded `Cpu.think(...)` with projectile-aware threat prediction (`incomingProjectileEta`) while keeping the 5-argument overload for probe/test compatibility.
   - **Easy (`0`)**: `0.40 s` reaction interval, `0.46 s` base attack cadence, direct aim, no reflexive bullet shielding or parries.
   - **Normal (`1`)**: `0.26 s` reaction interval, `0.30 s` attack cadence, `0.35x` ranged target velocity lead.
   - **Hard (`2`)**: `0.16 s` reaction interval, `0.18 s` attack cadence, `0.72x` ballistic velocity & gravity-arc lead (`Bow`, `Bomb`, `Chain Hook`), bounded Energy Shield bursts (`<= 0.34 s` hold with `0.72 s` cooldown) against imminent hostile projectiles, reload spacing, and immediate reaction reset when `foe.shieldBroken || foe.down || foe.reloadT > 0.30f`.
   - **Insane (`3`)**: `0.09 s` reaction interval, `0.09 s` cadence, full `1.0x` ballistic lead, active downward-torso blade parries (`triggerDownwardSlash()`) to deflect incoming bullets/arrows with melee blades, close-range melee guard bursts, evasive ground hops, tactical release-skill selection (`wantsSkill`), and 4-tier predictive Football AI (`stepFootball`).

2. **Expanded 18-Weapon *Supreme Duelist* Arsenal (`Weapons.java`, `Fighter.java`, `Projectile.java`, `Game.java`)**
   - Added 6 signature weapons ordered strictly by ascending coin cost (`WEAPON_PRICE_ORDER` `0..1500` with `Energy Blade` preserved as the `1500`-coin flagship):
     - **`12: Katana` (`220` coins, `MELEE`)**: two-handed uchigatana pommel grip, curved hamon blade art, `15` dmg / `62` reach / `0.51 s` cd; release skill **Iai Flash** (`0.14 s` phase iframes + `960 px/s` cut).
     - **`13: Gauntlets` (`380` coins, `MELEE`)**: dual armored power-gauntlets rendered on both hands (`HAND_L` & `HAND_R`) with alternating left/right brawler combo punches, `13` dmg / `0.45 s` cd / `420` knockback; release skill **Meteor Uppercut + Seismic Shockwave**.
     - **`14: Blink Dagger` (`620` coins, `MELEE`)**: phase-crystal assassin kris, `14` dmg / `46` reach / `0.48 s` cd; release skill **Shadow Step** (hazard-safe `168 px` phase blink + empowered backstab).
     - **`15: Chain Hook` (`820` coins, `RANGED`, `4` ammo, `2.1 s` reload)**: two-handed winch launcher firing a `special = 4` grappling harpoon tethered by a live steel cable to the wielder's hand; unshielded hits **yank** the opponent toward the shooter (`560 px/s` pull impulse).
     - **`16: Ice Staff` (`1040` coins, `RANGED`, `5` ammo, `2.3 s` reload)**: two-handed glacier staff firing `special = 5` diamond frost bolts that inflict `chillT` (`0.68x` movement slow + icy tint); release skill **Glacier Nova + 3-Shard Fan**.
     - **`17: Reaper Scythe` (`1350` coins, `MELEE`)**: two-handed obsidian polearm with crescent soul-blade, `22` dmg / `76` reach / `0.78 s` cd; passive `+3.5 HP` melee lifesteal and **Reaper Harvest** release skill (`+7 HP` soul drain).
   - Updated both lobby side drawers (`scrollStep = 180f`) and `drawArsenal` (`6x3` wide / `5x4` square grid) so all 18 weapons fit cleanly with zero overlap and zero per-frame allocations.

3. **Lobby Battle Modifiers (`Game.java`, `Fighter.java`)**
   - Added `A_MODIFIER_NEXT` pill in the pre-match `S_LOADOUT` center column (`x = mapX, y = 356, w = mapW, h = 40`) cycling 6 arcade modifiers with live HUD badge:
     - `MOD · STANDARD` (default)
     - `MOD · GIANT GEAR` (`1.55x` weapon reach & rendered scale, previewed live on lobby pedestals)
     - `MOD · TURBO` (`1.38x` movement speed + `1.35x` skill recharge)
     - `MOD · SUPER JUMP` (`1.32x` jump impulse)
     - `MOD · MYSTERY SWAP` (live weapon roulette every `9.0 s` during combat)
     - `MOD · VAMPIRE` (`25%` lifesteal on unshielded combat damage)

## Verification Evidence

Ran `tools/headless/build.sh` and `tools/headless/battery` across all 27 headless probes + `JUnitSuite`:

| Probe | Result | Details |
|---|---|---|
| `Harness` | `ok` | `checks=15 failures=0` |
| `BugRegressions` | `ok` | `checks=26 failures=0` |
| `JUnitSuite` | `ok` | `checks=112 failures=0` (incl. `newSignatureWeaponsWorkEndToEnd`, `fourTierTacticalCpuShieldsAndParriesProjectiles`, `battleModifiersCycleInLobbyAndTransformCombat`) |
| `PickerFlow` | `ok` | `checks=88 failures=0` (all 18 weapons reachable in 1P/2P drawers & Arsenal shop) |
| `LayoutAudit` | `ok` | `checks=120 failures=0` (including `720x720` square layout) |
| `Draw` | `ok` | `checks=2 failures=0` (`0.00 objects/frame` allocation budget preserved) |
| `WeaponHandling` | `ok` | `checks=13 failures=0` |
| `ShieldTests` | `ok` | `checks=4 failures=0` |
| `Sweep` / `Stall` | `ok` | `matches=300 stalls=0 cpuSelfDeaths=0` / `TOTAL stalls=0/300` |
| `Balance` | `ok` | `fair-TTK spread: 5.9s .. 19.3s = 3.3x` |
| `Fuzz` / `Soak` | `ok` | `frames=57600 failures=0` / `checks=6 failures=0` |
