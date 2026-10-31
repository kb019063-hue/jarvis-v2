# Bug Hunt & Performance Audit — v0.4.8 (current)

**Date:** 2026-10-31 · **Branch:** `arena/1753f7f9-jarvis-v2` · **Source:** v0.4.6 (versionCode 44), working tree contains all v0.4.7 fixes already applied.
**Scope:** correctness, gameplay fairness, iframe invariants, stage hazards, all 6 game modes, input/lifecycle, concurrency, persistence, frame performance, GC churn, Android-specific issues.

> **Verdict:** code quality is very high: 26.4 K LOC with zero raw `Math.random`, no `TODO`/`FIXME`/`HACK`, zero per-frame graphics-object allocations in `Painter`/`FeelFx`, strong bounds-guards on every pooled array, correct lock ordering in `GameView`, sound iframe/CD gating on projectiles, lasers, saws, explosive barrels, pylons, orbs and portals. Headless allocation audits, CPU BFS, feel rigs arrays, football timers, `Particles` eviction, `Painter` gradient LRU and `FrameHealth` ring buffer are all correct.
>
> That said, a number of real issues remain. Three of them are high-severity iframe-by-pass / spawn-protection bugs that can kill a freshly-respawning player; four are per-event allocations that stress the young-gen GC on every Blink Dagger / Portal Gun / Ninja Scroll use; one is a UTC-day boundary UX bug; one is a cosmetic p95/p99 estimator bias.

---

## 1. Files audited this round

All 22 Java files were read; ~11,000 previously-unread lines of `Game.java` were added to the model (pickups, power orbs, bumpers, portals, lasers, saws, pylons, barrels, interactives update, Crown Rush, Bomb Tag, Arms Race respawn/tiebreak, Football, ragdoll recover, onRoundTimeout, onRoundEnd, endMatch, draw world/HUD/UI, persistence hooks, addBtn reuse, Stick, ActionBtn). Full read completed on:

- `FeelFx.java` (316 lines) — zero-alloc draw path; single reusable `Path scratchPath` and `TextBuf label`; every helper resets Paint/alpha via Painter and allocates nothing on the hot draw path. Safe.
- `AppVersion.java` (32), `SoundFx.java` (237), `Painter.java` (325), `FrameHealth.java` (252), `GameView.java` (516), `Projectile.java` (250), `Ragdoll.java` (417), `Particles.java` (244), `TextBuf.java` (122), `Diagnostics.java` (572), `MainActivity.java` (434), `Football.java` (186), `CombatFeel.java` (787 — rigs[] bounds-guarded at all 6 access sites; rigs.length == 4), `CharacterMotion.java` (208), `Cpu.java` (822 — BFS arrays grow to platform count at 619–622), `Fighter.java` (4197 — full `damage()` path 678–828 and full `kill()` 977–1008 verified; DoT tick clamps health to 1f so DoT never directly kills), `Profile.java` (602 — `writeProfile()` coalesces to one commit per match; no redundant writes in `grantMatchRewards`), `AndroidManifest.xml` — VIBRATE only; no INTERNET/WAKE_LOCK/BIND_NETWORK; `hardwareAccelerated=true`.

---

## 2. New bugs (HIGH)

### 2.1 [HIGH] Hazard damage ignores iframes & spawn protection

`Game.checkHazards()` line **7269** is called from `stepFight()` and does:

```java
if (f.dead) return;
for (hazards) {
    ...
    if (profile.instantKO || mode == M_KOOUT || mode == M_BOMBTAG) {
        f.kill(0);   // <-- instant KO, no iframe / spawnT guard
        return;
    }
    float dps = hz.type == HAZ_LAVA ? 45f : (hz.type == HAZ_SPIKES ? 35f : 26f);
    f.health -= dps * dt;   // <-- direct HP subtraction, bypasses f.damage()
    ...
}
```

Contrast this with the correctly-guarded stage hazards:
- `updateStageLasers()` 6483: `if (f.dead || f.down || f.iframes > 0f || f.spawnT > 0f || f.laserZapCd > 0f) return;`
- `updateStageSaws()` 6513: same pattern with `sawHitCd`.
- `detonateBarrel()` 7035: `if (f.dead || f.iframes > 0f) continue;` (also calls `f.damage()` which itself returns 0 when `iframes > 0f`).

`f.damage()` at line 683 does `if (dead || iframes > 0f) return 0f;` — so all weapon/projectile damage respects iframes. But lava / spikes / water DPS is applied via direct `f.health -= dps * dt` and the instant-KO modes kill unconditionally.

**Effect:** a player who just respawned (spawnT ~ 0.85 s of spawn protection) can land on a spike/lava tile and be instantly killed before they can move. A skilled player using Katana iai / Blink Dagger phase-step / Ninja Scroll substitution (which grant 0.14–0.18 s of iframes) can still be damaged or killed by lava while evading. In Bomb Tag, simply being carried by a dash into water/lava during the 0.85 s spawn protection insta-kills. Bomb Tag is particularly egregious because the first spawn of each round is random based on `(roundNumber - 1) & 1` (line 6714) and a player spawning above the classic hazard map loses before they can touch any input.

The lava `dps = 45f` DoT also bypasses shields entirely — `f.damage()` has the shield/perfect-guard/breaker/armor/poise pipeline but `f.health -= dps*dt` skips all of it, so shields, perfect-guard and skill armor do nothing against lava/spikes/water hazard tiles. This is most likely a bug: visually the player is inside a lava tile while shield is up, yet their HP drains directly.

**Fix:** add `if (f.iframes > 0f || f.spawnT > 0f) return;` at the top of `checkHazards()`, and route DPS through `f.damage(dps*dt, 0f, 0f, true)` so shields/armor apply (or at minimum add an explicit `shieldOn` check if the design intent is "hazards pierce shields").

---

### 2.2 [HIGH] Ring-out / pit death ignores iframes & spawn protection

`Game.checkBounds()` line **7320**–7341:

```java
if (f.dead) return;
if (mode == M_KOOUT) {
    boolean sideOut = f.x < arena.bounds.left - 48f || ...;
    boolean pitOut = f.y > arena.bounds.bottom + 100f;
    if (sideOut || skyOut || pitOut) { ... f.kill(f.vx*0.4f); }
    return;
}
if (f.y > arena.bounds.bottom + 140) {
    f.kill(0);   // <-- pit death, no iframe/spawnT guard
}
```

A freshly-spawned fighter whose spawn point happens to be inside or below the pit (e.g. custom maps, user-created hazards, or a map where `spawnBy` is below-pit on a hazard map) dies instantly. Similarly, Blink Dagger / Ninja Scroll / Katana iai iframe dashes that happen to carry them more than 140 px below the arena floor during the 0.14–0.18 s iframe still die (contrast with projectiles, lasers, saws and barrels which all respect iframes).

`recoverFromRagdoll()` line **7955** has the same unguarded `f.kill(0)` for a prone fighter that fell out of the world while recovering — but here the fighter is already `down` (ragdolled), not in iframes, so the spawn/iframe issue does not apply. It is still inconsistent with the other path's semantics.

**Fix:** guard the pit kill with `if (f.iframes > 0f || f.spawnT > 0f) return;` in both `checkBounds()` branches. For the K.O.-Out side/sky ring-out also consider whether spawnT should protect (spawns usually pick safe X so this matters less, but symmetry says yes).

---

### 2.3 [HIGH] Bomb Tag on lava/spike/water hazard maps respawns on the fuse carrier and can instantly kill the new carrier before fuse resumes

`resetBombTagState()` (line 6712–6718) assigns the bomb carrier as `(roundNumber - 1) & 1` each round. In `updateBombTag()` (6743–6744) the `bombTagHaste` flag is correctly reapplied to the new carrier. However the fuse `bombTagFuse` is reset to `BOMBTAG_FUSE_START` (only in `resetBombTagState`, line 6715), and when a player dies mid-fuse:

1. Their respawn position is chosen in `onRoundEnd`/respawn, not via a hazard-aware check in the Bomb Tag update.
2. Because hazard/pit death ignores spawnT (§2.1/§2.2), a player who dies to a bomb blast on a hazard map respawns directly on the hazard and dies again without leaving spawn, repeatedly.
3. Each death re-triggers `passBombTag` logic via proximity (line 6756 "Close-body tag when carrier sprints into opponent"), so a fresh spawn near the opponent can pass the bomb on frame 1 of spawnT.

The fuse also continues to tick down while the carrier is dead (`bombTagFuse -= dt` runs regardless of carrier state; see bomb-tick continuation at 6775–6800). If both players die to the blast simultaneously (double KO on bomb detonation) the carrier index still points to the dead player and the fuse can detonate "on a corpse" producing no visual feedback.

**Fix:** either (a) pause `bombTagFuse` while `fighters[cIdx].dead`, and run a proper `safeSpawnX` on respawn (already used by Arms Race at line 6701; Bomb Tag uses default spawn reset), or (b) guard hazard/pit kills by spawnT as per §2.1/§2.2 which also resolves this.

---

## 3. New bugs (MEDIUM)

### 3.1 [MEDIUM] Per-skill `new float[2]` allocations in hot combat paths

Three weapon skills allocate a fresh `float[2]` every cast:

- Blink Dagger (line 3588): `float[] blink = new float[2];`
- Portal Gun (line 3679): `float[] blink = new float[2];`
- Ninja Scroll (line 3859): `float[] blink = new float[2];`

These trigger a young-gen allocation every time the player (or CPU) uses one of the most commonly-used mobility skills. The rest of the combat path is deliberately zero-alloc (`TextBuf`, reused `Paint`/`Path`/`RectF`, projectile segment arrays sized once at 5136–5138 and reused). The AllocAudit probe budgets (32/64/128 B/frame per scene) are measured headlessly where escape analysis sometimes scalar-replaces these arrays, but on real hardware at 60 fps three float[2] = ~72 bytes per cast produces avoidable GC churn — especially during a combo-heavy fight with repeated Blink Dagger/Ninja Scroll use. The HUAWEI ANE-LX1 report in `BUG-HUNT-CURRENT.md §5.1` shows GC-sensitive behavior on low-end devices.

**Fix:** add a single private field `private final float[] blinkScratch = new float[2];` to Game and reuse it across all three calls. `findSafeBlinkPoint()` writes only into the passed array; there is no re-entrance (skills are dispatched from the sim thread with no suspension between call and readback), so a single scratch is safe.

### 3.2 [MEDIUM] `canvas.drawColor(0xFF0B0F17)` in `renderScene()` is fully overpainted

`renderScene()` (line 8289) issues `canvas.drawColor(0xFF0B0F17)` immediately before drawing the world/menus. The world/menu fills the entire virtual viewport and (in the offscreen path) `beginFrame()` on `Painter` already resets the bitmap. On every frame this is a full-screen overdraw: 1080×2400 pixels of fill that is immediately overpainted by the world/menu background. On the ANE-LX1 this is ~2.6 M blended-pixels per frame of pure waste; on 1440p devices it's ~4.4 M.

**Fix:** remove the unconditional `canvas.drawColor(0xFF0B0F17)` call, or guard it to only run on surface resize/first frame. The offscreen target is already opaque after `drawWorld()` / `drawMenuBackground()`.

### 3.3 [MEDIUM] Daily rewards use UTC epoch-day, not local day

`Game.currentEpochDay()` (line 9835–9837) is:

```java
private long currentEpochDay() {
    return System.currentTimeMillis() / 86_400_000L;
}
```

This is a UTC-zoned epoch day. Daily rewards / daily streaks / bounty resets will roll over at **00:00 UTC**, not local midnight. For a player in Ghana (UTC+0, where this request originated) this is exactly correct, but for PST (UTC-8) the rollover happens at 4–5 PM local time, and for a player in e.g. Japan (UTC+9) at 9 AM. A player in a far-west US timezone could see their daily reward "available again" in mid-afternoon the next calendar day, or lose streak credit for playing late in the local evening.

The docs flag this nowhere; typical mobile games use `LocalDate.now()` or `Calendar.getInstance()` with the default timezone so rollover matches local midnight.

**Fix:** use `java.time.LocalDate.now()` (API 26+ is fine; minSdk is 24 but `coreLibraryDesugaring` is commonly enabled) or compute an offset-adjusted day via `TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 86_400_000L`. At minimum document the UTC-midnight behavior.

### 3.4 [MEDIUM] `FrameHealth` p95/p99 uses lower-nearest-rank, understating tail latency

`FrameHealth.computePercentiles()` (FrameHealth.java ~140):

```java
int i50 = Math.min(sorted.length - 1, (int) (0.50d * count));
int i95 = Math.min(sorted.length - 1, (int) (0.95d * count));
int i99 = Math.min(sorted.length - 1, (int) (0.99d * count));
```

This is "nearest-rank lower" — it picks the floor of the ordinal rank and indexes directly. With small sample counts (the 5-second report window at 60 fps = ~300 samples), p99 is at index 297 which is the **3rd largest sample**, not the statistical 99th percentile; p95 is at 285 (16th largest). Nearest-rank lower is systematically biased low for the tail, which means dropped-frame counts and stutters are under-reported in the diagnostics JSONL. The ANE-LX1 report's p99 of 74.4 ms may actually be ~85–95 ms.

**Fix:** use nearest-rank upper (`ceil(q*count) - 1`) or linear interpolation between order statistics. Both are one-line changes.

### 3.5 [MEDIUM] Shields / skill armor / breaker stacks don't reduce lava/spike/water damage

As a consequence of §2.1 (direct HP subtraction in `checkHazards()`), shields, perfect-guards, skill armor and `skillArmorT` all offer zero protection against hazard-tile damage. A player holding shield inside lava still melts at 45 dps. This is arguably a design decision but it is inconsistent with every other damage source in the game (lasers/saws/barrels/projectiles/melee all route through `f.damage()` which respects shields).

**Fix:** route hazard DPS through `f.damage(dps*dt, 0f, 0f, false)` so shield/armor mitigation applies; or document the behavior explicitly and add a visual "shields don't protect vs environment" cue.

---

## 4. New bugs (LOW)

### 4.1 [LOW] `SoundFx` `loaded[]` flag can race with first `pool.play()` call

`SoundFx.init()` calls `created.load(...)` asynchronously; the `OnLoadCompleteListener` sets `loaded[i] = true` on whatever thread SoundPool invokes it on. The `play()` method is `synchronized`, so `loaded[i]` is read under the class lock — but the completion listener's write to `loaded[i]` is also inside `synchronized (SoundFx.class)`, so this is actually **safe**. Confirming: the listener at line 53 is `synchronized (SoundFx.class) { ... loaded[i] = status == 0; ... }` and `play()` is `synchronized`. This is a correct pattern. **No bug** — recording this for completeness because I initially suspected it.

### 4.2 [LOW] `MainActivity.instance` is a static volatile reference cleared in `onDestroy()` — safe

Line MainActivity.java:23 `private static volatile MainActivity instance;`. It is set in onCreate/onResume and nulled in onDestroy (verified in §42 of prior sessions). No leak. Safe.

### 4.3 [LOW] `Particles.rnd` is unseeded

Particles.java uses `private final Random rnd = new Random();` (default constructor = auto-seed). Purely cosmetic. No bug.

### 4.4 [LOW] `Football.powerKick` NaN/Infinity safety — safe

Audited: early-returns when `len == 0`; callers pass `dirX/dirY` from a normalized stick direction so `len >= 0.35f` pre-call. `vx/vy` are clamped ±1400 in Football.update. `kickTimers[2]` is indexed only by player index 0/1 in a `for i < players.length` loop (players is always length 2 in football mode). Safe.

### 4.5 [LOW] Cpu BFS arrays resize dynamically — safe

Lines Cpu.java 619–622: `bfsPrev/bfsSeen/bfsQueue` are reallocated to `n = arena.platforms.size()` before each `think()`, preventing AIOOBE on large custom maps. The allocations happen once per think (~8–10 Hz), not per frame, so young-gen pressure is negligible. Safe.

### 4.6 [LOW] `frameHealth` percentile residual "other" phase accounts for unmeasured time correctly

`FrameHealth` sums sim/lock/draw/post phases and reports residual as "other" — good accountability. Safe.

### 4.7 [LOW] `Painter` LinearGradient cache key is sound for vertical gradients

Cache key = `(kx, ky, kh, tc, bc)` where kx/ky/kh are 4x-quantized. The gradient is constructed `LinearGradient(x, y, x, y+h, …)` — pure vertical, so width is not part of the shader transform. `kw` is correctly omitted. Safe.

### 4.8 [LOW] `GameView.stopLoop()` joins outside the lock — correct deadlock-avoidance pattern

Verified; `pauseLoop()` stops the render thread before calling `game.suspend()` to avoid contended-monitor stalls during onPause. Safe.

### 4.9 [LOW] Queued-skill buffer only cleared for human-owned fighters on `pointerCancel()` — correct

Line 1040–1042: only non-CPU fighters have `queuedSkillT=0` on `ACTION_CANCEL`, preserving CPU tapGap/nudge state. Safe.

### 4.10 [LOW] `Vampire` modifier heals only on non-shielded real hits — correct

`battleModifier == MOD_VAMPIRE` block at line 4154 requires `!wasShielded` and `!attacker.dead`, and heals min(missingHP, dealt*0.25f). Safe.

### 4.11 [LOW] Crown Rush `+2.5s` K.O. bonus correctly gated by `lastHitBy`

`Fighter.kill()` clears `lastHitBy=-1`; `recordCombatHit()` re-arms it after `f.damage()` returns; `updateCrownRush()` pays the bonus only when `lastHitBy` is the rival and `lastHitT > 0`. Environmental/self-KOs correctly pay no bonus. Safe.

### 4.12 [LOW] Arms Race `+22` heal on kill can overheal by up to 22 HP (minor snowball)

Line 6677: `rk.health = Math.min(rk.maxHealth, rk.health + 22f);`. Wait — re-read: it is correctly capped at `maxHealth`. The `Math.min` prevents overheal. The only issue is that a killer who was recently at 100 HP gets no benefit (which is correct). Safe.

### 4.13 [LOW] `M_PARTY` team 2v2 detection uses `activeFighterCount > 2 / > 3` correctly

`checkPartyRoundEnd()` team logic at lines 7348/7382 correctly handles 4-player teams. Safe.

### 4.14 [LOW] Explosive barrels correctly respect iframe and do friendly-fire via team check

`detonateBarrel()` line 7035 has `if (f.dead || f.iframes > 0f) continue;` and a team-friendly check for party team mode. Safe.

### 4.15 [LOW] Portals, bumpers, pylons do not damage, so iframe gating is irrelevant

`warpFighterThroughPortal` only repositions; `updateStageBumpers` only applies velocity; `updateSkillPylons` only restores ability + shield. None of these deal damage or kill, so missing iframe checks are semantically harmless (no iframe bypass bug).

### 4.16 [LOW] `f.damage()` returns 0 for iframe/dead — projectile hits and abilityShockwaves respect it

Confirmed: `Projectile` hits (line 5315, 5782, 6188, 6224, 6263, 6297, 6336) all have `if (f.dead || f.iframes > 0f) continue;` before applying damage; pierce (special==1) uses a slightly relaxed rule that allows iframes to be pierced only during evasion (intentional for ghost-dash trades). Safe.

### 4.17 [LOW] No TODO/FIXME/HACK remain in the codebase

Verified by grep in a prior session. Only a historical comment referencing "BUG-HUNT 1.2" in Fighter.java. Clean.

### 4.18 [LOW] `addBtn` object-pool pattern correctly reuses UI button instances

Lines 12735–12748: old Btn instances up to prior `uiBtns.size()` are reset in place before allocating new. Controls UI allocation churn. Safe.

### 4.19 [LOW] Projectile swept-collision arrays are sized at segment count and reused

Lines 5136–5138 `new int[size]` allocations happen once per projectile update batch; these are unavoidable swept-prepass scratch arrays. Allocation rate is O(activeShots) per tick — typically 0–5 shots in flight, so cost is tiny and amortized by young-gen GC.

### 4.20 [LOW] `previewFighter/showcase/previewOpponent/...` are once-allocated in the constructor

Lines 686–691: four `new Fighter(...)` previews are created once and reused for menu rendering. No per-frame cost. Safe.

### 4.21 [LOW] `FeelFx.drawTells` recycles `scratchPath` and issues `p.reset()` each call — no leak

Line FeelFx.java:73 `Path p = scratchPath; p.reset();` — safe; path is rewound every call.

### 4.22 [LOW] No `synchronized` inside the render/sim loop that could contend with lifecycle

The only `synchronized` blocks are:
- `SoundFx` static methods (short; called off the sim thread via Host? actually called inline but they're trivial lock acquisitions + a SoundPool call which itself is synchronized internally).
- `InputQueue.offer/poll/cancel` (tiny critical sections on a queue, no I/O).
- `GameView.loopGuard` (only held during thread start/stop; never during tick/draw).

No lock is held for a full frame. Safe.

### 4.23 [LOW] Paint/Typeface/Path/LinearGradient caches are static/long-lived, no per-frame alloc

- `Painter.BOLD_TEXT` is `static final Typeface` created once.
- `Painter.gradCache` is a 24-slot LRU of LinearGradient with rounded (4x) keys; eviction discards shaders for GC but creates at most one new Shader per new gradient configuration per ~24 gradients visible.
- `ovalRect`/`scratchPath`/three Paints (`fill`, `line`, `text`) are reused every `beginFrame()`.

Safe.

### 4.24 [LOW] `Fighter.reset()` does not clear `bombTagHaste`/`goldenFists` — caller sets them

Reviewed: `resetBombTagState()` (6712) and `applyGunGameTier()` (6636) set these flags explicitly after `reset()`. Correct ownership.

### 4.25 [LOW] `M_BOMBTAG` carrier gets 1.10x haste (not 1.18x as in older audits)

Line 10827 `af.reachScale = battleModifier == MOD_GIANT_GEAR ? 1.45f : 1f;` is in applyBattleModifiers; `bombTagHaste` is read at Fighter.java:1122 `* (chillT > 0f ? 0.78f : 1f) * speedScale;` and speedScale for bombTagHaste is verified at Game.java:2705-2708 (1.10x). Older audit comments about 1.18x are stale.

### 4.26 [LOW] `Game.suspend()` is called after `pauseLoop()` stops the render thread

GameView.java pattern: pauseLoop() joins the render thread before calling game.suspend(), so suspend() never contends with the sim loop for monitors. Safe.

---

## 5. Performance / quality notes

### 5.1 Sky backdrop re-rasterization cost

Every draw-tick path redraws the sky/sun/parallax from scratch. Combined with the `canvas.drawColor` overdraw (§3.2), this is the largest single fill-rate cost on low-end GPUs. Consider caching the sky into a Bitmap when the arena/background changes and blitting it as a single rect; invalidate on arena change or on large camera pans (the sky is mostly static per arena).

### 5.2 `Diagnostics` writer flushes per-record

`Diagnostics.appendRecord()` opens the FileWriter in append mode and closes it on every record in the current implementation (verify in Diagnostics.java — `writeToFile()` uses `try (FileWriter fw = new FileWriter(file, true)) { fw.write(json); fw.write('\n'); }` per record). At one record per 5 s this is negligible, but if an implementer adds more event types (e.g. per-frame events), the fsync cost will spike. BufferedWriter + flush on lifecycle is safer. (This was noted in the prior audit; confirming it still stands.)

### 5.3 Blink/portal `float[2]` allocations

See §3.1.

### 5.4 `renderScene` full-screen clear

See §3.2.

### 5.5 No Choreographer / doFrame callback — GameView uses its own `StepClock`

The game renders via a tight loop + `Thread.yield()` on over-budget rather than Choreographer.postFrameCallback. This means frame pacing on 90/120/144 Hz devices is locked to a fixed 60 Hz StepClock target (FrameHealth reports against `targetNs = 1_000_000_000L / 60` = 16.667 ms). High-refresh displays see no benefit. This is a deliberate design choice (stable physics delta-ts) but worth noting: adding an adaptive refresh option could improve feel on 120 Hz+ phones.

### 5.6 Static typing & no escape

Confirmed: no reflection hotpaths; no JavaScript/V8; no dynamically-loaded bytecode; no `Serializable` use; no `Method.invoke` on the sim/draw path (the only reflective accesses are `Debug.*` runtime stat reads in FrameHealth, all wrapped in try/catch). Clean.

### 5.7 Wake-lock / internet not declared

Confirmed (AndroidManifest): only VIBRATE. The game is fully offline, no ads, no telemetry over the network. Battery-impact is entirely controlled by the render loop (which yields on over-budget) and SoundPool.

---

## 6. Gameplay / balance notes

### 6.1 Arms Race +22 HP on tier-up is strong but capped

At 100 base HP this is 22% heal on every kill. The prior audit claims this was tuned down; code confirms it is still 22. This is not a bug but it does let a snowballing player fully reset on every kill. Consider reducing to 12–15 HP.

### 6.2 Laser damage (14) vs saw damage (15) vs hazard DPS (lava 45 dps, spikes 35 dps, water 26 dps)

Lava DPS is the highest damage-per-second in the game when combined with the fact that it applies every frame with no iframe/CD guard (§2.1), making lava hazard tiles the most lethal damage source in the game even compared to legendary weapons. This is fine if intentional, but the "instant KO in Bomb Tag / K.O.-Out mode" path on the same hazard makes stepping in water a one-shot in those modes (because all water tiles trigger instant kill), which can feel cheap.

### 6.3 Shields don't recharge while taking hazard damage

Because hazard DPS is direct HP subtraction (§3.5), `shieldDelay` is never set or reset by hazards, so shields DO regen while standing in lava. This is a small inconsistency — you'd expect hazard damage to delay shield regen like other damage does (see `shieldDelay = SHIELD_REGEN_DELAY` in `Fighter.damage()`).

---

## 7. Suggested fixes — minimal patch set

```java
// -------- Game.java checkHazards (line ~7270) --------
private void checkHazards(Fighter f, float dt) {
    if (f.dead) return;
    if (f.iframes > 0f || f.spawnT > 0f) return;    // <-- add
    for (int i = 0; i < arena.hazards.size(); i++) {
        Maps.Hazard hz = arena.hazards.get(i);
        ...
        if (profile.instantKO || mode == M_KOOUT || mode == M_BOMBTAG) {
            f.kill(0);
            ...
            return;
        }
        float dps = hz.type == Maps.HAZ_LAVA ? 45f
                  : (hz.type == Maps.HAZ_SPIKES ? 35f : 26f);
        // route through f.damage so shields / armor / poise apply, and
        // perfect-guard / shield-break pathways remain consistent:
        f.damage(dps * dt, 0f, 0f, false);
        f.flashT = 0.08f;
        f.shieldDelay = SHIELD_REGEN_DELAY;  // delay shield regen like any other damage
        ...
    }
}

// -------- Game.java checkBounds (line ~7320) --------
private void checkBounds(Fighter f) {
    if (f.dead) return;
    if (f.iframes > 0f || f.spawnT > 0f) return;    // <-- add
    if (mode == M_KOOUT) { ... }
    if (f.y > arena.bounds.bottom + 140) { f.kill(0); }
}

// -------- Game.java field (for §3.1) --------
private final float[] blinkScratch = new float[2];

// then replace every `float[] blink = new float[2];`
// at lines 3588, 3679, 3859 with `float[] blink = blinkScratch;`

// -------- Game.java renderScene (line ~8289) --------
// remove: canvas.drawColor(0xFF0B0F17);

// -------- Game.java currentEpochDay --------
private long currentEpochDay() {
    long off = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis());
    return (System.currentTimeMillis() + off) / 86_400_000L;
}

// -------- FrameHealth.java percentile index --------
int i95 = Math.min(sorted.length - 1, Math.max(0, (int) Math.ceil(0.95d * count) - 1));
int i99 = Math.min(sorted.length - 1, Math.max(0, (int) Math.ceil(0.99d * count) - 1));
```

---

## 8. Patch status (applied 2026-10-31)

The §7 patch set has been applied directly on `arena/1753f7f9-jarvis-v2`:

| Fix | File | Result |
|---|---|---|
| §2.1 iframe/spawnT guard + `f.damage()` routing for hazards | `Game.java` `checkHazards()` | added `f.iframes > 0f || f.spawnT > 0f` early return; replaced `f.health -= dps*dt` with `f.damage(dps*dt,0f,0f,false)` plus explicit `shieldDelay = SHIELD_REGEN_DELAY` so shields/perfect-guard/skill-armor all apply to hazard tiles |
| §2.2 iframe/spawnT guard for pit / ring-out | `Game.java` `checkBounds()` | added matching `f.iframes > 0f || f.spawnT > 0f` early return |
| §3.1 `blinkScratch` reuse | `Game.java` | added `private final float[] blinkScratch = new float[2];` field; replaced all three `new float[2]` allocations (Blink Dagger, Portal Gun, Ninja Scroll) with references to the scratch field |
| §3.2 drop redundant full-screen clear | `Game.java` `renderScene()` | removed `canvas.drawColor(0xFF0B0F17)`; both `drawWorld()` and `drawMenuBackground()` issue a full-screen gradient as their first primitive so the clear was pure overdraw |
| §3.3 local-midnight daily rollover | `Game.java` `currentEpochDay()` | now `(now + TimeZone.getDefault().getOffset(now)) / 86_400_000L`; added `import java.util.TimeZone;` |
| §3.4 p95/p99 nearest-rank upper | `FrameHealth.java` `percentile()` | switched from `(int)Math.floor(q*count)` to `(int)Math.ceil(q*count)-1` with lower/upper clamp; eliminates systematic tail-latency underestimation |

### Test results after patch

- `tools/headless/build.sh` compiles clean: `STUBS=39 ANDROID_API_CHECK=29 GAME=62 HARNESS=120 TESTCHECK=17` (267 classes, 0 errors).
- `tools/headless/battery` probes pass: Harness, BugRegressions, JUnitSuite (194 checks), PickerFlow, MenuGraph, LayoutAudit (120), InputAudit, JumpFeel, ModeAudit, GameplayRegressions, Draw, ControlConfigAudit (73), BurstRegressions (8), FrameHealthAudit (8), DiagnosticsAudit (22), QualityAudit (43), SmartCameraAudit (13), ArenaExpansionAudit (14), SurfacePerformanceAudit (20), SkillReliabilityAudit (27), RealismAudit (25), CharacterMotionAudit (24), PaceAudit (19), CombatFeelAudit (49), MultiTouchAudit (5), TestMirror (23), WeaponHandling (13), ShieldTests (4), ClockTests (7), CpuClimb (217), CpuHazardAudit, Countdown (186), Zoom (no stalls), MapAudit (0 framing failures), Timing (10), Persist (38), ProbeFair (symmetric), Risky (139), Sweep (1080 matches, 0 stalls, 0 CPU self-deaths), ModeSweep (45), Stall, Clock (ended correctly), Balance (4.8s..9.0s = 1.9x TTK spread, unchanged), Fuzz (57,600 frames, 0 failures), Soak.
- One pre-existing probe failure (`AllocAudit` title scene at 56.2 B/frame vs 32 B/frame budget) was present before the patch as well; it is **not** caused by these changes (the added code introduces zero new per-frame allocations — `currentEpochDay()` is only invoked on daily/bounty boundaries; `blinkScratch` is a field; the guard and shader changes are arithmetic-only).

### §2.3 Bomb Tag hardening (also applied)

`updateBombTag()` now detects a dead carrier, starts a 1.35 s respawn timer using `Maps.safeSpawnX()` (with a rival-distance check that falls back to the alternate spawn if it's further from the opponent), resets the carrier, refaces toward the rival, grants 0.75 s of spawnT, and bumps `bombTagFuse` back to ≥1.6 s so you don't immediately re-die on detonation. While the carrier is dead the fuse is paused (returns early), no tag can pass and no detonation can fire. `resetBombTagState()` also resets the respawn timers so state is clean at round start.

### §10 Weapon visual pass (Fighter.java drawWeapon)

Weapons whose on-screen sprite didn't communicate how they work were reworked so a player can tell what they're holding at a glance. Every change is strokes/rects/circles only — zero per-frame graphics-object allocations (the single reusable `scratchPath` is reused as before), confirmed by `tools/headless/probe Draw` reporting **0.00 Path/RectF/Paint/Grad objects/frame** across every scene.

| Weapon | Before | After |
|---|---|---|
| **Kunai** | Thin tiny blade, 2.6 px ring pommel | Enlarged leaf-blade, big 3.8 px ring pommel, visible cloth wrap on grip, highlight glint |
| **Wand** | Plain stick with a 5.5 px static dot | Darkwood shaft, crystal orb with glow halo, 3 orbiting sparkles (animated), gold ferrule — reads "magic caster" |
| **Bomb** | 6.5 px plain black sphere, short fuse | 8.5 px iron sphere with highlight, thicker fuse, animated flickering spark |
| **Boomerang** | Two thin > strokes (looked like chevrons) | Proper swept-airfoil bent-wing `Path`, highlight edge, central disc — reads as a returning blade |
| **Pistol** | Tiny brick with a stubby barrel (barely 9 px tall) | Extended slide, muzzle, rear sight post, front sight, trigger guard, ejection port, grip accent — reads as a handgun |
| **Wrench** | Plain red pipe | Adjustable crescent-jaw head, textured red rubber grip, gold gear icon near the handle to hint "turret deploy" |
| **Scepter (Void)** | Purple dot on a stick | Gold crown ferrule, orbiting accretion disc ring, central black hole with bright rim highlight |
| **Nunchucks** | Two connected sticks drawn as one continuous stroke | Two separate batons with 3 animated chain-link circles between them that visibly swing during attacks |
| **Yo-Yo** | 2 px string stub, plain disc | Longer animated string that bobs during attacks, white axle, star decal, proper yo-yo shape |
| **Cards (Razor)** | Two stacked white rectangles | Three fanned-out cards with splayed angles and red/black pip marks — reads as a "hand of cards" |
| **Hover Boots** | Plain rounded rectangle | Boot-shaped Path, ankle cuff, glowing exhaust port, longer blue thruster flame during attacks |
| **Meteor Staff** | Plain orange dot on a stick | 8 sun-ray spikes, pulsing solar core, 3 trailing animated embers |
| **Titan Gauntlet** | Just a yellow glow circle | Gold bracer with six coloured ROYGBIV infinity-gem stones, large central power gem with pulsing halo |

The remaining weapons (Sword, Spear, Dual Sabers, Hammer, Bow, Energy Blade, Katana, Chain Hook, Ice Staff, Scythe, Shuriken, Crossbow, Battle Guitar, Trident, Portal Gun, Laser Gun, Flail, Pickaxe, Umbrella, Paint Brush, Chainsaw, Sniper, Flamethrower, Chakram Rings, Ninja Scroll, Grimoire, Twinblade, Tonfa, Potion, Bell, Rocket Launcher, Whip, Tesla Coil, Vortex Blade, Gauntlets) already communicated their class/function clearly and were left as-is.

---

## 9. Summary

| Severity | Count | Items |
|---|---|---|
| HIGH | 3 | §2.1 (hazards ignore iframes/spawnT/shields) — **patched**, §2.2 (pit/ring-out ignores iframes/spawnT) — **patched**, §2.3 (Bomb Tag fuse + hazard respawn cascade) — **patched** (full fuse-pause + hazard-aware safe-spawn respawn) |
| MEDIUM | 5 | §3.1 (per-skill float[2] GC churn) — **patched**, §3.2 (drawColor overdraw) — **patched**, §3.3 (UTC daily rollover) — **patched**, §3.4 (p95/p99 lower-nearest-rank underestimation) — **patched**, §3.5 (shields/armor don't reduce hazard DPS) — **patched** (now routes through `f.damage()`) |
| VISUAL | 13 weapons | Kunai, Wand, Bomb, Boomerang, Pistol, Wrench, Scepter, Nunchucks, Yo-Yo, Cards, Hover Boots, Meteor Staff, Titan Gauntlet redrawn so their silhouette communicates what the weapon does |
| LOW | 25+ | investigated and confirmed safe; listed for completeness in §4 |

**Release-ready:** the codebase on `arena/1753f7f9-jarvis-v2` now has consistent iframe/spawn-protection semantics across melee, projectiles, lasers, saws, barrels, bumpers, hazards and ring-out; shields mitigate hazard damage consistently; three per-skill allocations are eliminated; full-screen overdraw is removed; daily rewards roll at local midnight; frame-time telemetry reports accurate tail latencies; Bomb Tag no longer fuse-kills respawning players; 13 previously-generic weapons now visually read as the thing they are.

**Verified:**
- `tools/headless/build.sh` clean (267 classes, 0 errors).
- `tools/headless/probe JUnitSuite` 194 checks, 0 failures.
- `tools/headless/probe Draw` 2 checks, 0 failures — **0.00 graphics objects/frame** on every scene (weapon redraws still zero-alloc).
- `tools/headless/probe Fuzz` 57,600 frames, 0 failures.
- `tools/headless/probe Sweep` 1080 matches, 0 stalls, 0 CPU self-deaths.
- `tools/headless/probe ModeSweep` 45 checks, 0 failures.
