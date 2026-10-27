> **Historical note (v0.3.33):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.33.md`. Do not use the numbers below as current totals.

# Implementation Report — Stick Duelist `v0.3.22` (`versionCode 26`)

## Summary of Phase 13 Additions

1. **`Bomb Tag` (`M_BOMBTAG = 9`, `A_BOMBTAG`, `A_BOMBTAG_HUMANS`) Hot-Potato Minigame**
   - Best-of-3 arcade mode accessible directly from the Title Screen **`TAG`** chip, supporting both **`TAG · 1P VS CPU`** and **`TAG · 2P LOCAL`** in the Supreme Duelist pre-match lobby (defaulting to showcase stage `20` `Gravity Core`).
   - Alternating round bomb starter (`(roundNumber - 1) & 1`) with a `10.0s` sizzling overhead Bomb + live countdown HUD (`BOMB · X.Xs FUSE!` vs `SAFE · EVADE BOMB`), `+18%` carrier sprint haste (`bombTagHaste`), and pass-on-contact via unshielded melee/projectile hit or close-body tag (`0.55s` pass immunity and `>= 2.2s` survival fuse floor on late passes).
   - Dedicated `Cpu.java` Bomb Tag tactics: aggressive chase when holding the live bomb, safe platform kiting and corner vaults when evading the bomb carrier.

2. **Arsenal Expanded from `36` to `42` Signature *Supreme Duelist* Weapons (`Weapons.COUNT = 42`)**
   - **`36` `Engi Wrench` (`480c`, `MELEE`)**: Heavy pipe wrench; release skill deploys a hovering **Auto-Turret Drone** (`special = 13`) that fires auto-aimed plasma bolts at rivals.
   - **`37` `Pyro Torch` (`720c`, `RANGED`, `6` ammo)**: Launches buoyant blaze fireballs (`special = 14`) that ignite foes with thermal burn (`burnT`); release skill unleashes a 4-fireball **Dragon Breath** cone with propulsion recoil.
   - **`38` `Chakram Rings` (`920c`, `THROW`, `3` ammo)**: High-spin energy discs (`special = 15`) that ricochet off up to `3` arena platform/wall surfaces; release skill throws a 3-disc **Prism Volley**.
   - **`39` `Ninja Scroll` (`1060c`, `RANGED`, `3` ammo)**: Fires exploding talisman seals (`special = 16`); release skill performs **Substitution Jutsu** (smoke-puff safe forward blink + 3-seal burst).
   - **`40` `Spell Grimoire` (`1320c`, `RANGED`, `4` ammo)**: Levitating tome (`special = 17`) cycling **Fire** (`burnT`), **Frost** (`chillT`), and **Volt** (`stun`) on each cast; release skill casts **Tri-Cast** (all 3 elements simultaneously).
   - **`41` `Plasma Glaive` (`1490c`, `MELEE`)**: Double-ended twin-emitter plasma staff (`hasRearBlade()`) that strikes and deflects bullets on both front and rear emitters; release skill triggers **Vortex Helicopter Dash**.
   - `WEAPON_PRICE_ORDER` preserves strict ascending coin order (`0` to `1500` with `Energy Blade` last), `drawWeaponPicker` scales cleanly to `7x6 = 42`, and `drawWeaponDrawer` scrolls all `43` rows (`Random` + `42` weapons) within `0..4` taps.

3. **Radial Shock-Ring Bumpers (`Maps.Bumper`), `20 -> 24` Curated Arenas, & 9-Brush Map Editor**
   - Added `Maps.Bumper` radial shock-ring nodes that bounce fighters, projectiles, and loose Crowns with zero per-frame heap allocations.
   - Added 4 new curated stages (`6x4` / `4x6` Arena Picker grid): `20` **Gravity Core**, `21` **Bumper Dome**, `22` **Solar Forge**, and `23` **Astral Nexus**.
   - Upgraded the Custom Map Editor with **`BUMPER`** (`brush 7`) and **`PORTAL`** (`brush 8`, mirrored warp pair) while keeping existing brushes `0..6` (`LEDGE..ERASE`) at identical action indices, plus `;M,...` and `;W,...` persistence in `Maps.serializeCustom` / `deserializeCustom`.

4. **Elemental Thermal Burn (`Fighter.burnT`)**
   - Non-lethal `3.5 HP/s` fire DoT (`health >= 1.0f`) with zero-allocation rising ember sparks, automatically extinguished by `HAZ_WATER` or `chillT` frost effects.

## Verification Evidence (`27/27` Headless Probes Green)

- `tools/headless/build.sh && ANDROID_API_CHECK=29 tools/headless/battery`:
  - `JUnitSuite`: `131/131` (`failures=0`)
  - `PickerFlow`: `88/88` (`failures=0`)
  - `LayoutAudit`: `120/120` (`failures=0`)
  - `ModeAudit`: `55/55` (`failures=0`)
  - `Draw`: `0.00` allocs/frame (`failures=0`)
  - `CpuClimb`: `97/97` (`failures=0`)
  - `Sweep`: `720` matches, `stalls=0`, `cpuSelfDeaths=0`
  - `Stall`: `TOTAL stalls=0/720`
  - `Balance`: `5.9s .. 15.8s = 2.7x`
  - `Fuzz`: `57,600` frames (`failures=0`)
