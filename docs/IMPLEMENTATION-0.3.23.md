> **Historical note (v0.3.31):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.31.md`. Do not use the numbers below as current totals.

# Implementation Notes — v0.3.23 (Phase 14: Special Skill Engine Overhaul, Skill Pylons, 48 Weapons & 28 Arenas)

## Overview
`v0.3.23` (`versionCode 27`) resolves eight gameplay-critical flaws in the release-triggered **Special Skill** pipeline — the signature one-stick control mechanic of *Supreme Duelist Stickman* — while expanding the sandbox with **Hyper-Charge Skill Pylons** (`Maps.SkillPylon` + Map Editor Brush `9`), **6 skill-showcase weapons** (`42` -> **`48` weapons**), and **4 high-verticality shrine arenas** (`24` -> **`28` stages**).

---

## 1. Comprehensive Special Skill Overhaul (8 Core Fixes & Upgrades)

1. **Guard-Release Protection + Guard-Counter Flicks (`Stick.shieldHoldT`, `Game.triggerHumanAbility`)**
   - **Previous bug:** Holding straight down to raise the Energy Shield (or downward blade-parry) and lifting your thumb spent the full Special Skill cooldown on an unwanted downward plunge.
   - **Fix:** Holding straight down (`jy > 0.50f && |jx| < 0.34f`) for `>= 0.12 s` suppresses straight-down release skills when lifting off guard (`GUARD · FLICK TO COUNTER`), while **flicking sideways or upward out of shield** immediately unleashes a **Guard-Counter Special Skill**.
2. **Capacitive Thumb Peel-Off Aim Stabilizer (`Stick.intentDx/intentDy/intentAge`)**
   - **Previous bug:** On touchscreens, lifting a thumb naturally rolls inward for `16–60 ms` before `ACTION_UP`, often dropping deflection below the `0.35f` deadzone or skewing aim.
   - **Fix:** Tracks the last confident directional vector (`mag >= 0.40f`) and preserves it across `<= 90 ms` of inward lift-off roll while still respecting deliberate `pointerUp` flick overrides.
3. **Near-Ready & Mantle Skill Input Buffer (`Fighter.queuedSkillT = 0.22f`)**
   - **Previous bug:** Releasing `1–3` frames before `abilityT` reached `0` (`95–99%` gold ring) or mid-ledge-mantle (`mantleT > 0`) silently ate the release.
   - **Fix:** Buffers human skill releases for `0.22 s` across `mantleT` pull-ups and final cooldown recharge (`abilityT <= 0.20 s`), firing automatically on the exact frame ready; `pointerCancel()` and round transitions clear `queuedSkillT` immediately.
4. **Melee Skill Contact Reliability & Cliff-Edge Safety Brake (`Fighter.skillDashT`, `Fighter.skillGroundSafe`)**
   - **Previous bug:** Fast melee dashes (`700–880 px/s`) phased through point-blank targets during normal `30%` swing wind-up, overshot past hit targets, or slid straight off outer stage cliffs into lava/water.
   - **Fix:** `meleeActive()` activates from `0.08 * attackDur..0.95 * attackDur` during `swingBoost > 0`, widens skill contact radius (`28 px`), anchors momentum (`vx *= 0.28f`) on hit confirmation, and brakes horizontal ground dashes at unguarded outer cliff lips (`hasSafeSurfaceAhead`).
5. **Startup Poise Armor & Heavy Skill Clashes (`Fighter.skillArmorT`, `Game.resolveBladeClash`)**
   - **Previous bug:** Any stray `1`-damage poke on startup cancelled a spent `3.5 s` Special Skill into full `0.22 s` flinch.
   - **Fix:** Grants `0.18 s` (`0.26 s` for heavy weapons) of startup poise resistance (`0.5x` poise break, `0.55x` knockback, `0.10 s` flinch cap), and head-on skill-dash clashes trigger heavy `320 px/s` mutual steel recoil.
6. **Active Combat Cooldown Momentum & Ranged Reload Synergy**
   - Blade clashes shave **`-0.45 s`**, melee projectile deflections shave **`-0.65 s`**, and headshots shave **`-0.35 s`** off `abilityT`.
   - Casting a ranged Special Skill cuts active `reloadT` by **`55%`** (or restores `+1` round if partially spent).
7. **Weapon Skill Distinction Fixes**
   - `Dual Sabers` now performs a true **Twin-Vortex Lunge + Shockwave**; `Wand`'s 5-bolt skill volley gains `660 px/s` speed & `1350` homing turn rate; `Chain Hook`'s harpoon skill yanks with `680 px/s` force + `0.20 s` mini-stun; `Trident`'s Tidal Lunge chills on both spearhead contact and hydro bolts.
8. **Armed Joystick Vector Telemetry & Dedicated Cast Stances (`Game.drawStick`, `Fighter.skillCastT`)**
   - Deflecting the stick while `abilityT <= 0` lights the knob gold, projects a directional aim chevron outside the ring (`RELEASE -> FIRE SKILL!`), orbits a ready spark around the fighter, bursts a weapon-tinted shock ring (`skillFlashT`), and drives a dedicated two-handed cast/recoil stance (`skillCastT`) on ranged/shockwave skills.

---

## 2. Stage Interactives: Hyper-Charge Skill Pylons, 10-Brush Editor & 4 New Arenas (`28` Total)

- **`Maps.SkillPylon` (`arena.pylons`):** Glowing energy shrines placed on contested upper/mid decks; touching a ready pylon instantly recharges `abilityT = 0`, restores `+22` shield energy, and enters a `7.0 s` recharge arc.
- **Custom Map Editor Brush `9` (`PYLON`):** Expands the editor to **10 brushes** (`1x10` wide / `5x2` compact layout) with `;K,x,y,color` custom map serialization (`< 4` cap) and nearest-element erase support.
- **4 New Curated Stages (`24..27`):** `Hyperion Spire` (`24`), `Alchemist Vault` (`25`), `Thunder Sanctum` (`26`), and `Omega Reactor` (`27`). Arena picker expands cleanly to `7x4` / `4x7`.

---

## 3. Six Skill-Showcase Weapons (`42` -> `48` Total)

| ID | Weapon | Cost | Primary Mechanic | Release Special Skill |
|---:|---|---:|---|---|
| `42` | **Cyber Tonfa** | `400` | Dual-forearm police batons (`offTipX`), fast jab-spin & bullet deflection | **Aegis Counter Blitz** — reflects nearby projectiles, shockwaves & dashes |
| `43` | **Alchemist Flask** | `640` | Ballistic glass potion alternating **Acid Burn** & **Cryo Frost** splash (`special=18`) | **Vitality Tri-Brew** — heals `+6 HP`, cleanses burn/chill & hurls 3 flasks |
| `44` | **Thunder Bell** | `800` | Golden temple bell melee strike | **Resonance Temple Gong** — `168 px` sonic shockwave + projectile reflect |
| `45` | **Rocket Launcher** | `1220` | Accelerating finned warhead with `106 px` AoE blast (`special=19`, melee bat-back) | **Rocket-Jump Barrage** — twin warhead salvo + tactical upward vault |
| `46` | **Plasma Whip** | `1380` | `90 px` segmented neon whip reach + projectile deflection | **Lasso Crack Snare** — reels rivals inward + `165 px` supersonic crack |
| `47` | **Astral Staff** | `1470` | Solar starfire orb (`special=20`) applying `2.0 s` thermal burn | **Starfall Barrage** — 3-meteor fan + `132 px` solar flare shockwave |

---

## 4. Verification Evidence (`27/27` Headless Probes Green)

- `JUnitSuite`: `134/134` checks (`0` failures)
- `LayoutAudit`: `120/120` checks (`0` overlaps/clips across all screens & viewports)
- `PickerFlow`: `88/88` checks (`0` failures across all 48 weapons & drawers)
- `InputAudit`: `20/20` checks (`0` failures)
- `ModeAudit`: `55/55` checks (`0` failures)
- `Draw`: `0.00` allocations/frame in both live duels and open-drawer lobbies
- `CpuClimb`: `113/113` platform climbs reachable across all 28 stages
- `Sweep` & `Stall`: `840` simulated matches (`0` stalls, `0` CPU self-deaths)
- `Balance`: `5.7s .. 14.5s = 2.6x` fair-TTK spread across 48 weapons
- `Fuzz`: `57,600` frames (`0` failures)
