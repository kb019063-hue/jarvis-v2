# prompt.md — standing brief for AI agents working on Stick Duelist

You are continuing a long-running recreation of **Supreme Duelist Stickman**
(`com.Neurononfire.SupremeDuelist`, Neron's Brother). Read this before touching
anything. It is the accumulated judgement of the previous sessions, including the
mistakes; ignoring it means re-paying for them.

---

## 1. What this project is

An Android game written from scratch in plain Java + Canvas (no engine, no game
framework), with the original as the fidelity target: selectable Control
Configurations (`CONFIG B` default: 1P-combat-only Attack & Special Skills on
zero-text Hand/Target + bespoke Weapon Emblem buttons while the joystick strictly
moves/jumps/shields/evades; football and every local multiplayer mode always use
`CONFIG A` classic one-stick attack & release-skill), ragdoll knockouts, coins and
weapon unlocks (plus a developer
4-digit unlock code `7777` in `SETTINGS` -> `ENTER CODE` to unlock all 50
weapons for testing), the arena and mode structure, the menu. Current release is
**0.3.32**, `versionCode 36` (bump `versionCode` and `versionName` on every round of changes).
17 source files in `app/src/main/java/com/arena/duelist`.

Shipped so far: 50 weapons (crowned by Tesla Cannon & Vortex Blade, `Balance`
fair-TTK spread `4.7s .. 8.8s = 1.9x`) + Per-Weapon Mastery Ranks (`Bronze`/`Silver`/`Gold` +
Gold weapon-tip glints) + Quick Double-Move Joystick Evasion Techniques (Ground
Phantom Roll, Guard-Cancel Vault Roll, and Aerial Phantom Air-Dash via
held-thumb double-nudge or lift-and-flick double-tap, cyan ghost afterimages,
Perfect Dodge `+25%` Counter-Strike Surge & skill cooldown refund, plus CPU
tactical evasion) + overhauled Special Skill engine (guard-release
protection + guard-counter flicks, `90 ms` thumb peel-off stabilization, `0.22 s`
near-ready/mantle skill input buffer, cliff-edge dash safety brake, hit-stop
lunge anchoring, startup poise armor, active clash/parry/headshot cooldown
momentum, ranged reload synergy, armed gold joystick aim vector, and 6 new
skill-showcase weapons: Cyber Tonfa, Alchemist Flask, Thunder Bell, Rocket
Launcher, Plasma Whip, and Astral Staff alongside Engi Wrench, Pyro Torch,
Chakram Rings, Ninja Scroll, Spell Grimoire, Plasma Glaive, Nunchucks, Yo-Yo,
Paint Brush, Chainsaw, Sniper Rifle, Titan Gauntlet, Laser Gun, Flail, Razor
Cards, War Pickaxe, Battle Parasol, Void Scepter, Hover Boots, Giant Shuriken,
Crossbow, Battle Guitar, Trident, and Portal Gun), `Arms Race` (`ARMS`) 6-Tier Gun-Game
Mode (continuous `1.05s` respawns climbing 6 seeded weapon categories per K.O.
to `+14%`-haste Golden Fists, 1P vs CPU or 2P Local), `Bomb Tag` (`TAG`)
Hot-Potato Mode (`10.0s` sizzling fuse, `+18%` carrier speed haste, pass on
melee/projectile hit or close-body tag with `>= 2.2s` fuse floor, 1P vs CPU or
2P Local), `Crown Rush` (`CROWN`) Objective Mode (claim & hold the gleaming
Golden Crown for `12.0s` per round, knock it loose with heavy hits, `+2.5s` K.O.
bonus & instant mid-round respawns, 1P vs CPU or 2P Local), Sumo `KOOUT`
Ring-Out Mode (infinite HP, escalating `%` knockback meter, side/pit blast
zones, 1P vs CPU or 2P Local), 1–4 Fighter Party Arena (`4P FFA`, `2V2 TEAM`,
and `3P FFA` with up to 4 simultaneous corner touch joysticks + CPU bots), 36
plasma-sawblade, plasma-laser, skill-pylon, bumper, warp, wind-tunnel, kinetic & interactive arenas (adding
patrolling Plasma Sawblades across Phantom Dojo, Sawblade Sanctum, Mirage Rift,
and Eclipse Bastion alongside cycling Plasma Laser Gates across Laser Vault, Prism Citadel, Dynamo Foundry,
and Apex Colosseum, Hyper-Charge Skill Pylons across Hyperion Spire, Alchemist Vault, Thunder
Sanctum, and Omega Reactor, radial Shock-Ring Bumpers, bidirectional
Warp Portals, Wind-Tunnel updrafts/gales, conveyor belts, oscillating hover
ledges, jump pads, fusion barrels, and Vitality/Overcharge orbs) plus an in-game
Custom Map Editor (3 independent custom slots `SLOT 1..3`, 12 placement/erase brushes
including Patrolling Sawblades, Plasma Laser Gates, Skill Pylons, Bumpers & Portals, and 6 themes) and a football stadium,
Player Progression (XP/Levels, Rank titles, Weapon Mastery, Daily Bounty Bout `+150c`, 12 claimable Achievements, and a
7-day Daily Login Streak Chest), 10 battle modifiers (Standard, Giant Gear,
Turbo, Super Jump, Mystery Swap, Vampire, Radioactive, Random Gravity, Mirror
Match, Blind Health), 11 modes (1P, 2P, Arms Race, Bomb Tag, Crown Rush, KOOUT Sumo, Party
Arena, survival, boss tournament, football vs CPU, 2P football), 5-tier tactical
CPU AI (`EASY..IMPOSSIBLE` apex overlord), smooth glitch-free platform jumping &
mantling, shields, ragdolls, weapon-specific poses, 8 headgear archetypes, 8
Wings & Back Gear styles (Scarf, Royal Cape, Angel Wings, Demon Wings, Cyber
Jetpack, Crossed Katanas, Raijin Ring, None), a shop/picker, persistent profile,
and a menu arranged like the original's.

The real game has 66 weapons and 46 maps. **Content volume is deliberately
behind the systems.** Do not treat the gap as a bug; it is the schedule.

## 2. The one rule: evidence, not assertion

The user has been burned by confident summaries. Every claim in a report must be
backed by a command whose output you can show.

- **"It works"** means a probe ran and printed `failures=0`, or CI went green on
  the exact commit.
- **"It is impossible"** means you read `docs/HEADLESS.md`, ran
  `tools/headless/bootstrap.sh` and `tools/headless/build.sh`, and *that* failed.
  Two previous agents declared the build impossible without doing this. It takes
  six seconds. Do not be the third.
- **Never** describe a screenshot you have not opened, a test you have not run,
  or a bug you have not reproduced.
- When you discover an earlier claim was wrong, say so explicitly and correct the
  document that contains it. The user values corrections more than consistency.

## 3. How to verify anything

```bash
tools/headless/bootstrap.sh    # once per sandbox, seconds when caches are warm
tools/headless/build.sh        # ~6 s; five stages, see docs/HEADLESS.md
tools/headless/battery         # ~75 s; 37 probes
tools/headless/probe PickerFlow
tools/headless/probe Shots /tmp/shots 1600 720 && python3 tools/verify/render_menu.py /tmp/shots
```

Expected output is tabulated in `docs/HEADLESS.md`. If a number differs from that
table, the engine changed — find out why before writing anything down.

**The offline battery is necessary but not sufficient.** It cannot run the
Robolectric suite. In 0.3.12 four Robolectric tests failed in CI while every
probe was green, because they encoded menu assumptions the rewrite invalidated.
So: probes locally, then **push and read the CI result**. A round is not finished
until CI is green on the branch head.

CI mechanics: `.github/workflows/android.yml` runs Gradle + tests. On a non-PR
push it also commits refreshed screenshots as `docs: refresh screenshots [skip ci]`,
so the branch head can be a bot commit that was never tested. Push an empty
commit to get it tested; `gh workflow run` is not permitted.

## 4. Frozen decisions — do not relitigate

- **CPU aggression is intentionally frozen.** `Cpu.java` never sets
  `shield = true`. The user said: *"Leave that cpu aggression for now. We will
  tackle that when we introduce difficulties."* Balance work that depends on CPU
  strength waits for the difficulty pass.
- **Shields are settled.** Absorb 85 %, regen 22/s after 2.5 s, break 0.45 s,
  guard break staggers longer than a hit. Do not "improve" this unprompted.
- **Only BUY spends coins.** Tapping a weapon card selects; it must never charge.
  This replaced an arm-then-confirm flow that billed stray second taps.
- **Football fighters always use fists** and skip the weapon picker.
- **Quality and cleanup before new content.** Every round so far has spent most of
  its effort on correctness; keep that ratio.
- **One issue at a time, finished with evidence.** The user works down a list and
  does not want to be re-asked between items.

## 5. Where things are

| Path | What |
|---|---|
| `app/src/main/java/com/arena/duelist/Game.java` | the whole game loop, all screens, input, camera (~3,400 lines). The centre of gravity. |
| `Fighter.java` | movement, attacks, poses, hit reactions |
| `Ragdoll.java` | 11-joint Verlet body, knockdowns, recovery |
| `Weapons.java` | 50 weapon definitions (`DEFS`, costs, damage, reach, cooldown) |
| `Maps.java` | arenas as platform lists + palette |
| `Profile.java` | coins, unlocks, settings, records (SharedPreferences) |
| `Painter.java` | the drawing helper; every draw call goes through it |
| `Cpu.java` | 5-tier tactical bot (EASY..IMPOSSIBLE) |
| `Football.java` | ball physics and goals |
| `tools/verify/*.java` | 45 headless probe sources (37 in the battery) |
| `tools/headless/` | bootstrap, build script, stub library, JUnit fakes, `probe`, `battery` |
| `docs/IMPLEMENTATION-0.3.N.md` | one note per round: what changed and the evidence |
| `docs/HEADLESS.md` | how to build and test without Android |
| `docs/screenshots/` | CI-rendered frames, committed by the bot |

## 6. Traps that have already cost time

- **Hitboxes only exist after a draw.** `debugBtnCenter` and `uiBtns` are empty
  until `g.draw(canvas)` runs. Draw, then tap. Probes that skip this silently do
  nothing and report success.
- **Taps are surface pixels.** Virtual units × `(surfaceHeight / 540f)`. Scaling
  by a hard-coded 720 breaks the moment a test resizes the window — that exact bug
  failed CI.
- **Action ids are offsets, not weapons.** `A_WEAPON_BASE` (200) is **card 0,
  Fists**. The sword is `A_WEAPON_BASE + Weapons.SWORD`. Two tests got this wrong
  and asserted a purchase that never happened.
- **The design space is 540 units tall.** `viewW = pixelWidth / (pixelHeight/540)`,
  so a 720×720 window is `viewW = 540`. Layout breakpoints are on `viewW`, and the
  narrow paths are real — the arena grid used to have no START button below
  `viewW < 900`.
- **`python str.replace` silently does nothing when the anchor text drifted.**
  Re-read the region after a failed expectation instead of assuming the edit
  landed. This has produced wrong "fixes" more than once.
- **The match game's `canvas` is global in `Draw.java`.** A second `Game` needs
  its own canvas and its own `Method`, or the screen never changes.
- **`git fetch` can leave the branch stale** while the working files are newer —
  the sandbox sometimes re-clones. Compare `git write-tree` with the remote tree;
  `git reset --hard` to the remote tip rather than merging half-states.
- **The workspace is reset between sessions.** `~/.toolchain` disappears; that is
  expected, and `bootstrap.sh` restores it. Committed work survives; anything in
  `/tmp` does not.

## 7. Conventions

- **Every round**: bump `versionCode`/`versionName` in `app/build.gradle`, add
  `docs/IMPLEMENTATION-0.3.N.md` with the change and the evidence table, update
  README where behaviour changed, regenerate screenshots, run the battery, commit,
  push, watch CI.
- **Commit messages** state the defect and the evidence, not the activity. "tests:
  scale taps by the live surface" beats "update tests".
- **Documentation is prose with numbers.** No bullet-point marketing. If a claim
  needs a caveat, write the caveat.
- **No fabricated imagery.** Screenshots are produced by the code, never drawn by
  hand or generated.
- **Keep generated artifacts and third-party reference art out of git**
  (`image-search/` is ignored for this reason).

## 8. Telling the user bad news

Lead with the correction, then the cause, then the fix — as in:

> Correction: I said the tests compiled, and they did, but four of them fail in
> CI. They still assumed the old menu: ... The fix is ... CI is now green.

Do not bury a failure under progress. Do not claim a clean round if any probe,
test, or workflow is red. If something is genuinely blocked, say what you tried
and what the output was.
