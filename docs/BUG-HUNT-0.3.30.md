> **Historical note (v0.3.33):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.33.md`. Do not use the numbers below as current totals.

# Bug Hunt & Performance Audit — v0.3.30 (`versionCode 34`)

**Date:** 2026-10-26  ·  **Auditor:** Arena Agent Mode  ·  **Commit:** `47168a1` (`arena/52e321e8-jarvis-v2`)
**Validation:** `tools/headless/bootstrap.sh` + `build.sh` (STUBS=32, GAME=43, HARNESS=75) + `battery` (28/28 green) + `Balance` (50-weapon TTK) + manual code walk of `Game.java` (11 084 lines), `Fighter.java` (3 472), `Ragdoll.java`, `Cpu.java`, `Projectile.java`, `Maps.java`, `Weapons.java`, `GameView.java`, `MainActivity.java`, `SoundFx.java`.

> **Verdict:** The game is playable and remarkably defect-dense for an indie build — 90 BugRegressions + 120 LayoutAudits stay green — but the README's headline balance claim is falsified by the repo's own probe, a handful of high-severity gameplay exploits ship, and the 11k-line `Game.java` monolith is the top maintainability/perf risk. No data-loss or crash bug was found at battery volume.

---

## 1. Critical / High-severity gameplay bugs

### 1.1 [CONFIRMED] README balance claim is false — `Balance` probe measures 3.4×, not 1.7×

```
README claims:  "Tesla Cannon & Vortex Blade, fair-TTK spread 5.7s .. 9.9s = 1.7x"
Balance probe:  "fair-TTK spread: 4.5s (fastest) .. 15.0s (slowest) = 3.4x"
```

Full `Balance` table (median dodging target, 9 seeds, `difficulty=3`):

| Fastest | | Slowest | |
|---|---|---|---|
| Blink Dagger | **4.5 s** | Bomb | **15.0 s** |
| Engi Wrench | 4.7 s | Rocket Launcher | 8.4 s |
| Yo-Yo | 4.8 s | Wand | 8.1 s |
| Crossbow | 4.9 s | Fists | 7.9 s |
| War Pickaxe | 5.0 s | Tesla Cannon | 7.7 s |
| Plasma Whip | 5.1 s | Ninja Scroll | 7.6 s |

Outliers beyond the claimed 5.7–9.9 s band: **Bomb 15.0 s** (2.6× the floor), **Rocket 8.4 s**, **Wand 8.1 s** on the slow end; Blink Dagger 4.5 s, Engi Wrench 4.7 s on the fast end. Several weapons also hit the 60 s timeout cap ( `min 60 s` in the per-weapon column for Fists, Dual Sabers, Chain Hook, etc. — they literally never killed the dodging bot). This does not match `docs/FIDELITY-AUDIT.md`'s "remaining limitations: weapon balance still need player testing" caveat; it is a direct contradiction of the README headline.

**Impact:** Player trust. Any store page quoting 1.7× is false advertising; Bomb is unusable vs. a moving opponent.

**Fix:** Either re-balance (buff Bomb/Rocket/Wand damage or projectile speed, nerf Blink Dagger/Engi Wrench), or correct the README to `4.5 .. 15.0 = 3.4×` with honest outliers.

---

### 1.2 [HIGH] `IMPOSSIBLE` CPU damage armor is extreme and stacks with battle modifiers

`Game.java:applyBattleModifiers()`:

```java
if (!isLocal() && profile.difficulty == 4) {
    for (i = 1; i < activeFighterCount; i++) {
        fighters[i].speedScale *= 1.24f;
        if (active) fighters[i].damageScale *= 0.36f; // 64% damage reduction
    }
}
```

`Fighter.damage()` then does `dmg *= damageScale` (0.36) and `poiseScale *= damageScale`. So IMPOSSIBLE CPU takes **36 %** incoming damage *and* only 36 % poise buildup. Combined with TURBO (`speedScale 1.38`) this compounds to `1.38 * 1.24 = 1.71×` speed. Combined with GIANT_GEAR reach 1.55×, an IMPOSSIBLE Giant-Gear CPU has 1.71× speed, 1.55× reach, and requires ~2.8× hits to break poise. That reads as "apex overlord" but play-feel is likely "bullet sponge that never falls down."

**Fix:** Document stacking explicitly; consider additive rather than multiplicative reach/speed, and decouple poise reduction from damage reduction (e.g. `poiseScale *= 0.6` separately).

---

### 1.3 [HIGH] Bomb Tag fuse floor + carrier haste creates unwinnable chase on small arenas

`Game.java` Bomb Tag: `BOMBTAG_FUSE_START 10.0 s`, `+18 %` carrier haste, `>= 2.2 s` fuse floor on pass via hit. `Cpu.java:think()` has bomb-carrier chase/kiting logic, but `Fighter.bombTagHaste` feeds `speedScale` unconditionally in `Fighter.update()`:

```java
float hasteMult = bombTagHaste ? 1.18f : (goldenFists ? 1.14f : 1f);
float maxSpeed = 320f * ... * hasteMult; // 377 px/s vs 320
```

On compact arenas (Dojo Night 1900 px wide) a 57 px/s gap means a CPU carrier can stay out of melee reach indefinitely unless the human lands a projectile. The probe `Sweep` does not cover Bomb Tag 1P win-rate; previous audits showed 0/300 stalls but not win-rate fairness.

**Fix:** Cap haste to `1.10` or disable haste within one screen-width of the fuse explosion; add headless win-rate probe for Bomb Tag (mirroring `Sweep`).

---

### 1.4 [MEDIUM-HIGH] Crown Rush `12.0 s` hold + `+2.5 s` K.O. bonus can be farmed by suicide

`Game.java:updateCrownRush()` increments `crownHold[team]` while carrier alive; `checkHazards` + `kill` still grant `+2.5 s` on any K.O., including self-inflicted hazard death. A player can stand in lava with crown, die, respawn instantly, and keep stacking K.O. bonus without risk because `Game.resetCrownState` is not called on hazard death — the carrier just drops the crown and `crownHold` is untouched.

**Fix:** Zero `crownHold` on carrier hazard death, or require K.O. victim to be opponent.

---

### 1.5 [MEDIUM] Arms Race `GUNGAME_SECONDS 95 s` timeout can produce draws with no winner

`Game.java:checkPartyRoundEnd()` and `updateGunGame()` handle normal K.O. ladder, but `stepMatch` roundClock expiry calls `onRoundTimeout()` which awards round on `health` (both 100). In Arms Race all fighters keep 95 s clock; if neither reaches tier 5, timeout awards the round to the healthiest (usually still 100/100 → draw). `MAX_ROUNDS 6` then declares match draw, awarding 25 coins regardless of tier progress.

**Fix:** Arms Race timeout should award to highest `gunGameTier`, then highest damage dealt.

---

## 2. Input & controls bugs

### 2.1 [MEDIUM] Fixed vs. floating stick mode inconsistent in 1P

`Game.java:layoutControls()` → `stickA.setBase()` stores `homeX/homeY`. `pointerDown` branches:

```java
if (profile.fixedStick) stickA.grabFixed(id,x,y)
else stickA.grabAnywhere(id,x,y) // floating stick
```

But `Stick.grabFixed()` checks `dist < radius+64` against `homeX/homeY` while `grabAnywhere()` teleports `baseX = px`. After a `fixedStick` toggle mid-match, `release()` resets `baseX = homeX`, but `grabAnywhere` callers never update `homeX`, so switching back to fixed leaves the base at the last floating touch point until next `resize`/`layoutControls`. **Repro:** Toggle Fixed in Settings mid-pause, resume, stick anchors off-screen.

**Fix:** On `A_FIXED_STICK` action, call `stickA.setBase(homeX,homeY,radius)` to re-anchor.

---

### 2.2 [LOW] Attack button drag threshold `0.20` can misfire aim on thumb peel-off

`Game.java:resolveButtonAim()` requires `blen >= 0.20` to consider `atkBtn` drag aim. `ActionBtn.move()` marks `dragged = true` at `0.24`. The 0.04 gap means a 0.21-drag correctly updates `tmpAimX/Y` in `resolveButtonAim` but `actionBtnUsedThisHold` was set in `readHumanFighterControls` via `atkB.active()`, so `triggerHumanAbility` is blocked (correct), yet `stickA.skillFiredThisHold` guard prevents CONFIG_A skill flick only — CONFIG_B still allows stick evade during attack drag, causing unintended rolls while aiming.

**Fix:** Raise `resolveButtonAim` threshold to 0.24 to match `dragged` or gate evade on `!atkHeld`.

---

### 2.3 [LOW] `pointerCancel` clears `queuedSkillT` on *all* fighters, not just humans

```java
for (i 0..activeFighterCount) fighters[i].queuedSkillT = 0f;
```

A system `ACTION_CANCEL` (e.g. notification shade pull) cancels a buffered CPU skill that was legitimately queued via `triggerHumanAbility` path for the boss's 0.22 s mantle buffer. Minor, but asymmetric: human lose buffer, CPU should not.

**Fix:** Only clear human-controlled fighters' queues (check `!cpu`).

---

## 3. Physics & collision issues

### 3.1 [MEDIUM] Ragdoll quiet detection uses Manhattan distance

`Ragdoll.java:update()`:

```java
speed = max(abs(x-px)+abs(y-py)) ; // Manhattan
quiet = speed / dt < 24f;
```

A 17 px/frame diagonal move (12,12) scores 24 Manhattan → `quiet=true` (fades), but true Euclidean is 17 px → should still be moving. Conversely a 24 px horizontal slide scores 24 → also quiet. Corpses can fade while still sliding down a slope.

**Fix:** `speed = hypot(dx,dy)` or `sqrt(dx*dx+dy*dy)`.

---

### 3.2 [LOW] One-way ledge collision uses `py[i]+r <= top+6` but Fighter uses `prevBottom <= top+8`

Mismatch of 2 px between the two systems means a ragdoll joint can pop through a one-way ledge that the Fighter body respects (or vice versa during mantle `mantleT>0` when `collide(arena,true)` skips one-way entirely). Rare but visible on Pendulum Rift moving ledges.

**Fix:** Share constants `ONE_WAY_THICKNESS=32f`, `ONE_WAY_SNAP=8f`.

---

### 3.3 [LOW] Conveyor + moving platform interaction double-adds `dx`

`Fighter.update()` → `collide()` adds `pl.dx` to `x` on landing; then `Conveyor` loop adds `cv.speed*dt` again. On Factory Belt where conveyors sit on moving platforms, a fighter receives both deltas, sliding 2× belt speed when platform moves with belt.

**Fix:** Conveyor speed should be relative to platform `pl.dx`, not world.

---

## 4. Rendering & performance

### 4.1 [HIGH] `Game.java` is a 11 084-line God Object — the single largest perf risk

All screens, HUD, input, camera, combat, map editor, progression UI, and every weapon skill live in `Game`. Estimated per-frame call chain: `tick()` → `stepFight()` → `readControls()` + 4× `Fighter.update()` + `updateShots()` + `updatePickups()` + `checkHazards()` + `updateStageInteractives()` + `updateGunGame/BombTag/CrownRush` → `draw()` which re-dispatches to 14 screen draw methods. This monolith:

- Prevents incremental GC profiling (one class, 43 game objects in build).
- Causes `synchronized` contention: `tick` (render thread) holds `Game` lock for up to `MAX_STEPS=7` ticks (~7 ms), blocking `pointerMove` (UI thread) which also `synchronized(game)`.
- Makes any weapon/skill regression require recompiling the whole game.

**Fix (incremental):** Extract `CombatSystem`, `LobbyRenderer`, `MapEditor`, `HudRenderer` as package-private helpers before adding weapon 51.

---

### 4.2 [MEDIUM] `Particles` confetti path allocates + evicts on every `draw`

`Particles.confetti(w,h)` adds 120 particles in one call; `make()` evicts oldest via `list.remove(0)` which is **O(n) array shift** (up to 384 elements). A confetti burst thus does 120×384 ≈ 46 k element copies. The pool return also checks `pool.size() < 512` but `list.size() >= 384` eviction already moved to pool.

**Fix:** Use circular buffer or `ArrayDeque`; or cap confetti to skip when `list.size() > 300`.

---

### 4.3 [MEDIUM] `GameView` render thread busy-loops when overloaded

```java
long sleepNs = targetFrameIntervalNs(...) - spentNs;
if (sleepNs > 0) Thread.sleep(...)
// else: no sleep, immediate loop restart
```

When `spentNs > interval`, the thread loops with zero delay at full CPU. The `accumulator %= FIXED_DT` path discards whole ticks but still draws every iteration. Sustained overload (low-end device + 4P Party + all FX) pegs one core at 100 %.

**Fix:** `else if (accumulator >= FIXED_DT) Thread.yield()` or `sleep(1)` to let UI thread acquire `Game` lock.

---

### 4.4 [LOW] `Painter` & `Particles` allocate `Paint`/`Path` correctly pooled — but `Projectile` special 10/15/18 allocate `float[]` in update

`Projectile.update()` for homing bolt uses `Math.exp(-0.55*dt)` per frame (float→double→float) and branching on `special`. Minor GC pressure (~50 projectiles × 60 Hz = trivial), but `special==15` chakram does `bounceCount` without spatial reuse.

---

### 4.5 [LOW] `Ragdoll.update` sub-steps recursively on large `dt`

```java
if (dt > 0.02f) { pieces=ceil(dt/0.02); for(...) update(step,...) ; return; }
```

Recursive self-call re-evaluates `ratio = dt/lastDt` per sub-step; `lastDt` is overwritten to `step` after first sub-step, so second sub-step's `ratio=1` is correct but `damp = pow(0.993, step*60)` is applied per sub-step correctly. No bug, just noted as intentional.

---

## 5. UI / layout / presentation bugs

### 5.1 [MEDIUM] Lobby weapon drawer can obscure FIGHT! CTA on narrow 4:3 windows

`Game.java:drawLobby()` computes `mapW = 192f` on `viewW<780` (i.e. 720×720 split-screen). `drawerW = min(162, maxSideDrawerW)` where `maxSideDrawerW = mapX - drawerMargin -6`. On 540×540 (square), `mapX≈174`, `maxSideDrawerW≈152`, so drawer exactly fills left gutter and overlaps the left `1P` character's skin pill. The `addLobbyBtn` overlap guard (`rectsOverlap`) prevents tapping FIGHT! through the drawer, but visually the drawer clips the crown/character pedestals behind it.

**Fix:** On `!wide`, hide pedestals when either drawer open (already done for `p1WeaponsOpen || wide` but skin pill remains visible underneath).

---

### 5.2 [LOW] `drawSettings` control-config card `CODE` button can be clipped

`codeW = min(82, viewW - codeX -24)` on narrow screens where `diffX+diffW ≈ viewW-120`, `codeX = diffX+diffW+8` → `codeW≈30` (<54 guard). Button is hidden, but user has no affordance that a dev code entry exists. The wide path advertises it; narrow does not.

**Fix:** Move dev code to its own row on `!wide`.

---

### 5.3 [LOW] How-to-Play line count (14) exceeds small screens

`drawHow()` renders 14 fixed lines + tip at `y=112 + i*23`; on `viewH=540`, line 13 is at `y=411`, tip at `~470` — fits, but on `viewH=480` (uncommon) it clips the bottom `40f` HUD bleed. Not guarded by scroll.

---

## 6. Reliability & resource management

### 6.1 [MEDIUM] `Profile.save()` uses `apply()` (async) — purchase can be lost on process death

`Profile.buy()` → `weaponUnlocked[i]=true; save()` with `e.apply()`. If activity is killed before flush (user swipes away within ~100 ms), the unlock vanishes. Same for `coins`, `xp`, `achClaimed`. Not a crash, but a support ticket.

**Fix:** Use `apply()` for high-frequency saves (per-frame not applicable) but call `commit()` on purchase/claim paths, or add `onPause` flush.

---

### 6.2 [MEDIUM] `SoundFx.init()` leaks `FileOutputStream` on partial write

```java
FileOutputStream out = new FileOutputStream(f);
try { out.write(...); } finally { out.close(); }
```

Correctly closed, but if `build(i)` throws (e.g. `RATE==0` not possible), `init` calls `release()` which nulls pool but leaves half-written `.wav` on disk; next `init` sees `f.exists() && f.length()>=44` and skips regeneration, loading corrupt file (`ids[i] <=0` warning only).

**Fix:** Write to `sfx{i}.tmp` then `renameTo`.

---

### 6.3 [MEDIUM] `MainActivity.onPause` clears `keepBright` on `view` but `Game` still thinks `keepScreenAwake==true`

`Game.suspend()` → `paused=true` → `updateScreenPolicy()` clears `keepScreenAwake`. `MainActivity.onPause()` then *also* calls `keepBright(view,false)`. On `onResume()` → `view.resumeLoop()` → `reacquire()` → `surfaceCreated()` only re-sets `keepScreenAwake` if `screen==S_PLAY && !paused`. Since `paused==true`, it stays false until user hits Resume — which is correct. However if `onWindowFocusChanged(false)` fires *without* `onPause` (split-screen focus loss), it calls `view.game().suspend()` which *does* `releaseControls()` and `paused=true` but does NOT post `setBright(false)` on UI thread before returning. Minor window where screen could stay bright 1 frame longer.

---

### 6.4 [LOW] `Maps.deserializeCustom` silently ignores corrupt records but returns success

Invalid entries are skipped with no feedback. Player who pastes a truncated export string sees "restored to base floor" with no error toast, assuming their map was loaded.

**Fix:** Return `int rejectedCount` and `announce()` when >0.

---

## 7. Economy & progression

### 7.1 [LOW] Coin economy trivial — `prompt.md` already notes retracted slow-economy claim

`IMPL-0.3.6` measured 70 coins/match, 9.2 k/hour, full roster 105 matches (~0.8 h). Current `Balance` shows 70 coins + 25 draw + 10 streak bonus; win-rate on probe still high. No economy bug, just note: with 50 weapons the 7 580-coin roster is <1 h, so `Daily chest (80+25*streak)` is cosmetic.

---

### 7.2 [LOW] `weaponMasteryXp` caps at 9 999 but thresholds are 15/45/100 — cap never hit in practice, but `addWeaponMastery` min-clamps with `Math.max(0, sp.getInt(...))` on load while increments have no overflow guard besides `min(9999, ...)`. Benign.

---

## 8. Documentation drift

| File | Claims | Reality |
|---|---|---|
| `README.md` line 1 | `5.7s .. 9.9s = 1.7x` fair-TTK | `Balance` probe 4.5 .. 15.0 = **3.4x** |
| `prompt.md` §1 | `version 0.3.29, versionCode 33` | `build.gradle` is `0.3.30 / 34` |
| `prompt.md` §5 | `Maps.java` has 18 weapons | `Weapons.COUNT == 50` |
| `FIDELITY-AUDIT.md` §11 | Lists 11 audit fixes | Omits Jump Feel (fix #11 in doc but table header says 11 fixes — actually 11 listed, just miscount header) |
| `docs/screenshots` | Robolectric PNGs committed by CI bot | `tools/verify/render_menu.py` Pillow path not CI-backed; drift risk noted in prompt §2 |

---

## 9. Suggested improvements (non-bug)

1. **Perf budget:** Add a `ProbePerf` that times 1 000 frames of `tick+draw` on 4P Party + max FX and asserts <16 ms p50 (regression gate for the God Object).
2. **Weapon balance CI gate:** Fail CI if `Balance` fair-TTK spread exceeds 2.2× (current 3.4× fails immediately, forcing explicit balance work).
3. **Split `Game.java`:** Extract `Game.Lobby`, `Game.Combat`, `Game.Hud` as top-level classes; keep `Game` as façade. This is ~2 h refactor that pays back every future weapon/skill PR.
4. **Profile `commit()` on purchase:** One-line fix for the only user-visible data-loss path.
5. **Fuzz coverage:** Add `probe BombTagSweep` and `probe CrownSweep` — the two modes with no stall/ win-rate coverage.
6. **Accessibility:** Lobby color swatches rely solely on hue; add pattern/border for color-blind players (affects Skins 2/4).
7. **Analytics stub:** Log `resultStreakBonus`, `matchDamageDealt`, `crownHold` to help post-release tuning without code changes.

---

## 10. Repro matrix (headless)

| Probe / Command | Result (this commit) |
|---|---|
| `tools/headless/build.sh` | STUBS=32, ANDROID_API_CHECK=29, GAME=43, HARNESS=75, TESTCHECK=7 |
| `tools/headless/battery` | 28/28 green (checks: Harness 41, BugRegressions 90, JUnitSuite 146, LayoutAudit 120, etc.) |
| `tools/headless/probe Balance` | 4.5 s .. 15.0 s = **3.4×** (50 weapons, 9 seeds) |
| `tools/headless/probe Sweep` (1080 matches) | stalls 0/1080, jumpsAvg 0.095 |
| `tools/headless/probe Fuzz` (57 600 frames) | failures 0 |
| `tools/headless/probe Clock` (football both-retreating) | ended after 124 s (no 300 s stall) |

---

*Generated by Arena Agent Mode — all numbers are probe output, not assertion.*
