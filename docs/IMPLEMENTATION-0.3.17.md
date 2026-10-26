> **Historical note (v0.3.31):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.31.md`. Do not use the numbers below as current totals.

# Implementation Notes — `v0.3.17` (`versionCode 21`)

## 1. Platform Jump Speed & Overhead-Ledge Teleport Fix

### Root Causes Identified
1. **Excessive launch impulse & gravity (`Fighter.java`)**: `jump()` launched at `-850 px/s` against `1900 px/s²` gravity (`~190 px` apex for `<= 140 px` arena steps), launching fighters upward too violently.
2. **Premature & mid-platform mantle hijacking (`Fighter.tryGrabLedge`)**:
   - The `overlapX` mid-platform "shin step-up" hijacked ordinary upward jumps through thin one-way ledges and snapped both hands to `r.top`.
   - Side-lip `tryGrabLedge` allowed `vy > -260f` (still rising!) and `r.top >= y - HEAD - 12f` (`46 px` above body center = **`76 px` upward warp** in `0.16s` with `2x` initial quadratic velocity spike!).
3. **Verlet one-way platform joint snapping (`Ragdoll.java`)**: When `m > 0.85f` (composed fighter), `Ragdoll.update` copied `py[i] = ty[i]` before calling `collide(arena)`. Inside `collide(arena)`, `py[i] == y[i]` satisfied `y[i] >= py[i] - 0.5f` and `nearTop` (`y[i] <= q.top + 3f`), snapping each joint (`HEAD`, `CHEST`, `HIPS`, `KNEE`, `FOOT`) upward onto overhead one-way ledges one by one while jumping up through them.
4. **Discontinuous 1-frame camera zoom step (`Game.updateCamera`)**: `if (targetZoom < zoom - 0.07f) zoom = targetZoom;` snapped camera zoom in 1 frame mid-jump.

### Fixes Shipped
- Tuned `Fighter.jump()` to `-685f * jumpScale` and gravity to `1400f` (`~168 px` smooth apex — clears every `120–140 px` tier cleanly at `-19.4%` calmer upward velocity).
- Removed mid-platform `overlapX` mantle; restricted outer-lip `tryGrabLedge` strictly to descent (`vy >= 0f`) with lip height at chest-to-shin (`y - 10f .. y + FEET - 4f`) and smooth C1 Hermite easing (`MANTLE_DUR = 0.24f`).
- Skipped `oneWay` top-snapping in `Ragdoll.collide(arena, skipOneWay)` for composed fighters (`m > 0.85f`) and required genuine downward travel for limp ragdolls.
- Replaced the 1-frame zoom-out snap in `Game.updateCamera` with fast continuous exponential smoothing (`1 - exp(-14 * dt)`).

## 2. 5th CPU Difficulty Tier: `IMPOSSIBLE` (`difficulty == 4`)
- Added `IMPOSSIBLE` (`0xFFFF2E63` crimson badge in pre-match lobby & Settings) above `INSANE`:
  - `0.0s` reaction latency and `0.0s` attack hesitation (frame-1 swings/shots on cooldown clear).
  - Near-zero blade projectile-parry cooldown (`0.04s`, `0.28s` threat horizon) reflecting bullets, arrows, kunai, and bolts back at the player.
  - `0.15s` frame-tight micro-just-guard against melee swings & bombs, micro-shimmy spacing during recovery, and immediate `wantsSkill` release finishers.
  - Overlord combat overdrive in `1P` / `Football CPU`: `+24%` footwork speed, `0.36x` apex damage/poise armor, `2.25x` faster release-skill recharge, rapid shield recovery, and subtle crimson aura sparks.

## 3. Interactive Arena Mechanics & 12-Stage Roster (`4 × 3` Grid)
- Added 2 new multi-tier hazard arenas: **Sky Citadel** (crystal tiers + flanking water moats + jump pads + volatile barrel) and **Cyber Foundry** (industrial catwalks + molten smelter & spike press + jump pads + volatile barrels), bringing `Maps.ALL` to **12 arenas**.
- **Kinetic Jump Pads (`Maps.JumpPad`)**: Recessed energy launch pads with animated double chevrons that boost deliberate jumps (`vy = -890f * jumpScale`) smoothly to upper tiers (`abilityDash` preserves faster upward pad momentum).
- **Destructible Physics Fusion Barrels (`Game.Barrel`, zero-allocation pooled)**: Respond to melee & projectile hits, slide with platform physics, chain-detonate sympathetically (`140 px` blast radius), and detonate on hazard contact.
- **Aerial Power Orbs (`Game.PowerOrb`, zero-allocation pooled)**: Periodic **Vitality (`+26 HP`)** and **Overcharge (instant skill reset + full shield restore)** orbs descending onto upper ledges.
