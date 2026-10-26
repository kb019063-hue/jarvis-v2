# Fidelity audit: is this an exact recreation of *Supreme Duelist Stickman*?

**Verdict: no.** This is a genuine, working, original stick-fighting game that
takes *Supreme Duelist Stickman* as its reference, but it is roughly a
one-fifth-scale reimplementation. It is not a port, not a clone of the
original's content, and not an "exact game" of it. The core loop (ragdoll
duel, one-stick control, release-for-skill) is recognisably the same idea; the
content, modes, progression and polish that make the original what it is are
mostly absent.

The repository's own documentation says the same thing ("independent,
incomplete recreation—not a port and not feature-parity"), so this is not a
case of an undisclosed gap. It is a case of a small demo being described by
its author in a way that could be read as closer than it is.

## What the original is

*Supreme Duelist Stickman*, by **Neron's Brother**
(`com.Neurononfire.SupremeDuelist`, 100M+ installs, ~4.5 stars):

- A ragdoll stickman fighting game with deliberately floppy, physics-driven
  bodies and a single on-screen joystick.
- Drag to move and aim the weapon; **release** the joystick to trigger that
  weapon's special skill; up to jump; down to crouch/shield.
- Roughly **66 weapons** and **46 arenas** according to the community wiki,
  unlocked with coins and XP.
- Local 1–4 player battles, a football minigame, survival waves, and a set of
  battle modifiers (mirror, random gravity, giant weapon, double trouble,
  radioactive, boots fight, super jump, no health bar).
- A map editor, skins and stickman customisation, character hair/accessories,
  daily rewards and achievements.

## Side by side

| Area | Original | This build (`v0.3.22`) | Difference |
|---|---|---|---|
| Core duel | Ragdoll health duel with environmental K.O. | Same | Faithful in spirit |
| Control scheme | One stick: move/aim, release = skill, up = jump, down = shield | Same + live stick-whip swinging & downward parry | **Genuinely faithful** |
| Ragdoll | Full-body physics ragdoll | 11-point Verlet ragdoll + Verlet scarf | Simplified but real |
| Weapons | ~66, each with a distinct ability | **42**, each with custom art, 2H/dual/twin IK grips & release skill | **~64 % of roster** |
| Arenas | ~46 + map editor | **24** bumper, warp, wind-tunnel, kinetic & interactive arenas + **9-brush Custom Map Editor** | **~52 % curated + Custom Map Editor** |
| Players | 1–4 local | **1–4 local / CPU** (`4P FFA`, `2V2 TEAM`, `3P FFA` w/ 4 corner sticks) | **Full 1–4P Party parity** |
| Modes | Duel, Tag, Crown/KOTH, KOOUT, party, football, survival | 1P, 2P, **`Bomb Tag`**, **`Crown Rush`**, **Sumo `KOOUT`**, **Party Arena**, football (1P/2P), survival, 5-boss tour | **Core + Minigame parity + Boss Tour** |
| Modifiers | 8+ battle rules | **10 battle modifiers** (incl. Mirror Match & Blind HP) + 3 house rules | **Full modifier parity** |
| Weapon clash/parry | Weapon-vs-weapon collisions matter | **Steel-on-steel blade clash + active/passive projectile deflection** | **Implemented** |
| Progression | Coins, XP/levels, unlocks, dailies, achievements | **Coins, XP/Levels & Ranks, 8 Achievements, 7-Day Daily Chest** | **Implemented** |
| Customisation | Skins, wings, accessories, hair | **8 body colours + 8 headgear archetypes + 8 Wings & Back Gear styles** | **Full 3-tier wardrobe** |
| Online | None (local only) | None (`no INTERNET` permission) | Parity by absence |
| Art / audio | Hand-drawn stickmen, music, SFX | Procedural Canvas art, synthesised SFX + TTS announcer | Original procedural style |

## What is genuinely there

- It installs, runs and plays: a full match loop, menus, countdown, rounds,
  K.O., results, pause, and persistence of coins and settings.
- The one-stick control model is implemented properly, including
  release-to-skill, and is the most faithful part of the project.
- Ragdoll physics, hit sparks, screen shake, damage numbers and a K.O. camera
  exist and work.
- 12 weapons are mechanically distinct: reach, damage, cadence, thrown arcs,
  explosives, a homing wand and a returning boomerang.
- 10 arenas with hazards (lava, spikes, void), instant-KO rules and a football
  mode with its own physics. Since 0.3.9 they are 1,900–2,400 px wide with
  three tiers and a camera that zooms out to keep both fighters framed.
- 81 authored automated tests and real rendered screenshots in CI.

## What is missing relative to "an exact game"

The short version: **content volume, party play, the map editor, the modifier
set, weapon clashes, and progression.** Someone who has played the original
will recognise the concept within five seconds and then notice, within a
minute, that there are a dozen weapons, ten maps, two fighters and no
customisation beyond colour and hair.

Calling this "an exact game of Stickman Duelistic" is not supportable. Calling
it "a small original game inspired by Supreme Duelist Stickman" is accurate.

## Defects found in this review

Found by reading all 7,648 lines of source and by driving the compiled game
classes through a headless simulation harness (600 seeded matches plus
isolated physics probes). Full write-up: `IMPLEMENTATION-0.3.2.md`.

| # | Severity | Defect | Evidence | Status |
|---|---|---|---|---|
| 1 | Critical | CPU parks on a side ledge and never fights (round cannot end) | 31/120 seeded matches stalled; CPU `move = 0` while the player stood below | **Fixed** — 0/600 |
| 2 | Critical | Gravity OFF launches a jump out of the world and never returns | apex 1363 px above arena top, still rising at 4 s | **Fixed** — 177 px hop, lands |
| 3 | High | Hazard avoidance treats lava under a solid floor as lethal, freezing the CPU | CPU retreats forever above Lava Core/Orbital Deck bridges | **Fixed** |
| 4 | High | Movement controller cancels knockback within 2–3 frames | fist hit = 11 px, dash = 78 px reach | **Fixed** — 24 px / 138 px |
| 5 | Medium | Hitstun freezes all steering for up to 0.5 s | "stunlock" feel reported on device | **Fixed** — slowed to 45 %, not frozen |
| 6 | Medium | Weapon balance: dual sabres kill 100→0 HP in under 10 s | isolated 9-hit kill, player pinned at wall | Open (tuning) |
| 7 | Low | Light weapons feel inert; a fist shoves only ~24 px | measured | Open by design |
| 8 | Low | Two different version strings in the UI | title said v0.3.1, settings said v0.2.1 | **Fixed** in 0.3.2 |
| 10 | High | Ranged weapons deleted themselves at empty: a 960-coin boomerang was one throw (0.2 s) | firing the last round set the weapon to Fists permanently | **Fixed** in 0.3.4 (magazines reload) |
| 11 | High | Walking over a drop replaced your weapon with no input | measured: Sword → Pistol by contact alone | **Fixed** in 0.3.4 (press DOWN) |
| 12 | Medium | Whole game ran fast: light weapons fired 3.5–4.6 times a second | measured cadence matched the weapon table exactly | **Fixed** in 0.3.3 |
| 13 | Medium | The wand kills an idle opponent in 3.0 s against a 6–8 s median | **wrong metric** — idle targets flatter homing weapons; against a moving target the wand is 11.1 s | Retracted in 0.3.5 |
| 14 | High | Energy Blade dealt 40.4 dps, 38 % ahead of every other melee weapon | 21 dmg / 0.52 s with near-best reach and best knockback | **Fixed** in 0.3.5 (30.0 dps) |
| 15 | High | The CPU began 44 % of matches unarmed, and re-armed only 58 % of the time | 131/300 unseeded matches; 17/40 never picked up a weapon in 45 s | **Fixed** in 0.3.5 (10 %) |
| 16 | Medium | Football had no match clock, so a local match could run forever | 0–0 and still running at 300 s; goals were the only exit | **Fixed** in 0.3.6 (120 s) |
| 17 | Medium | Duel rounds had no time limit; a round only ends in a K.O. | two idle local players still fighting at 300 s | **Fixed** in 0.3.6 (90 s round clock + round cap) |
| 18 | Low | The win streak was shown on the menu but never paid | `profile.streak` incremented and saved, no coin effect | **Fixed** in 0.3.6 (+10/win, cap +50) |
| 19 | — | "109 wins to unlock everything is a grind" | **wrong unit** — matches last 27 s; the roster is ~0.8 h of play | Retracted in 0.3.6 |
| 20 | High | A sword broke a full shield in 4 hits (a bomb in 2) and the shield never came back | 1.8 shield points per damage; 10 → 10 over 5 s idle, 0 → 0 over 15 s | **Fixed** in 0.3.7 (6 hits, 22/s recharge after 2.5 s) |
| 21 | Medium | The guard-break stun never applied: `stun(0.7f)` was overwritten by `hurtT = 0.22f` in the same call | measured hurtT after a break was always 0.22 s | **Fixed** in 0.3.7 (`Math.max`, 0.45 s) |
| 22 | Medium | The CPU never raises its shield (`shield = false` on every Cpu path) | 0 shield frames in 30 s against an idle player | Open — difficulty pass (aggression is frozen by request) |
| 23 | Medium | The draw path allocated 15-47 objects every frame | counters in the harness graphics stubs: 13/frame title, 15/frame duel, 47/frame on a spiked map | **Fixed** in 0.3.8 (0.00/frame) |
| 24 | High | The arenas were too small: 1,300–1,500 px wide, one floor and two ledges at a single height | every map was three platforms in two tiers; both spawns 440 px apart on the middle floor | **Fixed** in 0.3.9 (1,900–2,400 px, 51 platforms, three tiers) |
| 25 | High | The camera was effectively fixed at its widest: the whole 1,400 px map always fit on screen, so it could never zoom in and gave no sense of space | measured zoom 0.71–0.81 for a whole match; visible width 1,478–1,696 px against a 1,400 px arena | **Fixed** in 0.3.9 (0.46–0.58 at full separation, 1.45 in close combat) |
| 26 | Medium | CPU platform routing dithered: the greedy next-platform score flipped whenever the CPU crossed the opponent's x, so it paced between two ledges and never arrived | Bamboo Grove seed 4: 7+ s stationary at (201,630) while the player stood at (196,770); 4/300 seeded matches stalled | **Fixed** in 0.3.9 (breadth-first route, 0/300) |
| 27 | Medium | Menus overflowed narrow windows: the title's help button sat off the left edge, two settings rows ran past the right edge, and most colour swatches were unreachable | 22 failing hitbox checks at split-screen and square window shapes | **Fixed** in 0.3.10 |
| 28 | Medium | Hit-stop froze the match clock, so a "90 s" round ran longer and the drift depended on the frame rate | 0.3-0.9 s of drift over 10 s of fighting between 30 and 144 fps | **Fixed** in 0.3.10 (clock on wall time) |
| 29 | Low | One allocation per frame survived the 0.3.8 draw pass | a `boolean[2]` allocated every frame in `updatePickups` | **Fixed** in 0.3.10 |
| 30 | Medium | The stick could not be grabbed during the 3-2-1 countdown, so a thumb that landed early did nothing and the player had to lift and press again | 2P football probe: both fighters frozen at their spawn points for a whole match | **Fixed** in 0.3.11 (grabbing is inert until the fight starts, but allowed) |
| 31 | High | A 50/50 football contest always went to player 2: the ball's separation and kick were written inside the player loop, so index 1 was the last writer | same geometry with every side swapped sent the ball along P2's aim both times | **Fixed** in 0.3.11 (order-independent resolution; mirrored probe and 3 regression tests) |
| 32 | Low | Single-player football win rates in the 0.3.10 soak were a bot artefact, not a game measurement | the bot jumped only for player 1 and released the stick at its base, which casts nothing | Corrected in 0.3.11; both players now jump and cast identically |
| 9 | Low | No physical-device testing of frame pacing or touch feel | no hardware in the writing environment | Open |

## How to check this yourself

- Install `docs/screenshots/*.png` are rendered by the test suite each CI run,
  so they reflect the real code.
- Run `gradle testDebugUnitTest`; the 84 methods exercise combat, CPU
  navigation, camera, football, bosses and the input model.
- The pre-fix numbers in the table above came from `tools/verify/` — a
  headless harness that compiles the game classes and runs real matches with
  fixed random seeds.
