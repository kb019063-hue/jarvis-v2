# Current fidelity and reliability audit

**Reviewed:** 2026-10-26

**Source version:** `0.3.30` (`versionCode 34`)

**Validation:** headless build and battery recorded below; no physical-device test was possible.

## Verdict

Stick Duelist is an original Android stick-fighting game inspired by *Supreme Duelist Stickman*, not a port or exact recreation. It has a full playable game loop and a substantially expanded feature set, but reference-version parity, device feel and device-specific performance are not established. Keep that distinction clear in store/release descriptions.

## Current scope

Counts below are taken from the source, not older implementation notes.

| Area | Current implementation |
|---|---|
| Weapons | 50 authored weapon definitions, each with weapon-specific attacks and a release skill |
| Curated arenas | 36; `Maps.ALL` is the source of truth |
| Custom arenas | 3 persistent editor slots; 12 editor tools; custom geometry is size- and bounds-validated on load |
| Local play | CPU and same-device play, including 1–4-player Party Arena configurations |
| Modes | Quick Fight, Local Duel, Survival, Boss Tournament, CPU/local Football, Party Arena, KOOUT, Crown Rush, Bomb Tag and Arms Race |
| Modifiers / rules | 10 battle modifiers plus separate gravity, instant-KO and energy-shield rules |
| Progression | Coins, XP/ranks, weapon mastery, 12 achievements, Daily Bounty and daily login rewards |
| Online | No network play; this remains a local/offline game |
| Art/audio | Original Canvas rendering and synthesized SoundPool effects, with optional Android TTS announcements |

These counts describe this repository only. They do not claim exact visual, physics, balance or content parity with any particular release of the reference game.

## Audit fixes implemented

The following confirmed issues and recommendations were addressed in the current source:

1. **Daily Bounty lobby-state leakage.** The challenge now snapshots the selected arena, random/custom arena flags, battle modifier and P2 weapon choice. Quit, back/menu, completion and rematch paths restore those choices; restarting preserves the challenge state and BOUNTY opponent label.
2. **Custom-map platform off-by-one.** The editor and serializer/parser now share `Maps.CUSTOM_MAX_PLATFORMS` (17 total, including the guaranteed floor), so a maximum-size arena survives save/load.
3. **Unsafe custom-map geometry.** Deserialization ignores invalid styles/types, non-finite values, out-of-bounds rectangles/points, invalid spans and malformed moving-hazard geometry. Custom data is capped at 8,192 characters. This validation is limited to custom maps; built-in arenas retain their intentional edge/out-of-bounds hazards.
4. **Evasion input reliability.** The lateral threshold is now 0.32 of the stick radius, slight diagonals are accepted, and the release/inter-tap windows are 0.30/0.42 seconds. The how-to-play text explains the re-center gesture. Global cancellation clears combo history so an interrupted flick cannot combine with a fresh one.
5. **Tesla Arc shield statistics.** The chain-hit path records whether the target was shielded before `Fighter.damage()` mutates or breaks the shield.
6. **Display power and idle rendering.** Keep-awake is requested only during active play and is cleared on pause/background/destruction. Rendering uses precise 60 Hz active / 30 Hz idle targets; simulation remains fixed-step.
7. **Catch-up spiral risk.** The render loop clamps elapsed time to 100 ms, caps catch-up at seven fixed steps and discards only overdue whole ticks while preserving the fractional remainder.
8. **SoundPool startup race.** SFX play only after the current pool reports a successful asynchronous sample load. Failed or stale pool callbacks cannot mark a sample playable; audio failures are logged instead of silently swallowing all throwables.
9. **TTS readiness and diagnostics.** Initialization status and language availability are checked. US English falls back to the device locale; TTS remains disabled if neither is supported. Lifecycle and service failures use narrow runtime catches with logs.
10. **Regression protection.** Headless regressions cover bounty restart/restore, maximum map round-trip and invalid geometry, successful double-flick and held-nudge evades plus cancellation, Tesla shield-break bookkeeping, keep-awake/frame pacing, SoundPool async loads and TTS language fallback.
11. **Jump feel and input reliability.** Replaced the fixed-height, long-float jump with tap-short/hold-full height control, faster falling, `0.12 s` landing buffer and ledge grace, a friendlier diagonal stick threshold, plus takeoff dust/audio. Jump-pad boosts remain independent of jump-cut input.

## Verification performed

On 2026-10-26:

- `tools/headless/build.sh` — passed. This compiles the Android stubs, checks game sources against API 29 `android.jar`, builds the game and probes, and typechecks Robolectric source tests.
- `tools/headless/probe BugRegressions` — **90 checks, 0 failures**.
- `tools/headless/probe JumpFeel` — **14 checks, 0 failures**; measured a human tap-hop at `62 px / 0.52 s` and held jump at `171 px / 0.88 s`.
- `tools/headless/battery` — all **28 probes green**. Key results: JUnitSuite 146/0; ModeAudit 59/0; LayoutAudit 120/0; InputAudit 26/0; JumpFeel 14/0; Fuzz 57,600 frames/0 failures; Sweep 1,080 matches/0 stalls; Draw 2/0; Soak 6/0.
- The test suite contains **146 authored Robolectric test methods across three source suites**; the headless build typechecks these sources and the harness executes their assertions against stubs, but the Robolectric runtime itself was not run.

The Android Gradle build, Robolectric runtime, APK installation, OEM audio/TTS, real multi-touch and sustained device frame pacing were not exercised here. Headless success is useful regression evidence, not proof of device compatibility or a bug-free release.

## Remaining limitations

- No side-by-side validation against a named current reference-game version.
- No physical-device usability/performance validation, especially for multi-touch, thermal throttling, audio latency and lifecycle interruptions.
- No online multiplayer or cross-device play.
- The curated roster is smaller than community-reported reference totals; those totals vary by game version and source.
- Weapon balance and CPU difficulty still need player testing in addition to deterministic probes.

For historical implementation details, see the dated `docs/IMPLEMENTATION-0.3.*.md` reports. Their counts describe those historical snapshots and should not be used as current repository totals.
