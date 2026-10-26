> **Historical note (v0.3.31):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.31.md`. Do not use the numbers below as current totals.

# Implementation Notes — `v0.3.28` (`versionCode 32`)

## Summary: Strict Button-Only Default (`CONFIG B`) + Persistent `SETTINGS` Switcher (`CONFIG A` vs `CONFIG B`)

`v0.3.28` separates joystick combat and button combat into two explicit, persistent Control Configurations selectable in `SETTINGS`, defaulting to **Configuration B (Buttons Only)**.

---

### 1. Strict `CONFIG B` Enforcement (Default — `Profile.CTRL_CONFIG_B = 1`)
- **Joystick Strictly Moves / Jumps / Shields / Evades Only (`Game.java`, `Fighter.java`)**:
  - Moving, holding, or rotating the joystick in `CONFIG B` **never** sets `attack = true` (`attack = atkB.active()`), **never** triggers blade stick-whip (`f.allowStickWhip = atkHeld && atkB.dragged`), and **never** triggers downward-flick torso slashes (`holdsBlade = false` on stick).
  - Releasing a held joystick in `CONFIG B` **never** triggers `useAbility` (`!atkBtnA.enabled` / `!atkBtnB.enabled` guard in `pointerUp`).
  - The joystick HUD (`drawStick`) replaces the gold skill-release ring and `"RELEASE · SKILL"` caption with a clean movement/guard ring (`"MOVE · EVADE"` / `"GUARD · SHIELD"`), keeping the `360°` golden Special Skill charge ring exclusively on the dedicated **Special Skill button**.
- **Buttons Exclusively Drive Attack & Special Skills**:
  - **Attack Button** (zero-text **Hand** icon for melee · **Circular Target Crosshair** icon for ranged/thrown): tap/hold to shoot or slash while standing completely still (`vx == 0f` for ranged), drag 360° on the button to sniper-aim, or hold while retreating on the stick to backpedal-kite.
  - **Special Skill Button** (zero-text **Weapon-Specific Skill Emblem** + 360° gold charge ring): tap, stationary-hold, or drag 360° to unleash your equipped weapon's Special Move.

### 2. Persistent `SETTINGS` Selector (`CONFIG A` vs `CONFIG B`, `Profile.java`, `Game.java`)
- **`CONFIG A · JOYSTICK` (`A_CTRL_CFG_A = 270`, `Profile.CTRL_CONFIG_A = 0`)**:
  - Hides the separate Attack & Special Skill buttons and restores 100% classic one-stick gameplay (hold stick to move, aim, stick-whip, and basic-attack; release golden stick to fire Special Skill).
- **`CONFIG B · BUTTONS` (`A_CTRL_CFG_B = 271`, `Profile.CTRL_CONFIG_B = 1`, Default)**:
  - Enables the dedicated Hand/Target Attack + Weapon Skill buttons across 1P & 2P Local combat and disables all joystick-triggered attacks and joystick-release skills.
- Stored in `SharedPreferences` under `"ctrl_cfg"` and verified across all `LayoutAudit` viewports (`720x720` square split-screen through `3840x2160` 4K) with zero button overlaps.

### 3. Verification Evidence (`27/27` Headless Battery Green)
- `JUnitSuite`: `checks=144 failures=0` (added `controlConfigurationsAAndBSeparateStickVsButtonCombatAndPersist`)
- `InputAudit`: `checks=26 failures=0` (verified `CONFIG B` stick move & stick release never attack or fire skills)
- `Persist`: `checks=34 failures=0` (verified default `CTRL_CONFIG_B` and `ctrl_cfg` persistence)
- `LayoutAudit`: `checks=120 failures=0`
- `Draw`: `0.00` objects/frame
