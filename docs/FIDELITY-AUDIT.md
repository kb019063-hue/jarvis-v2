# Current fidelity, bug and performance audit

**Reviewed:** 2026-10-30

**Source:** `0.4.7` (`versionCode 45`)

**Scope:** production Android/game code, persistence, diagnostics, audio, rendering, controls, gameplay state machines, headless tooling, CI/signing scripts, tests and existing device evidence.

## Executive verdict

Stick Duelist has a complete, unusually well-defended local game loop. The deterministic evidence is strong: all 46 headless probes are green, 57,600 fuzz frames completed without a failure, 2,160 aggregate sweep/stall matches completed without a stall, the 194-test headless mirror passed, and signing self-tests passed all positive and negative cases.

No release-blocking crash, progression loss, match stall or dominant balance regression was reproduced. The audit did find and fix concrete diagnostics, persistence, test-reliability, repository and bootstrap problems. The largest remaining release risk is physical-device performance: the only recorded soak is from v0.3.32 and measured about 23.2 loop frames/s on a HUAWEI ANE-LX1. Versions 0.3.33–0.4.6 contain substantial rendering and gameplay changes but have no comparable recorded soak.

This remains an original offline game inspired by *Supreme Duelist Stickman*, not a port or proof of exact parity with any named reference release.

## Current implementation

| Area | Current source |
|---|---|
| Weapons | 50 authored definitions and skills |
| Arenas | 36 curated stages; 3 persistent custom slots and 12 editor tools |
| Modes | Quick, Local, Survival, Boss, CPU/local Football, Party, KOOUT, Crown Rush, Bomb Tag and Arms Race |
| Local players | 1–4 depending on mode; no network play |
| Progression | Coins, XP/ranks, mastery, 12 achievements, daily login and Daily Bounty |
| Rendering | Software Canvas/Surface path, direct reduced Surface buffers where available, bitmap fallback, AUTO/HIGH/BALANCED/PERFORMANCE quality |
| Tests | 198 authored Robolectric methods in 7 suites; 194 run in the headless mirror; 54 top-level probe sources, 46 in the battery |

## Findings fixed by this audit

| Severity | Finding | Resolution |
|---|---|---|
| High (opt-in diagnostics) | Report filenames had only second precision. Stopping and restarting within one second reopened the same path with truncation, destroying the previous soak. | Filenames now include milliseconds and use a collision-safe numeric suffix. `DiagnosticsAudit` rapidly restarts a session and proves both files remain complete. |
| High (failure containment) | Diagnostics used an unbounded queue. If the writer exited on an I/O error, `recording` stayed true and producers could enqueue for the rest of a long soak, growing memory without a consumer. | The queue is bounded at 256 records, overflow is counted, writer failure disables recording and clears pending records, and a stuck old writer cannot consume a later session. The UI now reports start failure instead of always claiming success. |
| Medium (editor latency) | Every successful custom-map brush tap serialized the map and synchronously committed the entire profile to flash on the game thread. | Brush edits are coalesced for 1.25 seconds and flushed immediately on editor close, slot change, play, back, quit or lifecycle suspension. This keeps durability at meaningful boundaries while avoiding a commit for each tap. |
| Low (progression accounting) | `customMapsSaved` counted every mutation, not saved maps, making the statistic meaningless. | It now records the one-time saved-map milestone used by the Architect achievement. A regression assertion covers repeated edits. |
| Medium (purchase latency) | Buying a weapon committed once in `Profile.buy()`, then committed the full profile again after assigning the starter weapon. | The game now mutates purchase state without an intermediate save and durably commits purchase plus equip state once. The public `Profile.buy()` contract remains durable for other callers. |
| Medium (test reliability) | The broad `Harness` used unseeded gameplay RNG. One battery run failed, but the harness passed the immediate rerun and 130 isolated reruns, leaving no reproducible assertion. The battery also discarded detailed failing output. | Harness is now deterministically seeded; varied-seed coverage remains in Fuzz/Sweep. On failure, the battery prints the complete probe output. |
| Medium (build reproducibility) | Headless bootstrap fetched latest PyPI/npm/GitHub content, so an unchanged checkout could compile against different or compromised artifacts later. | JDK package and npm package versions are pinned; the Android platform is fetched from a fixed commit; `tools.jar` and `android.jar` are SHA-256 verified, including cached copies. A clean bootstrap was exercised successfully. |
| Low (repository hygiene) | Root file `2091997` was byte-identical to the named HUAWEI JSONL report and had no useful extension or label. | The duplicate was removed; `docs/device-reports/ANE-LX1-20261026-2324.jsonl` remains the source of truth. |
| Low (documentation drift) | Current docs still reported v0.4.0, 41–44 probes, 153–160 tests and old build-stage counts. | Current audit, README and headless/verification counts were updated to v0.4.6 and the measured results below. Historical implementation notes remain intentionally historical. |

## Follow-up status of previously open findings

### High — current device performance is unmeasured (external validation still open)

The only committed device report is v0.3.32 on a HUAWEI ANE-LX1 at 2280×1080:

- 23.2 effective loop frames/s over 13 minutes 48 seconds;
- median p50 39.5 ms, p95 61.2 ms and p99 74.4 ms;
- every recorded loop interval exceeded the 16.67 ms budget;
- no long GC event was recorded.

That report combines simulation, Canvas raster work, Surface buffer waits and posting; it cannot identify one bottleneck. AUTO quality, reduced Surface buffers, lean effects, expanded arenas, character motion and later combat feel all shipped afterward. A subjective report that AUTO feels smoother is useful but is not a replacement for current telemetry.

**Follow-up:** the code-side evidence gap is now instrumented: every report includes simulation/input, `lockCanvas`, Canvas draw, `unlockCanvasAndPost` and residual averages/maxima. The protocol now requests matched AUTO and PERFORMANCE sessions plus one 4P/particle-heavy scene. No physical phone is attached to this environment, so the HUAWEI run itself remains an explicit external release gate; no improved FPS is claimed.

### High — the API-24 minimum was not gated (fixed in follow-up)

CI now runs `lintDebug` in the required Gradle job with `minSdk 24` and `abortOnError`, so unguarded `NewApi` errors fail the APK-producing job. The API-28 in-place-update emulator remains as a separate runtime check; an API-24 emulator is still optional rather than being misrepresented as executed.

### Medium — projectile event ordering was not fully temporal (fixed in follow-up)

Projectile segments now select one earliest swept event across platforms, portals, bumpers, barrels, fighter bodies and eligible blade deflections. Barrel and fighter scans choose minimum time of impact rather than array order; a blade wins a geometric tie with its defender but cannot reach through an earlier wall. Piercing and outward tethered projectiles resume from first contact on the next tick instead of restoring the skipped segment endpoint. Robolectric/headless-mirror regressions cover reversed near/far barrel array order and wall-before-body/body-before-wall geometry. Barrel melee also uses per-fighter swing serials, eliminating reusable-tag suppression/repeat behavior while attacks overlap.

### Medium — startup sound synthesis ran synchronously (fixed in follow-up)

The seven deterministic WAVs are now packaged in `res/raw`. `SoundFx.init()` only starts asynchronous SoundPool resource loads; it no longer synthesizes, opens cache files, calls `fsync` or renames files. The headless SoundPool regression asserts that startup never requests the cache directory while preserving asynchronous load-success/failure gating. Physical cold-start latency remains part of the external Android 9 check.

### Medium — synchronous profile commits remained broad (fixed in follow-up)

`Profile` now exposes explicit `saveAsync()` and `saveDurable()` policies. Cosmetic/settings/equip changes, editor debounce flushes and active Survival/Boss coin awards use `apply()`; purchases, claims, completed match rewards, slot switches, reset, suspension and explicit exits retain one ordered durable commit. Every durable write emits `profile_commit_ms_<n>` (and failure if applicable) into an active diagnostics recording, and headless persistence checks prove routine saves do not increment the synchronous commit count.

### Medium — strongest headless gates were not in CI (fixed in follow-up)

The APK job now bootstraps the pinned headless toolchain and runs the complete 46-probe battery before signing/Gradle work, then runs `lintDebug` with assembly and Robolectric. Sweep, fuzz, balance, stall, API-lint, signing and Android-update failures therefore block the same required job.

### Low — GitHub Actions runtime deprecation (fixed in follow-up)

Checkout v5, setup-java v5, setup-gradle v5, upload-artifact v6 and android-emulator-runner v2 now resolve to Node-24-compatible implementations. Every action reference is pinned to the reviewed full commit SHA, with the major version retained in a comment for maintenance.

### Low — architecture limits future optimization (contention fixed; size remains)

UI pointer callbacks now write to a bounded, allocation-free queue with its own short critical section. The game loop drains it before simulation, so rendering remains single-thread-authoritative but a slow synchronized draw cannot block the UI touch callback. Queue overflow safely collapses to cancel rather than leaving a stuck control, and a concurrency regression holds the `Game` monitor while proving touch returns promptly. Phase telemetry now measures the evidence needed for further extraction. `Game.java` remains large; splitting it without profiling remains intentionally out of scope.

## Verification performed

On 2026-10-30:

- `tools/headless/bootstrap.sh` — existing-cache and clean-toolchain runs passed with pinned artifacts and matching SHA-256 values.
- `tools/headless/build.sh` — passed: `STUBS=38`, `ANDROID_API_CHECK=29`, `GAME=60`, `HARNESS=117`, `TESTCHECK=17`.
- `tools/headless/battery` — all **46 probes green** in about 98 seconds.
- Initial audit baseline `JUnitSuite` — **175 checks, 0 failures**; see the follow-up result below for the current count.
- `DiagnosticsAudit` — **22 checks, 0 failures**, including bounded queue and rapid-restart preservation.
- `AllocAudit` — **5 checks, 0 failures**, approximately 16 B/frame in its JVM title, duel, 4P, character and active-FX scenarios.
- `Fuzz` — **57,600 frames, 0 failures**.
- `Sweep` — **1,080 matches, 0 stalls**; `Stall` separately completed **1,080/1,080** without a stall.
- `Balance` — fair-TTK spread **4.8–9.0 seconds = 1.9×**.
- `tools/test-signing/self-test.sh` — all **8** package/version/certificate/v2-signature positive and negative cases passed.
- The previously intermittent Harness signal did not recur in the deterministic final battery. Before seeding, it had passed 130 isolated reruns after the original one-off failure.

The full Android Gradle build and Robolectric runtime were not rerun locally because this checkout has no Gradle wrapper/toolchain. Pull-request run `41027341295` subsequently passed compilation/tests, successive signed-APK verification and the Android 9 in-place-update check in 5 minutes 12 seconds.

### Follow-up remediation verification

After the fixes above, projectile-clash work, and the contextual weapon-property follow-up, `tools/headless/build.sh` passed with `STUBS=39`, `ANDROID_API_CHECK=29`, `GAME=62`, `HARNESS=118`, `TESTCHECK=17`. The complete 46-probe battery was green in about 77 seconds: `JUnitSuite` ran **194/194**, `BugRegressions` **92/92**, `Persist` **38/38**, `Fuzz` **57,600/0**, and Sweep/Stall remained **1,080/0** each. The property regressions separately verify acid's non-lethal corrosion and reduced poise recovery, shield containment and durability loss, acid/cryo/Paint differentiation, Elixir cleansing, attached standing/ragdoll rendering, plasma cuts, Volt arcs, Void residue, sonic resonance and explosive soot. They also prove that active parries, passive steel clangs and property-bearing blade clashes keep reactions off the fighter body, while nearby splash victims, later reflected body hits and delayed batted explosions still resolve normally. Android Gradle, `lintDebug`, APK signing and the API-28 update emulator are required in CI and are recorded by the follow-up GitHub Actions run rather than claimed from this local sandbox. No current physical-device session was run.

## Gameplay and performance conclusion

Automated gameplay health is strong: every curated arena resolves, all mode state machines terminate, football and clocks end, seeded CPU sweeps do not stall, input fuzz stays valid, measured weapon TTK remains bounded, and projectile contact ordering now has dedicated regressions. The audit still does not justify claiming perfect balance, reference parity or 60 fps on phones. The remaining highest-value step is matched physical-device measurement, not adding more effects or content.

Historical `IMPLEMENTATION-*` and `BUG-HUNT-CURRENT.md` files describe their dated source snapshots and should not be read as current counts.
