> **Historical note (v0.3.33):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.33.md`. Do not use the numbers below as current totals.

# Implementation Notes — `v0.3.27` (`versionCode 31`)

## Summary: Dedicated Attack & Special Skill Buttons with Bespoke Zero-Text Vector Iconography

`v0.3.27` adds dedicated **Attack** and **Special Skill** touch buttons that work seamlessly alongside the movement/evasion joystick across 1P and 2P Local combat modes while preserving `0.00` per-frame heap allocations and 100% compatibility with classic one-stick play.

---

### 1. Stationary Sniper Fire, 360° Drag-Aim, & Backpedal Kiting (`Game.java`, `Fighter.java`)
- **Stationary Ranged & Melee Attacks (`mx = 0f`)**: Pressing or holding the dedicated **Attack** button (`atkBtnA` / `atkBtnB`) fires ranged/thrown weapons with **zero horizontal foot drift** (`vx == 0f`) while smart-locking sightlines onto the nearest living enemy (turning `facing` toward `aimX` automatically). Stationary melee jabs dampen forward step lunge by `65%` so players stay anchored on narrow ledges.
- **360° Precision Drag-Aim**: Dragging a thumb in any direction directly on the Attack button extends a live sightline vector from the button rim and aims shots/slashes at any arbitrary 360° angle without moving the fighter's feet.
- **Backpedal Kiting**: Pulling the left joystick *away* from a chasing opponent while holding the Attack button with a gun or thrown weapon walks the fighter backward while keeping shots trained forward on the pursuer.
- **Seamless Two-Thumb / One-Thumb Coordination**: Touching either the Attack or Special Skill button flags `stick.actionBtnUsedThisHold = true`, preventing lifting the left movement thumb from accidentally dumping the weapon's Special Skill, while pure one-thumb play (`!actionBtnUsedThisHold`) preserves classic gold-ring stick-release skills intact.
- **Triple-Gesture Special Skill Button (`skillBtnA` / `skillBtnB`)**:
  1. **Quick Tap**: Fires immediately on release along smart target-lock or active stick aim.
  2. **Stationary Hold (`>= 0.14s`)**: Fires in place without lifting, and auto-fires on the exact frame cooldown completes if held while recharging.
  3. **360° Drag-to-Aim**: Displays a live golden directional chevron from the button rim and unleashes the Special Move along that exact vector on release.

### 2. Custom Zero-Text Vector Button Iconography (`Weapons.java`, `Game.java`)
- **Zero Text Labels**: Neither button renders `"Attack"`, `"Skill"`, or any text string (`0` `Canvas.drawText` calls verified across all `50` weapons).
- **Attack Button (`Weapons.drawAttackGlyph`)**:
  - **Melee Weapons (`type == MELEE`)**: Renders a bold **4-knuckle clenched striking hand/fist** vector icon, paired with a swing-cadence readiness rim arc.
  - **Gun / Ranged & Thrown Weapons (`type != MELEE`)**: Renders a crisp **circular target reticle** (outer circle + inner ring + crossed horizontal and vertical sightlines + center bullseye), paired with a live magazine-ammo / cyan reload-progress rim ring.
- **Special Skill Button (`Weapons.drawSkillGlyph`)**:
  - Surrounded by a `360°` golden charge ring + pulsing ready aura, rendering **16 bespoke weapon-skill vector emblem families** across all `50` weapons (including Plasma Core + Tri-Beam for `Laser Gun` / `Energy Blade` / `Plasma Glaive`, Storm Lightning Bolt for `Tesla Cannon` / `Katana`, Scoped Rail Streak + Chevrons for `Sniper Rifle`, Starburst Blast for `Bomb` / `Rocket Launcher`, Dragon Flame Crest for `Pyro Torch`, 6-Axis Frost Nova for `Ice Staff`, Dimensional Vortex for `Portal Gun` / `Void Scepter` / `Blink Dagger` / `Ninja Scroll`, 4-Blade Cyclone for `Vortex Blade` / `Dual Sabers` / `Boomerang` / `Shuriken` / `Flail` / `Chakram Rings` / `Yo-Yo` / `Parasol`, Quake Shockwave for `Hammer` / `Gauntlets` / `Pickaxe` / `Battle Guitar` / `Thunder Bell`, Spread Volley for `Bow` / `Crossbow` / `Pistol` / `Kunai` / `Razor Cards`, Astral Star for `Wand` / `Spell Grimoire` / `Astral Staff` / `Titan Gauntlet`, Elixir Flask for `Alchemist Flask`, Auto-Turret for `Engi Wrench`, Harpoon/Lash for `Chain Hook` / `Plasma Whip`, Crescent Soul-Reap for `Reaper Scythe`, and Kinetic Dash Chevrons for melee lunges).

### 3. Verification Evidence (`27/27` Headless Battery Green)
- `JUnitSuite`: `checks=143 failures=0` (added `dedicatedAttackAndSpecialSkillButtonsSeamlessCombatAndCustomIcons`)
- `InputAudit`: `checks=24 failures=0` (added stationary sniper zero-drift, 3-pointer simultaneous stick+attack+skill, & `pointerCancel` cleanup checks)
- `Draw`: `duel=0.00 lobby=0.00 objects/frame`
- `LayoutAudit`: `checks=120 failures=0`
- `Balance`: `5.7s .. 9.9s = 1.7x` across all `50` weapons
- `Sweep` / `Stall`: `1080` matches, `0` stalls, `0` CPU self-deaths
