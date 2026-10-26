# Current Bug Hunt & Performance Audit — v0.3.30

**Date:** 2026-10-26 · **Baseline:** `3c4296c` (`arena/470e8a41-jarvis-v2`) · **Scope:** correctness, gameplay fairness, input, lifecycle, persistence, frame performance, validation coverage and maintainability.

This is a fresh audit, not a replay of [`BUG-HUNT-0.3.30.md`](BUG-HUNT-0.3.30.md). Several findings in that older report have already been fixed; two of its high-severity findings were only partially fixed and are completed here.

> **Verdict:** The game is stable under the headless battery, but two objective-mode scoring defects were still exploitable, three JUnit tests were intermittently red because they used unseeded randomness, and the render path still allocates roughly **0.6–1.5 KB of short-lived text objects per frame**. The confirmed defects and low-risk performance issues below are fixed; the remaining items are prioritized recommendations. No NaN, unbounded-list, crash or data-loss defect was observed at battery volume.

---

## 1. Validation performed

| Command | Result after fixes |
|---|---|
| `tools/headless/bootstrap.sh && tools/headless/build.sh` | `STUBS=32 ANDROID_API_CHECK=29 GAME=43 HARNESS=89 TESTCHECK=7` |
| `tools/headless/battery` | **31/31 probes green** |
| `tools/headless/probe JUnitSuite` repeated 60× | **0 failures / 60 runs** (baseline had intermittent failures) |
| `tools/headless/probe Draw` | 0 `Path`/`RectF`/`Paint`/`LinearGradient` allocations per frame |
| `tools/headless/probe Balance` | fair-TTK `4.7s .. 8.8s = 1.9x` (unchanged) |
| `tools/headless/probe Sweep` | 1080 matches, 0 stalls, 0 CPU self-deaths |
| `tools/headless/probe ModeSweep` | 45 checks over 5 newer modes × 3 seeds, all clean |
| `tools/headless/probe CpuHazardAudit 500` | 500 deterministic seeds, 0 CPU opening self-deaths |
| `tools/headless/probe GameplayRegressions` | 8 focused checks, 0 failures |
| `tools/headless/probe AllocAudit` | title `~640 B/frame`, duel HUD `~0.56–0.73 KB/frame`, 4P HUD `~1.4–1.5 KB/frame` |
| JFR `ObjectAllocationSample` | `String`/`StringBuilder` at `drawTitle`, `drawRankPill`, `drawHud`, `clockText`, `drawHealth`, `drawPartyHealth`, `drawStick` |

New or expanded headless coverage: `GameplayRegressions`, `CpuHazardAudit`, `ModeSweep`, and the diagnostic `AllocAudit`. `GameplayRegressions`, `CpuHazardAudit 200`, and `ModeSweep` are wired into `tools/headless/battery`.

---

## 2. Confirmed defects — fixed

### 2.1 [HIGH] Crown Rush carrier death kept banked objective time

**Evidence (before fix):** a focused probe set `crownHold[0] = 11.9s`, killed the carrier and ticked three frames. Result: `after=11.9s`, `carrier=-1`. The crown dropped, but the holder kept all progress. A player could hold for 11.9s, die, respawn, reclaim the crown and win 0.1s later.

The previous partial fix zeroed `crownHold` only inside `checkHazards()`'s *gradual* damage branch. It did not cover `instantKO` hazard deaths, pit deaths, projectile kills, melee kills, barrels, lasers or saws.

**Fix:** `Game.updateCrownRush()` now forfeits `crownHold[i]` on **every** carrier death before dropping the crown; the one-path special case in `checkHazards()` was removed. The documented `+2.5s` rival K.O. bonus is preserved. `GameplayRegressions` asserts `after=0.0s`, rival `2.5s`, crown dropped.

**Residual design note:** the `+2.5s` bonus is still awarded for any non-carrier death. In a collusive 2P local match, repeated deliberate deaths can feed the rival bonus. If that matters, attribute the kill to an opponent and suppress the bonus for self-inflicted environmental deaths.

---

### 2.2 [HIGH] Arms Race timeout used dead code and almost always drew

**Evidence:** `onRoundTimeout()` contained `float dmgB = 0f` and an empty `if (scoreA != scoreB) { /* comment only */ }` block. The live score was `tier + health * 0.01`, but the draw threshold was also `0.01`: any equal-tier game with less than a full-health difference was a draw. The comment claimed “highest damage dealt wins”, but no damage comparison executed.

**Fix:**

- Added `matchDamageTaken`, incremented in `recordCombatHit()` for damage dealt to P1.
- Arms Race timeout now resolves in this order: **higher tier → higher total damage dealt → higher remaining health → draw**.
- Removed the unreachable scoring block.
- `GameplayRegressions` proves equal tiers with `20 vs 5` damage no longer draws, and higher tier outranks raw damage.

---

### 2.3 [MEDIUM] Three JUnit tests were flaky because they used unseeded randomness

Baseline `tools/headless/battery` intermittently reported `JUnitSuite checks=146 failures=1`. Repeated isolated runs exposed three distinct failures:

| Test | Root cause | Fix |
|---|---|---|
| `SmokeTest.poiseBreaksAfterFourJabs` | After a jab, the CPU can win its random Burst Escape roll; `tryBurst()` subtracts 10 poise and breaks the expected `i * perHit` progression. | Put the target under neutral human control and seed the game in this poise unit test. |
| `SmokeTest.cpuDoesNotSuicideInAnyHazardArenaOpening` | Unseeded CPU skill/evade/burst rolls can rarely put it into a hazard; observed once on Sky Gale at `(150.8, 855.3)`. | Seed each arena deterministically; add `CpuHazardAudit` to sweep 500 seeds in diagnostics and 200 in CI. |
| `SmokeTest.radioactiveAndRandomGravityModifiersTransformCombatPhysics` | Six consecutive “normal gravity” rolls have probability `(1/3)^6 ≈ 0.14%`, enough to fail long CI histories. | Seed the Random Gravity scenario with a sequence proven to produce a shifted cycle. |

After the changes, **60 consecutive `JUnitSuite` runs were clean**. `CpuHazardAudit 500` also found no deterministic self-death, so the seeded test does not appear to be hiding a reproducible AI navigation bug.

---

### 2.4 [MEDIUM] Render thread busy-looped when a frame was over budget

`GameView.GameThread` slept only when `sleepNs > 0`. When `tick + draw + unlockCanvasAndPost` exceeded the 60/30 Hz interval, it immediately restarted `lockCanvas()` with no yield, pegging a core and delaying UI-thread pointer delivery (which needs the same `Game` monitor).

**Fix:** call `Thread.yield()` in the over-budget branch. This is a scheduling hint, not a frame cap, so it does not alter simulation timing.

---

### 2.5 [MEDIUM] Confetti burst was O(n²) eviction plus 120 temporary arrays

`Particles.confetti()` adds 120 particles. `make()` used `ArrayList.remove(0)` at the 384-particle cap, shifting up to ~384 references per insertion (≈46k copies for one burst). `Painter.hsv()` also allocated `new float[]{h,s,v}` for every confetti piece.

**Fix:**

- `Particles.make()` now evicts round-robin with an O(1) tail swap; expired particles were already swap-removed, so true FIFO order was never guaranteed.
- `Painter.hsv()` performs the Android HSV sector conversion directly with no temporary array.
- `Particles` uses named `MAX_PARTICLES`/`MAX_POOL` constants and resets the eviction cursor on `clear()`.

---

### 2.6 [MEDIUM] Match results wrote the entire profile three times synchronously

`endMatch()`/`endDraw()` called `profile.addXp()`, `profile.addCoins()` and then `profile.save()`. Each method ends in `SharedPreferences.Editor.commit()`, so one result screen performed three full durable writes on the render thread.

**Fix:** added `Profile.grantMatchRewards(xp, coins)`, which updates XP, coins, achievements, records and level-up state in memory and calls `save()` once. `MemoryPrefs.COMMIT_COUNT` plus `GameplayRegressions` prove both victory and draw now produce exactly one commit.

---

### 2.7 [LOW] Validation gaps for newer modes and AI hazard openings

`Soak` covered only modes 0–5 (quick/local/survival/boss/football CPU/local). `Fuzz` checked only fighters 0/1 with one pointer. The new `ModeSweep` adds seeded long-run termination, finiteness and bounded-list checks for Party, KOOUT, Crown Rush, Bomb Tag and Arms Race. `CpuHazardAudit` adds deterministic CPU safety coverage over all hazard arenas. Both are green and included in the battery.

---

## 3. Confirmed issues — not fixed, recommended next

### 3.1 [MEDIUM] HUD/menu text still allocates every frame

`Draw` reports zero because it instruments only graphics objects. `AllocAudit` and JFR show `String`/`StringBuilder` churn from `Game.clockText()`, `ammoLabel()`, `drawHealth()`, `drawPartyHealth()`, `drawStick()`, `drawRankPill()` and `drawTitle()`. Measured on the headless JVM: about **640 B/frame on title**, **0.56–0.73 KB/frame in a duel**, and **1.4–1.5 KB/frame with 4 fighters**. At 60 Hz that is roughly 34–90 KB/s of short-lived objects; ART’s GC behavior will differ, but the allocation sites are real.

**Recommendation:** cache labels by their primitive inputs (`clock second`, `ammo`, `reloadT`, `round`, `wave`, `score`, `combo`, etc.) or render numbers through reusable `char[]` buffers with `Canvas.drawText(char[], …)`. Add a `Draw`-adjacent allocation-budget probe using `ThreadMXBean.getCurrentThreadAllocatedBytes()` so CI catches regressions that `Path`/`Paint` counters cannot see.

### 3.2 [MEDIUM] Control Configuration B is silently ignored in 3P/4P Party

`layoutControls()` disables every `ActionBtn` when `mode == M_PARTY && partyHumans >= 3`; `readControls()` also passes `null` action buttons for fighters 2/3. Those players therefore fall back to Config A classic one-stick auto-attack, even when Settings says “Buttons Only” and claims moving/releasing the joystick never attacks or fires a skill.

**Recommendation:** either add compact per-corner action clusters for 3–4 local players, or make the Settings text and lobby explicitly state that Config B applies only to 1P/2P layouts. A headless multi-pointer control probe should exercise all four sticks plus buttons.

### 3.3 [LOW] “Once-per-round” Burst Escape resets on every mid-round respawn

`Fighter.reset()` sets `burstReady = true`. `updateCrownRush()` and `updateGunGame()` call `reset()` on each respawn, so the breaker is once-per-life in those modes, not once-per-round. This is a fairness drift, not a crash.

**Recommendation:** preserve `burstReady` across same-round respawns and grant it explicitly on `resetMatch()`/`nextRound()`, or rename the mechanic to “once per life”.

### 3.4 [LOW] Fuzz does not exercise true multi-touch or all four fighters

`Fuzz` uses one pointer ID and checks only `debugFighter(0..1)`. It cannot catch pointer-ID collisions, stale `ACTION_CANCEL` state, or NaN in fighters 2/3.

**Recommendation:** extend Fuzz to 4 simultaneous pointer IDs, random `pointerCancel()`, random `resize()` during active play, and invariants over `debugActiveFighterCount()`.

### 3.5 [LOW] Persisted enum-like integers are not bounds-checked on load

`Profile` clamps `backGear`, `p2BackGear`, `controlConfig`, `customMapSlot` and `starter`, but not `difficulty`, `hairStyle` or `p2HairStyle`. A corrupt or hand-edited preference can produce a negative `DIFF_NAMES[profile.difficulty]` access after `A_DIFF`. Normal app flows are safe because UI clamps display indices and gameplay clamps difficulty.

**Recommendation:** validate all persisted ordinal fields in the `Profile` constructor.

### 3.6 [LOW] Documentation drift remains in historical files

`README.md` correctly says `4.7s .. 8.8s = 1.9x`. This working tree also refreshed `prompt.md` to `v0.3.30 / versionCode 34 / 1.9x`, updated `docs/HEADLESS.md` to the current 39-probe toolchain and 31-probe battery, and added this audit to the README. Older `IMPLEMENTATION-*` notes still contain superseded balance numbers, and `BUG-HUNT-0.3.30.md` predates the current fixes.

**Recommendation:** add a “historical” banner to old implementation notes and make `README` the single source for current version/balance claims.

### 3.7 [INFO] Device-level performance and fidelity remain unvalidated

The headless harness proves logic and Canvas call sequences, not GPU raster cost, real frame pacing, audio latency, TTS engine behavior, OEM SurfaceView quirks, thermal throttling, or real multi-touch. `AllocAudit` runs on JDK 25 stubs, not ART.

**Recommendation:** run a 30-minute on-device soak with Perfetto/`FrameMetricsAggregator`, 4P Party + maximum FX + hazard-heavy arenas, and log p50/p95/p99 frame time, GC pauses, dropped frames and battery/thermal state. Include TTS/SoundPool checks on at least two OEMs.

---

## 4. Prior audit claims that are now stale

Do **not** re-report these from `BUG-HUNT-0.3.30.md` without rechecking current source:

- Balance `4.5..15.0 = 3.4x` → current `Balance` is `4.7..8.8 = 1.9x`, matching README.
- IMPOSSIBLE CPU poise/damage armor extreme stacking → poise is decoupled in `Fighter.damage()` and damage armor is `0.52` rather than `0.36`.
- Bomb Tag `1.18x` carrier haste → now `1.10x`.
- Fixed-stick re-anchor bug → `grabFixed()` resets `baseX/baseY` to `homeX/homeY`.
- `pointerCancel()` clears CPU skill buffers → now human-owned controls only.
- Ragdoll quiet detection Manhattan distance → now Euclidean.
- `Profile.save()` uses async `apply()` and can lose purchases → now `commit()`.
- `SoundFx` writes WAV directly without temp file → now writes `.tmp` then renames.
- Crown Rush and Arms Race timeout issues were **partially** addressed before this audit; the complete fixes are described in §2.1–2.2.

---

## 5. Prioritized roadmap

1. **Frame-time budget on a real device** for 4P Party + max FX; use the result to decide how aggressively to cache HUD strings.
2. **Cache dynamic HUD/menu text** and add an allocation-budget regression probe.
3. **Resolve Config B for 3–4P** or document the limitation clearly.
4. **Preserve Burst Escape state across mid-round respawns** in Crown Rush and Arms Race.
5. **Extend Fuzz to four pointers/fighters** and add `pointerCancel`/resize chaos.
6. **Clamp all preference ordinals** and add a corrupt-prefs unit test.
7. **Refresh `prompt.md` and historical implementation notes**; keep older audit docs explicitly marked as historical.
8. **Add K.O. attribution** for Crown Rush’s `+2.5s` bonus if collusive local suicide farming is a concern.

---

*All numbers in this report come from the repository’s headless probes or direct source inspection on 2026-10-26. Device measurements remain an open validation task.*
