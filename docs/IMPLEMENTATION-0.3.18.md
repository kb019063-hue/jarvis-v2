> **Historical note (v0.3.31):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.31.md`. Do not use the numbers below as current totals.

# Implementation Notes — v0.3.18 (`versionCode 22`)

## Summary

Phase 9 delivers two major *Supreme Duelist Stickman* fidelity milestones while maintaining zero-allocation rendering (`0.00 objects/frame`) and passing all 27 headless probes + 118 JUnit tests:

1. **In-Game Custom Map Editor & Persistent Custom Stage (`Maps.java`, `Game.java`, `Profile.java`)**
   - Added per-instance `customArena` (`2200×1000` world with an immutable spawn-safe base floor `platforms.get(0)` at `x = 200..2000, y = 820`) plus `Maps.serializeCustom` / `Maps.deserializeCustom` (`SharedPreferences` key `customMapData`).
   - Added 6 switchable stage themes (`DUSK`, `NEON`, `INFERNO`, `GLACIER`, `CYBER`, `VOID`) via `Maps.applyTheme`.
   - Added a full interactive **Map Editor** accessible from `ALL MAPS` (`[MAP EDITOR]`):
     - Top toolbar: `[<THEME>]`, `[CLEAR]`, `[DONE]`, and `[PLAY!]` (launches immediately into a live match on your custom stage).
     - Proportional `20px` grid-snapped stage canvas showing `1P` / `2P` spawn pins and live stage geometry.
     - 7-brush bottom palette: `LEDGE` (one-way platform), `BLOCK` (solid wall/pillar), `PAD` (kinetic Jump Pad), `BARREL` (destructible Fusion Barrel), `LAVA`, `SPIKES`, and `ERASE` (erases nearest placed element while keeping base floor index `0` protected).
   - Added `[CUSTOM]` quick-select chips in both the Pre-Match Lobby (`[? RND] [CUSTOM] [MAPS]`) and the `ALL MAPS` screen (`[CUSTOM] [MAP EDITOR]`).

2. **Player Progression: XP/Levels, Rank Titles, Achievements & Daily Login Chest (`Profile.java`, `Game.java`)**
   - Added persistent player `xp` (`XP_PER_LEVEL = 120`), `level()`, `levelProgress()`, and 7 ascending `rankTitle(level)` tiers (`ROOKIE`, `BRAWLER`, `WARRIOR`, `CHAMPION`, `MASTER`, `GRANDMASTER`, `SUPREME DUELIST`).
   - Match completion awards XP (`+48..76` duel win with combo bonus, `+85` Boss Tournament clear, `+20` duel loss, `+16 + 12*(wave-1)` Survival run) and displays the live `Lv.<N> <Rank> · +<XP>` progress bar + `LEVEL UP!` banner on the Match Result card without altering deterministic match coin payouts.
   - Added 8 persistent Achievements (`First Blood`, `Hot Streak`, `Guard Breaker`, `Combo Artist`, `Wave Survivor`, `Boss Slayer`, `Arms Collector`, `Architect`) with explicit `CLAIM` coin bounties (`+80` to `+250` coins).
   - Added a 7-day escalating **Daily Login Chest** (`+105` coins on Day 1 up to `+255` coins on Day 7) inside the new **Trophies & Daily** modal (`ICON_TROPHY` button with live claimable-bounty notification badge on the Title Screen).

## Verification

- `tools/headless/build.sh` — clean compile against `android.jar` API 29 (`STUBS=32`, `GAME=32`, `HARNESS=69`, `TESTCHECK=7`).
- `tools/headless/battery` — **27/27 probes green**:
  - `JUnitSuite`: `118 checks, 0 failures`
  - `LayoutAudit`: `120 checks, 0 failures` (plus responsive `720×720`, `1280×720`, `1920×1080` hitbox audits on both `Trophies` modal and `Map Editor`)
  - `MenuGraph`: `0 failures`
  - `Draw`: `0.00 objects/frame`
  - `Persist`: `32 checks, 0 failures`
  - `PickerFlow`: `88 checks, 0 failures`
  - `Sweep` / `Stall`: `360 matches, 0 stalls, 0 cpuSelfDeaths`
  - `Fuzz`: `57,600 frames, 0 failures`
