> **Historical note (v0.3.31):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.31.md`. Do not use the numbers below as current totals.

# Implementation Notes — `v0.3.29` (`versionCode 33`)

## Summary: In-Game Developer Short Code (`7777`) to Unlock All 50 Weapons

`v0.3.29` adds a self-contained in-game numeric keypad modal in `SETTINGS` (`DEV ACCESS` → `ENTER CODE`) allowing the developer to enter the 4-digit short code **`7777`** to unlock all `50/50` weapons permanently for playtesting without spending coins.

---

### 1. Developer Unlock Code Flow (`Profile.java`, `Game.java`)
- **Location**: **`SETTINGS` → `DEV ACCESS` → `ENTER CODE`** (`A_DEV_CODE_TOGGLE = 900`).
- **Short Code**: **`7777`** (`Profile.DEV_UNLOCK_CODE`).
- **In-Canvas Keypad Modal (`drawDevCodeModal`)**:
  - Uses zero per-frame allocations (`char[4]` buffer + preallocated digit labels) and works identically on all Android devices in landscape immersive `SurfaceView` without soft-keyboard layout glitches.
  - Auto-validates as soon as the 4th digit is entered:
    - **`7777`**: Calls `profile.unlockAllWeapons()`, marking all `50/50` weapons unlocked, saving to `SharedPreferences`, playing a celebratory chime + haptic pulse, and displaying **`ALL 50 WEAPONS UNLOCKED!`** across `ARSENAL` and `1P`/`2P` Loadout drawers.
    - **Any other 4 digits**: Displays **`INVALID CODE · TRY AGAIN`** and resets the 4-slot entry buffer.

### 2. Verification Evidence (`27/27` Headless Battery Green)
- `JUnitSuite`: `checks=145 failures=0` (added `developerUnlockShortCodeUnlocksAll50WeaponsWithoutSpendingCoins`)
- `MenuGraph`: `failures=0` · `LayoutAudit`: `checks=120 failures=0` · `Draw`: `0.00` objects/frame
