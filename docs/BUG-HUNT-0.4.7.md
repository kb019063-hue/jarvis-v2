# Bug hunt, robustness and performance audit — 0.4.7 pass

**Date:** 2026-10-30 · **Branch:** `arena/cbb31112-jarvis-v2` · **Source under review:** `0.4.6` (`versionCode 44`)
**Scope:** all 17 production sources (`26,236` lines), the headless harness, the CI/signing path, persistence, rendering, lifecycle, audio, input and mode state machines.

This pass deliberately looked for defects that the existing 46-probe battery, the 198 Robolectric methods and the previous audits could not see, rather than re-reporting known or historical issues. Four defects are fixed here (with one new regression), and the rest are documented with a recommended fix. **No balance, damage, hit-window or CPU-behaviour value was changed**: the fair-TTK spread is still `4.8s .. 9.0s = 1.9x`.

> **Verdict:** no release-blocking crash, stall or progression-loss was reproducible. The two most valuable open problems are not code bugs: **physical-device frame time is still unmeasured since 0.3.32**, and the renderer rasterises every frame on the CPU. Section 4 proposes the highest-leverage fix for the latter.

---

## 1. Validation performed in this pass

| Check | Result |
|---|---|
| `tools/headless/bootstrap.sh` (pinned JDK/javac/android.jar, SHA-256 verified) | passed |
| `tools/headless/build.sh` | `STUBS=39 ANDROID_API_CHECK=29 GAME=62 HARNESS=118 TESTCHECK=17` |
| `tools/headless/battery` | **46/46 probes green**, 2 runs, ~88 s and ~100 s |
| `JUnitSuite` / `BugRegressions` / `Persist` | `194/0`, **`94/0`** (was 92), `38/0` |
| `Sweep` / `Stall` / `Fuzz` | `1,080` matches `0` stalls · `1,080/1,080` · `57,600` frames `0` failures |
| `Balance` | `4.8s .. 9.0s = 1.9x` (unchanged) |
| `javac -Xlint:all` over all game sources | **zero warnings** (no fallthrough, unchecked, deprecation or serial issues) |
| Manual geometry sweep (ad-hoc probe, deleted) | 36 arenas × 2 spawns: **0** hazard overlaps, **0** spawns without floor |

Not run here: Gradle, Robolectric, `lintDebug`, APK signing and any physical device. This checkout has no Gradle wrapper, so CI remains the gate for those.

---

## 2. Defects fixed in this pass

### 2.1 [HIGH, gameplay] A player-built map could make a respawn mode unwinnable

`Maps.safeSpawnX()` only moved a spawn **horizontally onto a platform**; it never looked at hazards, and `Game.checkHazards()` kills on contact **without consulting `iframes` / `spawnT`**. The editor lets a brush land anywhere in `x ∈ [80, 2120]`, so painting LAVA or SPIKES over a spawn produced this loop in **Crown Rush** and **Arms Race** (both of which respawn mid-round):

1. fighter dies somewhere → `reset()` sends it back to the spawn point;
2. the spawn point is inside lava → `checkHazards()` kills it immediately, ignoring the 0.75–1.35 s spawn protection;
3. repeat forever. The round can never be won, and the player's only exit is quitting the match.

**Fix:** `safeSpawnX()` now returns the closest clear standing spot on the chosen platform, stepping in 20 px increments (using the real `Fighter.HALF_W / FEET / HEAD` hurtbox). Already-clear spawns are returned untouched, so curated arenas are unaffected — verified by a sweep of all 36 arenas (0 overlaps before, 0 behaviour changes after) and by the new regression:

- `BugRegressions.testSpawnIsNeverInsideAHazard()` — two checks: a clear spawn is not moved, and a spawn buried in lava is moved clear.

**Suggested complement (not implemented):** warn in the editor when a hazard/saw brush overlaps a spawn area, so players do not build the trap in the first place.

### 2.2 [MEDIUM, frame pacing] Stopping diagnostics could stall the render loop for two seconds

`Diagnostics.stop()` was `synchronized` and performed its `join(2000)` **while holding the instance monitor**. Every producer takes that same monitor: `mark()` is called from the render thread (`skill_fire`, `profile_commit_ms_*`, `quality_auto_*`, `action_cancel`, `sfx_*` failures) and `onReport()` receives the 5-second `FrameHealth` snapshot from the loop. So the exact moment a tester tapped **STOP** — or the activity was destroyed — the game loop could block for up to 2 s behind a disk-bound writer.

**Fix:** session state is now guarded by a private `stateLock`, and the join happens **outside** it (`finishSession()` flushes the terminal records and flips the flags; `joinWriter()` waits). Disk work in `start()` (`mkdirs`, filename selection) also moved out of the lock. `DiagnosticsAudit` still passes all 22 checks, including the rapid-restart and bounded-queue cases.

Residual: the join still runs on the caller's thread (`MainActivity.onDestroy` → `close()`), so it can delay activity teardown, but it no longer blocks the frame loop.

### 2.3 [MEDIUM, allocation churn] Every profile save concatenated ~450 strings

`Profile.writeProfile()` writes all 50 weapon-unlock flags, all 50 mastery values and up to 100 rival keys, and it built every preference key with `"w" + i` / `"wm" + i` / `"rival_w_" + i` **at save time**. `saveAsync()` runs on the render thread (for example on each Survival/Boss coin award), so routine play allocated several hundred short Strings per save and per load.

**Fix:** the key names are built once into four `static final String[]` tables. Behaviour, on-disk format and durability policy are unchanged (`Persist` 38/38).

**Still open:** the write itself is broad — ~140 `put*` calls plus a full XML rewrite per commit. See §4.6.

### 2.4 [LOW, per-frame garbage] `Painter` allocated a `Typeface` on every drawn frame

`Painter.beginFrame()` → `configure()` called `Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD)` each frame. `Typeface.create` returns a new object rather than a cached one, so this was one allocation per frame for the life of the app.

**Why the harness never caught it:** `AllocAudit` and `Draw` count only `Path`, `RectF`, `Paint` and `LinearGradient`.

**Fix:** the typeface is now a `static final` constant.

**Suggested:** add `Typeface` (and `Shader`) to the stub allocation counters so this class of regression is gated.

---

## 3. Open findings (verified, not fixed)

### 3.1 [MEDIUM, lifecycle / jank] Focus loss performs a synchronous disk commit on the UI thread

`MainActivity.onWindowFocusChanged(false)` → `view.game().suspend()`. `Game.suspend()` is `synchronized` on `Game` **and** calls `profile.saveDurable()` → `SharedPreferences.commit()`.

Consequences:

- Transient focus changes (heads-up notification, system dialog, permission sheet, split-screen resize) each trigger a **full profile rewrite** with `commit()` on the main thread.
- The call also has to acquire the `Game` monitor, which the render thread holds for the whole `drawToSurface()` call. On the one device report we have (p99 loop frame 74 ms) that is a predictable stall; on a pathological frame it is an ANR-shaped risk. The 0.3.33 work moved *touch* input off this monitor but left focus/pause/back on it.
- Backgrounding an app typically fires focus-loss **and** `onPause` → `pauseLoop()` → `suspend()`, i.e. **two** durable commits of ~140 keys each within a few milliseconds.

**Recommended:** give `suspend()` a non-blocking variant for `ACTION_*` focus loss (`paused = true; releaseControls();` plus `saveAsync()`), keep the durable commit for `onPause`/`onDestroy`, and post that commit to a single-threaded background executor.

### 3.2 [MEDIUM, audio feedback] One 55 ms gate silences unrelated sounds

`Game.sfxPitched()` shares a single `feelSfxT` timer across weapon whooshes (`stepFeel`), footstep sparks, impact hits (`recordImpact`), shield/parry and combo-break cues. Because a whoosh fires the moment a swing starts, the *impact* of that same swing is frequently swallowed by its own whoosh, and two fighters trading blows can silence each other's hit confirms. This is gameplay feedback loss, not just polish.

**Recommended:** separate timers per class (impact / whoosh / movement), or rate-limit per sound id.

### 3.3 [MEDIUM, consistency] Hazards ignore spawn invulnerability

`Fighter.damage()` honours `iframes`, but `Game.checkHazards()` does not: with the default `instantKO` house rule, any overlap with lava/spikes/pit is an immediate `kill()` even during `spawnT`/`iframes`. §2.1 removed the soft-lock that made this fatal; the rule is still inconsistent with every other damage source and worth a decision (either honour `iframes` for hazards, or deliberately keep "hazards always kill" and document it).

### 3.4 [LOW, latent] `nearestEnemy()` fallback returns P1 for fighters 3 and 4

```java
return fighters[me.id == 0 ? 1 : 0];
```

With `activeFighterCount == 3` or `4`, ids 2 and 3 fall back to `fighters[0]` — which can be a *teammate* in `2V2 TEAM` or a dead fighter. It is currently unreachable because `checkPartyRoundEnd()` ends the round as soon as ≤ 1 fighter is alive, but any future mode with staggered respawns would hand P3/P4 a dead or friendly target. Prefer: nearest living non-teammate → nearest living fighter → `null` and let callers handle it.

### 3.5 [LOW, economy] Local 2P and Party matches pay full single-player rewards

`endMatch()` has no mode gate: a `M_LOCAL` win increments `profile.wins`, the win streak, `bestStreak`, XP and coins, and can trip achievements. A player can therefore farm the new `+10/win` streak bonus (capped `+50`), `First Blood`/`Hot Streak` and the coin economy by winning a second-controller match in which P2 stands still. Consider paying 2P-local/party matches with a reduced "friendly" reward and keeping streak/achievements for CPU modes.

### 3.6 [LOW, persistence trap] `Profile.customMapData` duplicates slot 0 and is rewritten during a save

`customMapData` is a second copy of `customMapSlots[0]`, and `writeProfile()` does `customMapSlots[0] = customMapData` **as a side effect of saving**. It is currently consistent (slot switching writes the active slot and only mirrors slot 0), but any future code that touches `customMapSlots[0]` directly will be silently overwritten on the next save. Prefer `getActiveCustomMap()`/`setActiveCustomMap()` only, and delete the field.

### 3.7 [LOW, documentation drift]

- `tools/verify/README.md` said `BugRegressions` was "currently 90 checks"; it was 92 before this pass (**94** now, updated here).
- Per-probe check totals live only in prose. There is no machine-checked inventory, so they drift silently between audits.

### 3.8 [LOW, maintainability]

`Game.java` is 13,577 lines and `stepFight()` still owns per-mode rules (`M_CROWN`, `M_BOMBTAG`, `M_GUNGAME`, `M_KOOUT`, `M_PARTY`, `M_SURVIVAL`, `M_BOSS`) inline with shared combat. The mode state machines are the most defect-prone part of a fighting game (three of the previous audit's high-severity findings were mode-scoring bugs). Extracting one `ModeRules` interface (`onFightTick`, `onFighterDown`, `onTimeout`, `resetRound`) would make each mode independently testable without touching combat.

---

## 4. Performance: where the frame actually goes, and what to do

The only device evidence is v0.3.32 on a HUAWEI ANE-LX1 at 2280×1080: **23.2 loop frames/s**, p50 39.5 ms, p95 61.2 ms, p99 74.4 ms, every interval over budget. That report predates AUTO quality, reduced Surface buffers and lean effects, so the current build is probably better — but nothing measures it. In priority order:

### 4.1 [highest leverage] Give the world a hardware Canvas

`GameView.GameThread` calls `holder.lockCanvas()`, so **every** primitive — gradient sky, backdrop silhouettes, platforms, 11-joint ragdolls, weapons, particles, text — is rasterised by Skia's CPU backend into a full-size ARGB buffer, then copied to the compositor. That is the structural reason a 2280×1080 Canvas game lands at ~23 fps regardless of how many draw calls are shaved.

`SurfaceHolder.lockHardwareCanvas()` (API 23+, min SDK is 24) returns a GPU-backed `Canvas` with the same drawing API. The code already uses only primitives a hardware Canvas supports (rects, round-rects, ovals, lines, paths, text via `drawText(CharSequence,…)`, `LinearGradient` shaders, `save/restore/scale/rotate/translate`). The manifest already sets `android:hardwareAccelerated="true"`.

Practical plan:

1. Try `lockHardwareCanvas()` behind a persisted toggle next to AUTO/HIGH/BALANCED/PERFORMANCE, falling back to `lockCanvas()` on `IllegalStateException`/`UnsupportedOperationException` (OEM risk is real).
2. Validate text metrics (hardware text is hinted differently), `drawPath` with open contours, and the offscreen-blit fallback, which must stay on the software path.
3. Compare the existing `FrameHealth` phases (`lock`, `draw`, `post`) — the phase split already exists, so the win is directly measurable without new instrumentation.

Expected effect: the `draw` phase (currently the dominant term at 1080p) drops from tens of milliseconds to a few, and the CPU stops scaling with pixel count. This is a bigger, cheaper win than any micro-optimisation below, and it does not change gameplay code.

### 4.2 Cache the sky and backdrop instead of re-rasterising them

`drawWorld()` opens with `g.gradient(0, 0, viewW, viewH, …)` — one full-screen linear-gradient fill — then draws a parallax backdrop of 15–40 shapes, every frame, at full render resolution. Those two layers depend only on `(arenaIndex, viewW, viewH, renderScale, lowDetail, scroll)`. Caching them into a `Bitmap` keyed on theme/scale and blitting (re-offsetting for parallax scroll) turns several milliseconds of interpolation into one blit. Cache them only when `feel.tilt` is ~0, or draw 80 px oversized so rotation never exposes an edge.

### 4.3 One avoidable full-screen fill

`renderScene()` starts with `canvas.drawColor(0xFF0B0F17)` and then immediately paints an opaque full-screen gradient on both branches (sky in match, menu gradient in menus). The clear only matters when `feel.tilt` rotates the sky and exposes the corners. Drawing an oversized sky (or clearing only while tilt ≠ 0) removes a full-resolution fill from every frame at `HIGH`/`AUTO` — cheap, safe, measurable.

### 4.4 Per-frame Paint state churn

`Painter.beginFrame()` resets and reconfigures **three** `Paint` objects on every frame (anti-alias, style, stroke cap, anti-alias again, typeface, colour). That was a deliberate fix for state leakage, but it can be made cheaper: keep an explicit "state is dirty" flag and only re-apply the fields a frame actually changed, or snapshot/restore with `Paint` fields the way the code already does for `alphaScale`. Low risk, small win — but it is on the hot path.

### 4.5 The allocation gate has blind spots

`AllocAudit` (16 B/frame) counts `Path`/`RectF`/`Paint`/`LinearGradient` only (§2.4 was one such blind spot; `Typeface` is now cached but still uncounted). Add `Typeface`, `Shader` and `String` counters to the stubs, then keep the same 32/64/128 B budgets.

### 4.6 Persistence work per save is still broad

With §2.3 the allocation churn is gone, but each commit still writes ~140 keys (50 unlock flags + 50 mastery + settings + custom slots) and rewrites the whole `shared_prefs` XML, and a rival reset removes up to 500 keys. `commit()` on the render thread costs real milliseconds on the ANE-LX1's flash.

Suggestions:

- track a `long weaponDirtyMask` (50 bits) and only `put` changed flags/mastery — a normal match touches 1–3 weapons, not 100 keys;
- keep `saveAsync()` for everything routine and reserve `saveDurable()` for purchases/claims/match end/reset;
- for `suspend()` see §3.1 — the durable commit does not belong on the focus-loss path.

### 4.7 Diagnostics perturbs what it measures

The writer flushes after **every** record (`w.flush()` inside the loop, unbuffered `FileOutputStream`), so a recording session adds a syscall per record on a device that is already I/O-bound. Batch flush per N lines or every ~250 ms; the 5-second report cadence does not need per-line durability, and `stop()` already flushes.

---

## 5. Gameplay / design suggestions

1. **Editor spawn safety.** §2.1 guarantees the game cannot stall on a hostile spawn; also warn at authoring time (hazard/saw brush overlapping a spawn or the floor-adjacent corridor).
2. **Sound priority.** Give impacts their own rate-limit bucket (§3.2) and prefer `KO > HIT > PARRY > WHOOSH` when the pool is saturated (`SoundPool` has 8 streams, `priority` is hard-coded to `1` for every play).
3. **Reward policy for same-device play.** Distinguish "friendly" 2P-local/party results from ranked CPU results (§3.5).
4. **Hazard vs. invulnerability rule.** Decide and document (§3.3); the current asymmetry is invisible to players until it kills them on respawn.
5. **Mode extraction.** §3.8 — one interface per mode, tested in isolation; the previous audit's three high-severity bugs were all mode-scoring/attribution bugs.
6. **Keep measuring.** The measurement hook (`Diagnostics` → JSONL → SAF) is good enough to settle the fps question on current builds; the matched `AUTO` vs `PERFORMANCE` soak on the ANE-LX1 (plus one 4P/particle scene) is the single most valuable remaining task, and it should be run **after** §4.1 so the comparison covers the new renderer.

---

## 6. File-by-file changes in this pass

| File | Change |
|---|---|
| `app/src/main/java/com/arena/duelist/Maps.java` | `safeSpawnX()` steps a spawn out of hazards using the real fighter hurtbox; added `spawnInsideHazard()` |
| `app/src/main/java/com/arena/duelist/Diagnostics.java` | dedicated `stateLock`; `stop()`/`start()` join the writer outside the lock; disk work moved out of the lock |
| `app/src/main/java/com/arena/duelist/Profile.java` | cached preference-key tables (no per-save String concatenation) |
| `app/src/main/java/com/arena/duelist/Painter.java` | `Typeface` built once instead of per frame |
| `tools/verify/BugRegressions.java` | `testSpawnIsNeverInsideAHazard()` — 2 checks (92 → 94) |
| `tools/verify/README.md` | `BugRegressions` count corrected to 94 and spawn-safety added to its coverage line |

No gameplay, balance, damage, timing or CPU-decision value was modified. The complete 46-probe battery is green after the changes (`tools/headless/battery`, 2 runs).
