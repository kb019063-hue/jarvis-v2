> **Historical note (v0.3.31):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.31.md`. Do not use the numbers below as current totals.

# Stick Duelist v0.3.19 (`versionCode 23`) — Phase 10 Implementation Notes

## Summary

Phase 10 delivers the next major *Supreme Duelist Stickman* fidelity milestone:
1. **1–4 Fighter Party Arena (`M_PARTY`)** — supporting **4-Player Free-For-All (`4P FFA`)**, **2v2 Team Battles (`2V2 TEAM`)**, and **3-Player Free-For-All (`3P FFA`)** with **1 to 4 simultaneous local corner touch joysticks** (`stickA` bottom-left, `stickB` bottom-right, `stickC` top-left, `stickD` top-right) plus independent multi-fighter `Cpu` brains filling any non-human slots.
2. **24-Weapon Arsenal Expansion (+6 Signature Weapons)** — adding `Hover Boots`, `Giant Shuriken`, `Crossbow`, `Battle Guitar`, `Trident`, and `Portal Gun`, each with custom menu/drawer icon art, held stickman weapon silhouette & 2H/thruster IK rigging, projectile physics, and release-triggered special skill.
3. **8 Battle Modifiers (+2 Classic *Supreme Duelist* Rules)** — adding `Radioactive` (`2.5 HP/s` fallout down to a `1 HP` sudden-death floor, `+20%` damage intake, toxic spark particles) and `Random Gravity` (cycling arena gravity across `0.42x` Moon, `1.0x` Normal, and `1.52x` Heavy every `4.5s`).

---

## Key Changes

### 1. Multi-Fighter Engine & 4-Corner Joystick Controls (`Game.java`, `Fighter.java`, `Football.java`)
- Expanded `fighters` pool to `Fighter[4]` (`activeFighterCount = 2` for classic 1v1/Survival/Boss/Football modes, `3` for `3P FFA`, and `4` for `4P FFA` & `2V2 TEAM`), preserving 100% reflection compatibility with existing 2-fighter probes and `Football.update`.
- Added `Fighter.team` (`0, 1, 2, 3` in FFA; `0, 1, 0, 1` in `2V2 TEAM`) and generalized melee sweeps, steel-on-steel blade clashes, projectile hits, sword deflections, shockwaves, explosions, and volatile barrel detonations across all active enemy teams (`foe.team != self.team`) with zero friendly fire in `2V2 TEAM`.
- Added `nearestEnemy(Fighter)` target acquisition and dedicated `cpu`, `cpu2`, and `cpu3` tactical AI instances so multi-bot FFA and 2v2 allies/opponents fight, climb, parry, and cast release skills independently.
- Added 4-corner multi-touch joystick layout (`r = 58f`) when `partyHumans >= 3`, relocating the pause button cleanly beside the top-center modifier badge so all 4 thumbs have unobstructed corner zones.
- Updated dynamic combat camera (`updateCamera`) to frame the live bounding box of all surviving fighters in 3P/4P battles, and added a 4-fighter HUD health/crown strip plus 4-pedestal Party Lobby preview.

### 2. Six New Signature Weapons (`Weapons.java`, `Projectile.java`, `Fighter.java`, `Cpu.java`, `Game.java`)
- **Hover Boots (`18`, `420c`)**: Armored foot thrusters drawn on `FOOT_L` & `FOOT_R` with live plasma exhaust; martial kicks + jet uppercut boost & thruster shockwave release skill.
- **Giant Shuriken (`19`, `580c`)**: Spinning 4-blade steel star (`special = 7`) + twin cyclone star fan release skill.
- **Crossbow (`20`, `740c`)**: Two-handed sniper frame firing high-velocity crimson bolts + backward-recoil twin-piercer release skill.
- **Battle Guitar (`21`, `860c`)**: Two-handed electric V-guitar melee axe + amplified golden power-chord radial shockwave skill.
- **Trident (`22`, `1080c`)**: Two-handed royal 3-prong polearm + tidal lunge & triple frost-wave chill release skill.
- **Portal Gun (`23`, `1420c`)**: Two-handed sci-fi rift projector firing cyan/amber warp orbs (`special = 6`) that displace hit enemies upward into the air + instant hazard-checked dimensional blink release skill.

### 3. New Battle Modifiers (`Game.java`, `Fighter.java`)
- **`MOD_RADIOACTIVE` (`6`)**: Drains all fighters by `2.5 HP/s` down to `1.0 HP` (never self-KOing at `1 HP`), amplifies all hit damage by `+20%`, and emits green fallout sparks.
- **`MOD_RANDOM_GRAV` (`7`)**: Cycles `Fighter.gravityScale` across `0.42f` (`MOON GRAVITY!`), `1.0f` (`NORMAL GRAVITY`), and `1.52f` (`HEAVY GRAVITY!`) every `4.5s`.

---

## Verification

- `tools/headless/build.sh`: `ANDROID_API_CHECK=29`, `STUBS=32`, `GAME=32`, `HARNESS=69`, `TESTCHECK=7` (`0` warnings/errors).
- `tools/headless/battery`: **27/27 probes green (`0` failures)**:
  - `JUnitSuite`: `checks=121 failures=0` (including new `SmokeTest` coverage for 4-corner multi-touch Party FFA, 2v2 Team friendly-fire immunity & team elimination, all 6 new weapons & skills, and Radioactive / Random Gravity modifiers).
  - `PickerFlow`: `checks=88 failures=0` (all `24/24` weapons exposed in scrollable side drawers with `Energy Blade` last at `1500c`).
  - `LayoutAudit`: `checks=120 failures=0` across all aspect ratios (`540x540` .. `2160x540`).
  - `Draw`: `0.00 objects/frame` across title, duel, and lobby draw paths.
  - `Balance`: `fair-TTK spread: 5.9s .. 15.8s = 2.7x`.
  - `Fuzz`: `57,600 frames, 0 failures`; `Sweep`: `360 matches, 0 stalls`.
