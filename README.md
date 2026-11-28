# Stick Duelist

A native Android 2D stick-fighting game inspired by Neron's Brother's *Supreme Duelist Stickman*, built with original Java code and Canvas artwork.

**Current release: 0.4.7** (`versionCode 45`) — a weapon-art pass; see below.

**Scope:** this is an independent recreation—not a port and not content-volume parity with the original's ~66-weapon / ~46-map roster. Every major system from the reference game is now live: **50 weapons** (crowned by **Tesla Cannon** & **Vortex Blade**, fair-TTK spread `4.7s .. 8.8s = 1.9x`) with **Per-Weapon Mastery Ranks** (`Bronze` / `Silver` / `Gold` XP badges + Gold weapon-tip glints), **Dedicated Zero-Text Attack & Special Skill Buttons** (**Clenched Striking Hand** icon for Melee weapons, **Circular Crosshair Target** icon for Gun/Ranged & Thrown weapons, and **16 bespoke Weapon Special Skill vector emblem families** across all 50 weapons — enabling stationary sniper fire with zero foot drift, 360° drag-to-aim sightlines, backpedal kiting, and instant/dragged Special Moves alongside classic one-stick play), **Quick Double-Move Joystick Evasion Techniques** (**Ground Phantom Roll**, **Guard-Cancel Vault Roll**, and **Aerial Phantom Air-Dash** triggered via held-thumb double-nudge or quick double-flick, complete with cyan ghost afterimages, **Perfect Dodge** skill cooldown refunds, and `+25%` **Counter-Strike Surge**), and an **overhauled Special Skill engine** (guard-release protection + guard-counter flicks, `90 ms` thumb peel-off aim stabilization, `0.45 s` near-ready/mantle skill input buffering, cliff-edge dash safety brakes, hit-stop lunge anchoring, startup poise armor, active clash/parry/headshot cooldown momentum, ranged reload synergy, armed gold joystick aim chevrons, and dedicated cast stances), 2H/dual-wield/twin-emitter IK grips, auto-turret drones, chain-lightning arc shocks, thermal burn & frost elements, ricocheting chakrams, live stick-whip swinging, blade clashes & projectile parrying; **`Arms Race` (`ARMS`) 6-Tier Gun-Game Mode** (continuous instant-respawn escalation through 6 seeded weapon categories per K.O., culminating in `+14%`-haste **Golden Fists**, 1P vs CPU or 2P Local); **`Bomb Tag` (`TAG`) Hot-Potato Mode** (`10.0s` sizzling fuse, `+10%` carrier speed haste, pass via melee/projectile hit or body tag with `>= 2.2s` fuse floor, 1P vs CPU or 2P Local); **`Crown Rush` (`CROWN`) Objective Mode** (claim & hold the gleaming Golden Crown for `12.0s` per round, knock it loose with heavy hits, `+2.5s` K.O. bonus & instant mid-round respawns, 1P vs CPU or 2P Local); **Sumo `KOOUT` Ring-Out Mode** (infinite HP, Smash-style escalating `%` knockback meter, side/pit blast zones, 1P vs CPU or 2P Local); **1–4 Fighter Party Play** (`4P FFA`, `2V2 TEAM`, and `3P FFA` with 1–4 simultaneous corner touch joysticks + CPU bots); **36 curated plasma-sawblade, plasma-laser, skill-shrine, bumper, warp, wind-tunnel, kinetic & interactive arenas** (with patrolling **Plasma Sawblades**, cycling **Plasma Laser Gates**, Hyper-Charge **Skill Pylons**, radial Shock-Ring Bumpers, linked bidirectional Warp Portals, aerodynamic Wind-Tunnel updrafts/gales, motorized conveyor belts, oscillating hover platforms, jump pads, fusion barrels, and power orbs) plus an in-game **Custom Map Editor** (**3 independent save slots** `SLOT 1..3`, **12 brushes** including Patrolling Sawblades, Plasma Laser Gates, Skill Pylons, Shock Bumpers & Mirrored Warp Portals, and 6 themes); **3-Tier Stickman Wardrobe** (8 body colors, 8 headgear archetypes, and **8 Wings & Back Gear styles** including Angel Wings, Demon Wings, Cyber Jetpack, Crossed Katanas, and Raijin Ring); **Player Progression** (XP/Levels, Rank titles, Weapon Mastery, **Daily Bounty Bout** `+150c`, **12 claimable Achievements**, and a Daily Login Streak Chest); **5 CPU difficulty tiers** up to `IMPOSSIBLE` (now tactically phantom-dodging projectiles, melee rushes, and sawblades); **10 battle modifiers** (including `Mirror Match`, `Blind Health`, `Radioactive`, and `Random Gravity`); and ten mode families (eleven CPU/local/party/minigame entries). See [the current fidelity and reliability audit](docs/FIDELITY-AUDIT.md) for repository counts, recent fixes and remaining validation limits.

**Install (latest test build):** download the APK from the [latest release](https://github.com/kb019063-hue/jarvis-v2/releases/latest) and side-load it on Android 7.0 or newer (allow unknown sources). Landscape, touch-only and offline. From v0.4.3 the debug APKs use a stable, deliberately public test signing key so later compatible builds can update in place. The first stable-key build cannot update an older build signed by a different key; uninstalling an old build erases its local data. Install these public-key test APKs only from this repository; they are not store-ready production packages. See [test signing](tools/test-signing/README.md) and the [current bug and performance audit](docs/FIDELITY-AUDIT.md).

## Arcade UI refresh (0.4.6)

The title screen now shows full mode names, labelled Settings/Help/Rewards shortcuts and clearer mode cards. Settings have explicit ON/OFF switches; the guide is grouped into movement, controls, attacks and mode rules. The lobby's character choices and other tappable pills are easier to recognize. The match HUD separates fighters' names, weapon and ammunition from the central clock and score, and keeps its labels within their lanes on square as well as landscape screens.

This is a presentation update: movement, attack inputs, match speed, CPU difficulty, weapons and balance are unchanged. Config B is still 1P combat only; Local Duel, 2–4 human Party, two-human objective modes and Football use Config A. One-human Party combat can use Config B. [Implementation and verification details](docs/IMPLEMENTATION-0.4.6.md).

## Characters and match speed (0.4.5)

- Tap **CHARACTERS** on the bottom-left of the title screen, then tap **Classic**, **Everyday**, **Trained**, or **Ninja**. Use the **1P / 2P** buttons to choose whose character to change. Colors, headgear, back gear and weapons remain separate.
- In a pre-match lobby, tap the **CHARACTER** pill beside a player to cycle their character; **GEAR** still cycles headgear. P2's character control appears in local matches after choosing two humans. Football starts directly, so pick its characters on the title screen first.
- Tap **SPEED** in the lobby, or pause any match (including football) and tap **SPEED**. The new default **SLOW 80%** slows the entire match; **SLOWER 65%** slows it further; **NORMAL 100%** restores the previous pace. The choice is saved.

This is whole-match pacing, not a CPU nerf: both players, the CPU, weapons, hazards, countdown and round clock advance together. Each physics update keeps the same 1/60 simulated-second step; damage, CPU logic, relative weapon balance and attack windows in simulation ticks are unchanged. In real time, a timed round lasts approximately 1.25× as long at 80% and 1.54× at 65% as at NORMAL, and attack/cooldown durations stretch by the same factor. At a steady 60 Hz or faster renderer, the game performs about 48 and 39 simulation updates per real second respectively, so motion smoothness depends on the device. Menus and pause remain at normal speed; input is processed on the next simulation update. Physical Android 9 feel and frame rate have not been measured. See [the 0.4.5 implementation and tests](docs/IMPLEMENTATION-0.4.5.md).

<p align="center"><img src="assets/icon_512.png" width="180" alt="Stick Duelist icon"></p>

## Screenshots

The Robolectric suite renders real game frames to PNG on every CI push; these are not mock-ups.

| | |
|---|---|
| ![Title](docs/screenshots/01-title.png) | ![Local duel](docs/screenshots/05-local-duel.png) |
| ![Countdown](docs/screenshots/02-quick-fight.png) | ![K.O.](docs/screenshots/03-hit-and-hud.png) |
| ![Weapon picker](docs/screenshots/10-weapon-picker.png) | ![Arena picker](docs/screenshots/10b-arena-picker.png) |
| ![Arsenal](docs/screenshots/11-arsenal.png) | ![Settings](docs/screenshots/13-settings.png) |
| ![Square guide](docs/screenshots/33-arcade-guide-square.png) | ![Square match HUD](docs/screenshots/34-arcade-hud-square.png) |
| ![Lava Core](docs/screenshots/08-lava-core.png) | ![How to play](docs/screenshots/15-how-to-play.png) |
| ![Knockdown](docs/screenshots/18-knockdown.png) | ![Recovered](docs/screenshots/19-recovered.png) |
| ![Football CPU](docs/screenshots/23-football-cpu.png) | ![Football local](docs/screenshots/24-football-local.png) |
| ![Bomb Tag & Shock Bumpers](docs/screenshots/bomb-tag-bumpers.png) | ![Hyperion Skill Overhaul](docs/screenshots/hyperion-skill-overhaul.png) |
| ![Arms Race & Plasma Laser Gates](docs/screenshots/arms-race-lasers.png) | ![Phantom Evasion & Sawblades](docs/screenshots/phantom-evasion-saws.png) |
| ![Target & Plasma Skill HUD](docs/screenshots/sniper-target-skill-hud.png) | ![Melee Hand & Energy Skill HUD](docs/screenshots/melee-hand-skill-hud.png) |

More frames, including every arena and ragdoll states, are in [`docs/screenshots`](docs/screenshots).

## Weapon art pass (0.4.7)

Every one of the 50 arsenal cards is now a literal drawing of the weapon it
names. Before this pass eleven weapons shared one generic "chevrons" glyph and
several others were only symbols: the flail was a plus sign, the pickaxe was a
pair of scissors, the chain hook was a tuning fork, the scythe blade was a
chevron and the battle guitar was three diverging strokes. The same 13 weapons
that read wrong in the hand were redrawn too, and two drawing bugs went with
them (the flail head was drawn beyond its own reach; the parasol shaft poked out
through its canopy). Damage, reach, cooldowns, ammo, skills and balance are
untouched — `Balance` still measures a `1.9x` fair-TTK spread.

The weapons moved, too. The bow now has a real draw cycle: it loads during the
recovery window and sits visibly at full draw until the arrow is loosed, the
drawing hand rides the string nock, the limbs bend with the pull and whip forward
past rest on release, and the nocked arrow points where the shot will go. The
pistol's slide blows back off the barrel and ejects a casing on every shot before
returning to battery, the crossbow's string springs forward and is winched back
with its recurve prod flexing as it is cocked, the sniper's bolt works after each
shot, the chain hook's three-fluke claw clamps shut and its winch spins, and the
flail head hangs off its chain on a simulated spring — trailing the haft through
a swing and overshooting when the swing stops — the yoyo sleeps, spins, is thrown
out and loops the hand on its special, and the wand, ice staff and void scepter
all flare at the moment they cast. As with the rest of this
pass all of it is presentation only — `WeaponHandling` fires whole magazines
twice, once with the draw and recoil pinned to their extremes on every frame, and
the shots still leave on exactly the same frames.

The whole catalogue is rendered on every CI-free review pass by
`tools/headless/probe Gallery`; see
[the two sheets](docs/screenshots/weapon-art-sheet-1.png),
[the bow draw cycle](docs/screenshots/bow-draw-cycle.png),
[the pistol slide cycle](docs/screenshots/pistol-slide-cycle.png),
[the crossbow string cycle](docs/screenshots/crossbow-string-cycle.png),
[the flail chain](docs/screenshots/flail-chain-lag.png),
[the sniper bolt](docs/screenshots/sniper-bolt-cycle.png),
[the chain hook claw](docs/screenshots/chain-hook-claw.png),
[the yoyo cycle](docs/screenshots/yoyo-cycle.png),
[the spell cast flares](docs/screenshots/implement-cast-flare.png) and
[implementation notes](docs/IMPLEMENTATION-0.4.7.md).

## Controls

`SETTINGS` lets you choose between two control configurations (**Configuration B** is active by default). **Configuration B is intentionally 1P-combat-only**: football and every same-device multiplayer mode silently use Config A joystick controls, even when Config B is the saved setting.

- **`CONFIG B · BUTTONS` (Default — 1P combat only, Attack & Special Skills on Buttons Only):**
  - Moving or releasing the **joystick NEVER attacks, whips a blade, or fires a Special Skill** — the joystick strictly handles **movement, jumping (push up), shielding/crouching (push down), and double-move evasion**.
  - **Attacking** is done **exclusively** with the zero-text **Attack button** (**Hand** icon for melee weapons · **Circular Crosshair Target** icon for guns/ranged & thrown weapons): tap/hold to fire stationary with smart enemy sightline lock, drag 360° on the button to sniper-aim, or hold while retreating on the stick to backpedal-kite.
  - **Special Skills** are unleashed **exclusively** with the zero-text **Special Skill button** (**Weapon-specific skill emblem** + 360° gold charge ring) via quick tap, stationary hold, or 360° drag-to-aim.
- **`CONFIG A · JOYSTICK` (Selectable in `SETTINGS` — all modes, and mandatory for local multiplayer):**
  - Classic one-stick mode (separate Attack/Skill buttons are hidden): holding a stick direction moves, aims, stick-whips, and basic-attacks automatically on cooldown, and releasing a held golden stick unleashes your weapon's Special Move.
  - **Developer Unlock Code (`SETTINGS` → `ENTER CODE` → `7777`):**
  - Opens an in-game numeric keypad modal in `SETTINGS`; entering **`7777`** permanently unlocks **all `50/50` weapons** across `ARSENAL` and `1P`/`2P` Loadout drawers without spending coins so every weapon can be tested immediately.
- **`EDIT CONTROLS` (`SETTINGS`, beside the `Fixed 1P joystick` switch):**
  - Opens the full P1 layout editor. Tap **Joystick**, **Attack**, **Skill**, or **Pause** to select it, drag it to a comfortable position, then use **SIZE −/+**. Every control has an independent saved position and 70–160% visual scale.
  - **OPACITY −/+** adjusts the whole controller from 25–100%. **MIRROR** swaps the movement and action sides in one-player modes; local multiplayer keeps the players in separate corners. The floating joystick follows the selected movement-hand side.
  - **PHONE**, **TABLET**, and **LEFT HAND** provide starting presets. **RESET** restores Phone defaults, **SAVE** persists the complete customized layout, and **BACK** restores every value from before the editor opened. **FIXED** still chooses a standing or floating P1 joystick.
  - Control sizes use Android density, so their physical size stays consistent across phones and tablets instead of growing with screen height. Skill is at least 48 dp by default; Attack, Skill, and Pause retain at least a 48 dp on-screen touch target even at their smallest visual size or near an edge. See [`docs/CONTROL-LAYOUT.md`](docs/CONTROL-LAYOUT.md).

| Input | Action |
|---|---|
| **Attack button** (`CONFIG B`, 1P combat only) | Stand still & fire/slash, drag 360° to sniper-aim, or hold while kiting backward (**Hand** for melee · **Target crosshair** for ranged/thrown) |
| **Special Skill button** (`CONFIG B`, 1P combat only) | Tap, hold, or drag 360° to unleash your equipped weapon's Special Move |
| Hold a stick direction | `CONFIG B` (1P): Move only (never attacks) · `CONFIG A` (all modes): Move, aim & basic-attack automatically |
| Push up | Tap for a short hop or hold briefly for a full jump; diagonal-up also works. Return toward neutral before jumping again |
| Hold down | Energy shield, or crouch when the energy-shield rule is off |
| Nudge left/right twice quickly, re-centering between moves (keep thumb down in `CONFIG A`) | **Evade / Dodge** — Ground Phantom Roll, Guard-Cancel Vault Roll, or Aerial Phantom Air-Dash (`PERFECT DODGE!` through attacks grants `+25%` Counter-Strike Surge & skill cooldown refund) |
| Release a held direction while the outer ring is gold (`CONFIG A`) | Use the equipped weapon's Special Move in that direction (`CONFIG A` only) |
| Pause icon | Pause, resume, restart, change arena or quit |

- **1P combat:** touch anywhere on the configured movement-hand side (left by default) for the floating movement stick; with Config B the dedicated Attack (**Hand** / **Target**) and **Weapon Skill** buttons sit in the lower-right arcade cluster with live magazine/reload and skill-charge rings. With Config A those buttons are hidden and the stick is the only control.
- **Local 2P, Football and 2P objective modes:** Config A is always used. Both players get one joystick each with independent multi-touch pointer IDs; dedicated Attack/Skill buttons are hidden.
- **Party Arena (1–4 humans / CPU):** supports `4P FFA`, `2V2 TEAM`, and `3P FFA` with 1 to 4 simultaneous corner joysticks (bottom-left `P1`, bottom-right `P2`, top-left `P3`, top-right `P4`) and CPU bots filling any remaining slots. With 2–4 humans, Config B is intentionally disabled and every stick uses Config A.
- The outer ring refills after a skill. The gold chevron on the stick arms at exactly the deflection a release needs to spend the skill, and a release below it does not spend anything.
- The pause glyph has an enlarged invisible touch target (at least 48 dp), and the whole control layout is offset by the display cutout, so a landscape notch no longer sits on top of the 3P/4P corner sticks. The two stick columns are also excluded from Android's back-gesture edge zones.
- A steady stick deflection is always movement: the double-nudge dodge needs a real push-out → return-to-centre → push-out (or two quick lift-and-flicks). See [`docs/CONTROLS-AUDIT.md`](docs/CONTROLS-AUDIT.md).

## What's in it

### Combat and physics

- Active 11-joint Verlet bodies for standing fighters, hit reactions, knockdowns and K.O.s—not only death animations.
- Bright green/yellow default fighters with clean dark outlines and simple round heads; the live fighter and customization preview share one pose renderer, and weapons stay attached through ragdoll falls.
- A counter-swinging walk cycle, subtle body bob, floor-anchored crouch with a shorter head hitbox, and weapon-specific wind-up, strike and follow-through poses.
- Melee attacks add a small weapon-weighted step, align fists' hit distance with the drawn arm, and sample the swung weapon segment across the frame; this is still not a full continuous physics simulation.
- Poise breaks, limp knockdowns, automatic recovery and brief recovery invulnerability.
- Directional melee knockback, projectile combat, shields, hit-stop, shake, sparks, dust and damage text.
- Hostile projectiles clash on swept paths using readable **LIGHT / STANDARD / HEAVY / SIEGE** classes: equal power cancels, stronger shots continue weakened, and skill shots gain one class (capped at SIEGE). Arsenal cards identify piercing, returning, tethered, volatile, absorbing and phasing behavior; Pyro fire meeting Frost makes steam, Tesla phases, armed payloads counter-detonate, and Void orbs absorb until overloaded. Friendly shots pass through each other.
- Weapon payloads now react on the struck body rather than reusing generic sparks: acid adheres, bubbles, drips, deals non-lethal corrosion and slows poise recovery; cryo grows joint-anchored crystals; fire attaches flames and smoke; Volt crawls across actual body joints; Void distorts the impact area; paint coats and drips without pretending to be frost; plasma leaves a hot cut; explosions leave soot; and guitar/bell hits visibly resonate through the body. These overlays follow standing and ragdoll skeletons without changing hitboxes. Shields contain residue while acid additionally corrodes shield durability, and the Alchemist's Vitality Elixir cleanses all attached properties. A physical blade interception now keeps the reaction on the crossed weapons: successful parries cannot apply or refresh a body property, although a reflected shot or batted explosive can still affect the defender in a later, separate impact.
- Fixed 1/60 simulated-second updates, timestep-aware ragdoll integration and simulation-time projectile lifetimes. Match speed can scale how often the updates run in real time.
- CPU engagement at physical weapon range, ranged fire while repositioning, committed platform routes, hazard retreats and four attack cadences.
- **Jumping has variable height and forgiving timing:** a quick up-tap makes a short hop; holding up for about 0.22 s gives the full route jump. Landing input is buffered for 0.12 s, and coyote time gives 0.12 s of grace after leaving a ledge. Diagonal-up takeoffs work, falls are faster than rises, and normal takeoffs have light dust/audio feedback.
- Thin ledges are one-way platforms; a full jump clears the arenas' 170 px rises — every tier is a single 120–140 px step, so no ledge needs a precision jump.

### Football (new in 0.3.0)

Select **FOOTBALL** or **2P BALL** from the title screen; football skips the weapon picker because its fighters always use fists.

- Dedicated enclosed stadium, physical bouncing/rolling ball, goal nets and full-pitch camera.
- First to **three goals** wins. Goals require the entire ball to cross the line below the crossbar.
- Use the same movement/jump stick. Contact kicks the ball; release toward the goal when nearby for a charged **power kick**.
- Green attacks right; yellow attacks left. Both sticks work simultaneously in local play.
- Football uses gravity and no combat damage, weapon pickups or hazard K.O.s, independent of duel house rules.
- Goal celebrations, fresh kickoffs, pause/restart/rematch and persistent match rewards.

This is an original implementation of the missing mode category, **not verified reproduction of the reference game's football rules or physics**.

### Weapons and release skills (current roster: 50)

The roster contains 50 authored weapon definitions. This table keeps the 18 foundational weapons as a quick reference; it is intentionally not a complete catalogue. The canonical full roster and ability descriptions are in `Weapons.java` and the matchup/arsenal screens.

| Weapon | Release skill |
|---|---|
| Fists | Rushing power jab |
| Sword | Directional dash slash |
| Katana | Lightning iaido flash cut |
| Kunai | Three-blade fan |
| Spear | Long lunge |
| Gauntlets | Leaping meteor uppercut + shockwave |
| Bow | Triple-arrow volley |
| Dual Sabers | All-around spin/shockwave |
| Blink Dagger | Safe phase-blink step + backstab |
| Hammer | Heavy shockwave |
| Wand | Five seeking bolts |
| Chain Hook | High-velocity harpoon yank pull |
| Bomb | Cluster throw |
| Boomerang | Twin returning blades |
| Ice Staff | Frost shard fan + chilling nova |
| Pistol | Three-bullet spread |
| Reaper Scythe | Sweeping soul-reap harvest (+HP lifesteal) |
| Energy Blade | Dash plus plasma wave |

Basic ranged attacks consume their displayed ammo. Skills use their own cooldown. Weapons also drop during non-Survival matches and can be collected by walking over them.

### Arenas (current roster: 36 curated stages)

Rooftop Dusk, Neon Alley, Lava Core, Sky Temple, Frozen Lake, Bamboo Grove, Orbital Deck, Volcano Rim, Dojo Night and Chaos Pit are the 10 foundational arenas; the current curated roster has 36 stages. `Maps.java` is the source of truth for the complete list. In v0.4.2, all 36 gain wider wings with mirrored ledges and paired interactions, plus themed scenery. The camera tracks living fighters through jumps, edges and falls, including 3–4-player Party framing. Custom-map and football geometry stay unchanged. See [`docs/IMPLEMENTATION-0.4.2.md`](docs/IMPLEMENTATION-0.4.2.md).

### Modes

- **Football:** CPU or same-device two-player matches, first to three goals.

- **Quick Fight:** first to two rounds against the CPU; a double K.O. replays without awarding a point.
- **Local Duel:** two players on one device with the same one-stick control scheme.
- **Survival:** successive enemies, wave rewards, healing and increasing difficulty. A mutual K.O. is a player defeat, not a free wave.
- **Boss Tournament:** five custom boss fights with themed names, colors, weapons and rising health; earn a reward for each clean takedown, recover between fights, and win by defeating all five. This is an original implementation, not a reproduction of the original game's boss content.
- **Win streak bonus:** each consecutive win after the first pays +10 coins, capped at +50, shown on the result screen.

### Meta and accessibility

- Coins, a shop-style weapon picker on the way into every match (buy with the BUY button, never by tapping a card), persistent starter selection, body colours and hair styles.
- Gravity, instant-KO hazard and energy-shield house rules. With the shield rule on, holding DOWN projects a high-visibility directional energy dome that absorbs 94 % of incoming damage without hit-stun lockout; the shield recharges after a short pause and a broken one comes back within a few seconds.
- Sound effects and a voice announcer with independent switches; disabling Voice suppresses match and UI speech. The original effects are generated offline with `python3 tools/audio/generate_sfx.py`; run `python3 -m unittest discover -s tools/audio` to verify the packaged WAVs.
- Persistent records and settings through `SharedPreferences`.

## Characters and movement

**CHARACTERS → CHOOSE A CHARACTER** keeps the original **Classic** fighter and adds three free selectable characters: **Everyday** (more upright and relaxed), **Trained** (centered and guarded), and **Ninja** (lower forward stance, compact steps and a deeper jump tuck). Each has its own procedural stance, run, jump and landing accents. The preview loops through stance, run and jump so the differences can be seen before a match. Characters work with the existing eight colors, headgear, back gear and all 50 weapons; changing a character does not replace the chosen wardrobe. The additional costume details are drawn with the same lightweight stick-figure style.

P1 and P2 choices are saved separately and apply in all modes, including football and local objective modes. In 3–4 human Party, P3 uses P1's character choice and back gear while P4 uses P2's; their Party colors and headgear use the existing default styling. CPU opponents, bosses and survival waves also receive character styles, without consuming the gameplay random stream or changing CPU decisions.

The character styles are **animation-first**: choosing a character does not change run/jump physics, input, combat hitboxes, attack windows, damage, weapon stats or difficulty. The separate match SPEED option stretches their real-time durations equally. Cosmetic joint offsets are bounded around the simulated body; weapon hands remain at authoritative origins, active blade/parry segments stay aligned, and Hover Boots' attack feet stay physical. Existing ragdoll reactions take over when downed. The three character types are not gameplay classes or stat bonuses. Performance on a physical Android 9 device still requires the player's own test. See [`docs/IMPLEMENTATION-0.4.4.md`](docs/IMPLEMENTATION-0.4.4.md).

## Character Design, Fluid Motion & Matchup Lobby in 0.3.15

0.3.13–0.3.15 redesign the pre-match matchup lobby after *Supreme Duelist Stickman* and overhaul character anatomy, martial-arts motion, secondary cloth physics, weapon grips, live stick-driven blade swinging, shields, movement and ballistics across the engine:

- **Expressive Character Design & 8 Iconic Archetypes (`0.3.15`):** Fighters now feature 2.5D specular head shading, gaze-tracking battle eyes (`> <` hurt wince, fierce slash brow, `X X` ragdoll KO eyes), tapered athletic V-torsos, martial-arts belts, directional boots, and **8 distinct headgear styles** (`Classic`, `Spiky`, `Ninja`, `Cap`, `Ronin Kasa`, `Knight Helm`, `Cyber Visor`, `Royal Crown`). All 5 Bosses (`Ironclad` Knight Helm, `Sky Lancer` Ronin Kasa, `Nightfall` Ninja Band, `Void Witch` Cyber Visor, `The Overlord` Royal Crown), 1P CPU rivals, and Survival wave enemies wear distinct weapon-matched headgear and rival palettes, and players can cycle styles directly on the lobby pedestals (`STYLE · <NAME>`) or in `Customize`.
- **Fluid Martial-Arts Stances, 2-Bone Leg IK & Verlet Cloth Physics (`0.3.15`):** Replaces flat rail-sliding feet and stiff idle poles with an asymmetric martial-arts ready stance, idle breathing, gaze tracking, **exact 2-bone forward knee IK** matching `Ragdoll` bone lengths, elliptical sprint strides where swinging feet lift clear off the floor, airborne jump knee-tucks, cushioned landing knee-compression (`landSquashT`), and zero-allocation 5-node Verlet flowing headbands, helm plumes, royal scarves, and belt sashes.
- **Authentic Two-Handed & Dual-Wield Weapon Grips + 2-Bone Elbow IK (`0.3.14`):** Both hands (`HAND_L` and `HAND_R`) physically grasp every weapon with closed outlined knuckles and anatomically bent elbows—two-handed pommel/hilt grip on `Sword` and `Energy Blade`, balanced rear-butt + fore-shaft polearm grip on `Spear` and `Hammer`, **true dual-wielding** with one saber in each hand on `Dual Sabers`, front bow-hand + rear string-drawing hand with a live elastic bowstring and nocked arrow on `Bow`, upright two-handed Weaver stance on `Pistol`, and alternating left/right boxing guard on `Fists`.
- **Live Stick-Whip Swinging & Downward Torso Bullet Deflection (`0.3.14`):** Rotating or flicking the joystick physically swings melee blades and polearms with real rotational inertia (`bladeAngVel`) and tapered motion-blur slash ribbons **even when far from the AI or between attack cooldowns**. Flicking or sweeping the stick **downward** when a bullet flies toward your torso chops your blade across your chest/waist (`DEFLECT!`) before transitioning into the Energy Shield if held straight down.

- **Supreme Duelist Matchup Lobby:** Pressing **1P vs CPU** (or **2P / Survival / Boss**) opens a unified matchup stage with **1P** standing on a left pedestal, a live miniature **Arena Preview** in the centre flanked by `<` / `>` map arrows and a `RANDOM` button, and **CPU / 2P** on a right pedestal. Tapping either fighter's weapon box expands a non-fullscreen scrollable weapon drawer sorted from free/affordable gear up to the newest/most expensive unlocks (`Energy Blade`, `1500` coins) at the bottom.
- **Athletic Platform Ledge Climb (Mantle):** Jumping into or brushing the lip of an elevated ledge or stage island catches the edge with both hands and vaults smoothly onto the platform instead of bouncing sideways into lava, spikes or pits.
- **High-Visibility, Continuous Energy Shield:** Active shields render a glowing force-field dome, dark contrast outline, electric rim, reinforced `124°` directional front Aegis arc, orbiting hex nodes, and an overhead integrity bar. Blocked hits impact on the outer `47 px` dome wall, absorb **94 %** of damage, and no longer trigger `hurtT` lockout—so holding shield reliably blocks rapid AI `Pistol` volleys and multi-hit combos until guard break.
- **Sword & Melee Bullet Deflection + Steel Clashes:** Swinging a `Sword`, `Dual Sabers`, or `Energy Blade` parries and reflects incoming bullets, arrows, kunai, bolts and boomerangs back toward the shooter (and bats live bombs back across the stage), while held melee blades ricochet direct shots off the steel with sparks (`CLANG!`). Simultaneous melee swings collide steel-on-steel (`CLASH!`) with mass-weighted recoil and zero health loss.
- **Ballistics, Anatomy & Surface Physics:** `Pistol` shots feature muzzle flash, gunsmoke, physical shooter kickback and supersonic bullet tracers; `Bow` arrows and `Kunai` follow gravitational arcs with pitch alignment; direct head impacts score `1.2x` **Headshots** and low leg sweeps deal `+30 %` poise break; `Frozen Lake` applies low-traction ice glide and surface-matched landing/skid dust.

Details: [docs/IMPLEMENTATION-0.3.13.md](docs/IMPLEMENTATION-0.3.13.md), [docs/IMPLEMENTATION-0.3.14.md](docs/IMPLEMENTATION-0.3.14.md), [docs/IMPLEMENTATION-0.3.15.md](docs/IMPLEMENTATION-0.3.15.md).

## The menu in 0.3.12

The title screen now follows the original's layout: a logo plate with its ribbon
across the top, the three primary modes as big coloured buttons down the middle
with their own icons, the extra modes as a row of chips underneath, and the
utilities in the bottom corners — sound on the left, the shop on the right, the
coin balance beside it. The two sparring silhouettes moved to the outside edges
where the original keeps its fighters.

**Every mode now passes through the weapon picker.** Picking 1 PLAYER, 2 PLAYERS,
SURVIVAL or BOSS opens the arsenal first; the arena grid comes after it, and its
side panel shows the weapon you are taking in with **CHANGE WEAPON** and
**START MATCH**. The whole arsenal is listed whether it is owned or not, which is
what makes the picker the shop:

| | |
|---|---|
| Owned card | drawn in the weapon's colour, with EQUIPPED or OWNED under it |
| Locked card | greyed, padlock in the corner, price tag with the coin icon |
| Detail strip | icon, name, description, damage, reach, cooldown, and the price |
| **BUY n** | the only control that spends coins; it charges once, unlocks and equips, and only on a tap that ends on the button (sliding across it never charges) |
| **EQUIP** | for an owned weapon that is not equipped |
| **CHOOSE ARENA** | carries the loadout on to the arena grid |

Two changes in the purchase rules came with it:

- **A card tap can never cost coins.** The old screen armed a purchase on the
  first tap and spent on the second; now the card only selects and the BUY button
  spends, so a mis-tap is never a purchase.
- **The whole roster is visible before the fight.** Selecting a weapon used to be
  a separate screen you had to remember to visit; now the mode button takes you
  through it, and the arena grid shows what you are carrying.

Arrow list of what moved: the old title's "QUICK FIGHT / LOCAL DUEL / SURVIVAL /
BOSS TOURNAMENT / ARSENAL / CUSTOMIZE / SETTINGS / ?" column is gone; those
actions are now the three mode buttons, the mode chips, the ARSENAL bar, and the
gear/person/question icons.

The screenshots in `docs/screenshots` are rendered by the Robolectric suite in
CI — the same draw code the phone runs, through Android's real canvas. A second,
faster renderer (`tools/verify/Shots.java` through
`tools/verify/render_menu.py`) rasterises the same draw commands with Pillow for
iteration, and the two were checked against each other.

Two layout bugs were found by probing every window shape rather than the
reference size: the arena grid drew its START button only inside the wide
window's sidebar, so a 4:3 or split-screen window could not begin a match at all;
and the title's footer overlapped its icon row at the square size. Both are
fixed and both are now asserted at every shape the activity can be handed.

Details: [docs/IMPLEMENTATION-0.3.12.md](docs/IMPLEMENTATION-0.3.12.md).

## The long soak in 0.3.11

0.3.10 was signed off on a 300-match sweep. 0.3.11 plays **3,000 complete
matches** — 500 in each of the six modes — with a bot that grips the stick,
walks, jumps, attacks and casts its release skill, checking six invariants on
every frame of every match.

```
matches=3000  stalls=0  exceptions=0  NaN=0
outcomes: 853 wins, 2147 losses, 0 draws (sum 3000)
coins: 250 -> 120275 (paid 120025 across the run)
peak per match: shots 7, drops 1, corpses 2; longest match 75 s
checks=6 failures=0
```

Two defects survived the volume, both fixed:

| Defect | Evidence | Fix |
|---|---|---|
| The stick could not be grabbed during the 3-2-1 countdown — a thumb that landed early did nothing until the player lifted and pressed again | a 2P football probe left both fighters frozen at their spawn points for a whole match | grabbing is allowed in any phase; movement, attacks, jumps and shots still wait for the bell |
| A 50/50 football contest **always** went to player 2: the ball's separation and kick were written inside the player loop, so index 1 was the last writer | with the same picture and every side swapped, the ball left along P2's aim both times | resolution is gathered and applied once, so only the geometry decides; one player on the ball kicks exactly as before, two players is a shove that a dead heat traps and the release skill can break |

And one correction to my own earlier numbers: the 0.3.10 soak's football win
rates were a bot artefact — the bot jumped only for player 1, and it released
the stick at its base, which casts nothing. Corrected, single-player football is
a statement about my bot and the CPU's football attack (frozen until the
difficulty pass), not about the physics; two-player football, where both sides
run the same bot, is exactly 250/250.

Details: [docs/IMPLEMENTATION-0.3.11.md](docs/IMPLEMENTATION-0.3.11.md).

## The bug hunt in 0.3.10

Before adding more content the whole game was audited: every mode played to its
result screen, every screen walked by tapping real hitboxes, ten window shapes,
every persisted field, four frame rates and a 57,600-frame input monkey.

Three defects survived, all fixed:

| Defect | Evidence | Fix |
|---|---|---|
| Menus ran off narrow windows: the title's `?` button at x = -24, settings buttons 110 units past the right edge, 5 of 8 colour swatches off screen | 22 failing hitbox checks in `LayoutAudit` | layouts now compute from `viewW` like the arena grid already did; **80/80 checks pass** |
| Hit-stop froze the match clock, so a "90 s" round ran longer, and by more at low frame rates | 0.3-0.9 s drift over 10 s of fighting between 30 and 144 fps | clock ticks on wall time at the top of `stepMatch`; **exactly 80.00 s at every rate** |
| One per-frame allocation survived 0.3.8: a `boolean[2]` allocated every frame in `updatePickups` | not visible to the Path/RectF/Paint counter | now a reused field |

The audit also confirmed clean behaviour for scoring (a match pays once),
draws (six drawn rounds end the match), survival waves, all five bosses,
football termination, pause/resume input, purchase charging and persistence.
Numbers and the four probe mistakes I made and corrected:
[docs/IMPLEMENTATION-0.3.10.md](docs/IMPLEMENTATION-0.3.10.md).

## Maps and camera in 0.3.9 (historical)

The camera and arena bounds described here were superseded in v0.4.2; see the current arena section above. In 0.3.9, the ten arenas were 1,300–1,500 px wide with three surfaces and two tiers, and
the camera could never zoom in because the whole map already fit on screen —
so every match looked the same and the maps felt cramped. They are now
1,900–2,400 px wide with **three tiers and 51 platforms**, and the camera frames
the pair instead of the room:

| At 1600 × 720 | 0.3.8 | 0.3.9 |
|---|---|---|
| Zoom, fighters on opposite edges | 0.71–0.81 | **0.46–0.58** |
| Visible world width | 1,478–1,696 px | **2,065–2,609 px** |
| Both fighters on screen | 10/10 arenas | 10/10 |
| Whole arena always visible | yes — always | only when the map fits |

The zoom floor is the trick: the camera widens until the arena fills the frame
and then stops, so separation zooms out exactly as far as the map allows. Pan
is clamped to the arena bounds, and in close combat the camera sits at the 1.45
ceiling with no fighter ever clipped (0 of ~69,000 sampled fighter-frames).
Backdrops now repeat to each arena's own width instead of stopping at 1,500 px.

Bigger maps also exposed a CPU routing loop that the old three-platform maps
hid: the next-platform chooser flipped its choice whenever the CPU crossed the
opponent's x, so it paced between two ledges forever. It is now a breadth-first
search over the platform graph — `Stall` went 4/300 → **0/300** and the
oscillation jumps (up to 45 a match) went to zero. No aggression, reaction or
accuracy constant changed. Numbers and the exact scope:
[docs/IMPLEMENTATION-0.3.9.md](docs/IMPLEMENTATION-0.3.9.md).

## Draw allocations in 0.3.8

Every frame used to build new `Path`, `RectF` and `Paint` objects: a blade path
and hair path per fighter, an arc rect and paint, a whole `Painter` with three
`Paint`s, a `Btn` + `RectF` per menu button, and a path per background hill or
spike. Measured with counters in the harness graphics stubs:

| Scenario | before | after |
|---|---|---|
| Title screen | 13.0 objects/frame | **0** |
| Duel, Dojo Night | 15.0 | **0** |
| Duel, spike arena | 47.0 | **0** |

Everything is pooled behind reusable scratch objects, and
`tools/verify/Draw.java` fails if the count ever climbs again. Numbers:
[docs/IMPLEMENTATION-0.3.8.md](docs/IMPLEMENTATION-0.3.8.md).

## The shield in 0.3.7

Holding DOWN blocks 85 % of incoming damage while the shield lasts, but the
shield cost 1.8 points per point of damage — a sword shattered it in four hits,
a bomb in two — and once spent it never came back for the rest of the round.

- **1.0 shield points per point of damage:** a sword takes 6 hits, a bomb 3, a
  pistol 12. It still shrinks per hit, as in the original.
- **Recharge:** 22 points per second after 2.5 s without a blocked hit; a
  broken shield can be raised again at 35 % (measured 4.1 s after the break).
- **Guard break:** 0.45 s stagger. The old code asked for 0.7 s and then
  overwrote it with the ordinary 0.22 s hit-stun, so the punish never happened.
- Blocked hits still deal 15 % chip damage, so a shield cannot stall a match.

Holding the shield against a sword-wielding CPU now survives 9.0 s instead of
7.4 s. Numbers: [docs/IMPLEMENTATION-0.3.7.md](docs/IMPLEMENTATION-0.3.7.md).

## Matches always end in 0.3.6

Some matches could not finish. Football had no match clock — a goal was the
only exit — so two passive local players sat at 0–0 indefinitely (measured:
still running at 300 s). Duel rounds had no time limit either, and a round only
ends in a K.O., so two evenly matched idle players looped forever.

- **Football:** a 120 s match clock. At 0:00 the score decides, a tie is a draw.
- **Duel:** a 90 s round clock. The fighter with more remaining health takes the
  round; within 2 % it is a draw. A `MAX_ROUNDS` cap guarantees termination.
- **Draws** pay 25 coins and leave wins, losses and streak untouched.
- The clock is drawn in the HUD and turns red under 10 s.

The road-map item that led here, "the economy is too slow", was **retracted**:
24 simulated matches give a 27.2 s average match, 70 coins, 9,257 coins/hour,
and the full 7,580-coin roster in 105 matches (~0.8 hours of play). No reward
value changed. Numbers: [docs/IMPLEMENTATION-0.3.6.md](docs/IMPLEMENTATION-0.3.6.md).

## Weapon balance in 0.3.5

The earlier "the wand is the outlier" conclusion was measured against an idle
opponent, which flatters homing weapons and punishes melee. Against an
engaged-but-evasive target the wand is the second *slowest* ranged weapon — and
the real outlier is the Energy Blade.

- **Energy Blade**: 21 dmg / 0.52 s (40.4 dps, 38 % ahead of every other melee
  weapon) → 18 dmg / 0.60 s (30.0 dps). Still the strongest melee weapon, just
  not by a third. 6.1 s → 7.1 s time-to-kill.
- **The CPU started unarmed in 44 % of matches** (131/300 measured), and an
  unarmed CPU re-arms from drops only 58 % of the time. Unarmed starts are now
  10 %, so most fights feature an actual weapon.

A test now enforces a 31 dps ceiling on melee weapons so neither can silently
regress. Numbers: [docs/IMPLEMENTATION-0.3.5.md](docs/IMPLEMENTATION-0.3.5.md).

## Weapon handling in 0.3.4

Ranged and thrown weapons deleted themselves: firing the last round replaced
the weapon with bare fists for the rest of the round, so a 960-coin boomerang
was **one throw** (0.2 s of held fire) and a 1,100-coin pistol was 2.7 s.

- **Magazines reload.** 1.6 s (boomerang) to 3.0 s (bomb) after the last round;
  the weapon is never taken away, the HUD shows `reload`, and an empty magazine
  cannot swing.
- **Drops need a deliberate press.** Walking over one used to swap your weapon
  with no input. Stand on it and **push DOWN** instead; the weapon you were
  carrying is left on the floor, so a swap is reversible.
- Sustained damage stays below melee, and time-to-kill barely moved, so this
  fixes the handling without making ranged weapons dominant.

Numbers and method: [docs/IMPLEMENTATION-0.3.4.md](docs/IMPLEMENTATION-0.3.4.md).

## Game tempo in 0.3.3

The game was reported as "too fast — the AI, my attacks, everything". It was not
a clock bug (the loop is a fixed 60 Hz accumulator driven by measured time); the
tempo really was high. Holding the one stick auto-attacks, so the weapon cooldown
is the game's speed, and the light weapons fired 3.5–4.6 times a second with a
50 ms wind-up.

- Attack cadence roughly halved: pistol 4.6 → 2.7/s, dual sabers 4.3 → 2.5/s,
  fists 3.5 → 2.2/s. Damage, reach and knockback are unchanged.
- Every swing now has a readable wind-up (50 → 100 ms before a hit is live).
- Walk speed 360 → 320 px/s and gentler acceleration for less twitch.
- The jump is deliberately untouched, so the 170 px platform routes still work.

Full numbers and method: [docs/IMPLEMENTATION-0.3.3.md](docs/IMPLEMENTATION-0.3.3.md).

## Playability fixes in 0.3.2

An independent review of 0.3.1 found five defects, two of them match-breaking.
All five are fixed in this build; the measurements are in
[docs/IMPLEMENTATION-0.3.2.md](docs/IMPLEMENTATION-0.3.2.md) and the
content/fidelity boundary is documented in
[docs/FIDELITY-AUDIT.md](docs/FIDELITY-AUDIT.md).

- **CPU ledge stall (critical).** The platform router rejected any drop that did
  not move the CPU horizontally toward the opponent, so on a side ledge it
  stood still and the round never ended. 31 of 120 seeded matches stalled;
  now 0 of 600.
- **Gravity OFF (critical).** The house rule removed gravity entirely, so one
  jump carried the fighter 1363 px above the arena and it never came down.
  It is now a floaty low-gravity rule (450 px/s² with air damping and a sky
  clamp): a full jump peaks 177 px and lands.
- **Hazard avoidance.** Lava beneath a solid floor no longer counts as lethal
  for a grounded CPU.
- **Knockback was cancelled.** The walk controller overwrote the shove within
  two frames, so hit impulses and dash releases did almost nothing. Hits now
  hold a 0.2 s impulse window that brakes at 1200 px/s²: fist 11→24 px,
  sword dash reach 119→238 px.
- **Stun locked steering.** Being hit now slows movement to 45 % instead of
  freezing it for the whole hurt window.
- **Downed fighters take half damage** while recovering, so a knockdown is a
  punish rather than an automatic kill.

Verified in CI ([run 40100593158](https://github.com/kb019063-hue/jarvis-v2/actions/runs/40100593158)):
84 tests pass, the APK assembles, and the regenerated screenshots are from the
new build.

## Playability fixes in 0.3.1

This pass addresses phone reports of passive close-range AI, repeated corpse falls, pumping camera zoom and central pits that made fighting awkward:

- Fixed an impossible fist-attack distance (body separation prevented the CPU entering its old attack range).
- CPU basic melee now engages at physical weapon range; gunners shoot even when the opponent is close or while repositioning. Difficulties use different attack cadences.
- Removed the ragdoll recreation path that could respawn a completed corpse at its death position.
- Camera freezes during K.O./result sequences, fits living fighters within a HUD/control-safe viewport and uses zoom hysteresis rather than chasing corpses.
- Rebuilt all ten arena layouts around continuous floors with grounded, same-level spawns. No central pit splits the fighting area; optional ledges sit toward the sides.
- Reset CPU route state and camera framing at each new duel round.
- Added tests that require actual CPU damage on every map, basic melee contact for every melee weapon, close-range gunfire, corpse removal, K.O. camera stability and viewport visibility at four aspect ratios.

See [the playability notes](docs/IMPLEMENTATION-0.3.1.md). This remains a test build; real-phone feedback is still needed.

## Reliability fixes in 0.3.0

- Projectiles resolve the nearest platform/fighter contact rather than platform list order.
- Vibration permission is declared in the manifest.
- Background/focus interruption pauses gameplay and clears held controls; return via Resume.
- Loop shutdown waits briefly for termination, never starts a second loop while the old one is alive, and reports surface errors rather than swallowing every failure.

## Validation

The repository currently contains **198 authored Robolectric test methods across seven suites** (194 also execute in the no-pixel headless mirror), plus a separate headless verification battery. Coverage spans combat, all weapon skills, CPU navigation, every arena, match/football timing and scoring, persistence, menus, multi-touch, rendering, gameplay timing, and the on-device diagnostics recorder. New audit regressions cover Daily Bounty lobby restoration/restarts, maximum custom-map round-trips and invalid geometry, successful double-flick/held-nudge evades and cancellation, Tesla Arc shield-break bookkeeping, active/idle display policy, SoundPool load completion, TTS language fallback, jump height/buffering/coyote time, allocation-free HUD/title text, Config B's 1P-only scope, once-per-round Burst Escape, Crown Rush K.O. attribution, corrupt preference ordinals, four-pointer 4P multi-touch, on-device frame telemetry, JSONL report export, adaptive render scale, skill input buffering, swept projectile clashes, and body-attached acid, frost, fire, paint, electrical, Void, plasma, explosive and sonic reactions—including shield/blade containment, one-event parry protection, cleansing and ragdoll rendering. See [`docs/DEVICE-VALIDATION.md`](docs/DEVICE-VALIDATION.md) for the physical-device soak protocol.

### Device diagnostics recorder (no ADB required)

`v0.3.32` adds an in-game **DIAGNOSTICS** button in Settings. Recording is optional and has no minimum length: tap **RECORD**, play for as long as comfortable, and tap **SAVE REPORT**. The app writes a `.jsonl` file to `Android/data/<package>/files/diagnostics/` — visible to file managers on Android 9 — and **SAVE REPORT** opens the system document picker so you can copy it to Downloads or Drive. The report contains device/build metadata, one row per 5-second `FrameHealth` window (including simulation/input, Surface-lock, Canvas-draw and Surface-post timing), durable-profile commit timing, and lifecycle/audio/touch/user-mark events. Commit that file under [`docs/device-reports/`](docs/device-reports/README.md) on `main` and tell the agent the path; the agent fetches `origin/main` and analyses it with `git show`. The older `adb logcat` / Perfetto path still works and is documented in [`DEVICE-VALIDATION.md`](docs/DEVICE-VALIDATION.md).

### Adaptive graphics quality & skill input buffering (0.3.33)

The first real-device report (a HUAWEI ANE-LX1 on Android 9) recorded ~23 game-loop frames/s and 100% loop work intervals over budget at 2280x1080; see [`docs/device-reports/ANE-LX1-20261026-analysis.md`](docs/device-reports/ANE-LX1-20261026-analysis.md). `v0.3.33` introduced **Settings → GRAPHICS: AUTO**. In v0.4.1, AUTO responds faster and requests scales of 1.00 / 0.82 / 0.66 / 0.55; HIGH, BALANCED and PERFORMANCE are fixed choices. Android can composite a smaller Surface buffer directly, avoiding a full-screen software blit; the old bitmap path remains a fallback. A 360-pixel-height floor protects small-screen labels. Logical coordinates, hitboxes and pointer maths are unchanged. Reduced tiers also thin background detail and costly impact effects. The player reports v0.4.1 feels smooth on AUTO; no later physical-device FPS measurement is available.

The same release fixes the reported "special skill button sometimes doesn't activate". A human skill press is now buffered for 0.45 s across hitstun, mantles, respawn protection and the end of cooldown, and retried every frame; the button shows **QUEUED** or **COOLDOWN 2.3s** instead of failing silently. New `skill_*` and `quality_auto_*` events appear in the JSONL report so the next soak can verify the fix. Full detail: [`docs/IMPLEMENTATION-0.3.33.md`](docs/IMPLEMENTATION-0.3.33.md).

### Combat feel & realism (0.4.0)

All 50 weapons now use eight visual weapon families with inertial follow-through, two-bone arms, weight transfer, tip trails and impact reactions. Hits add directional sparks, arcing damage numbers, material-pitched audio and a short cosmetic impact echo. K.O.s get contextual, tap-dismissible feedback rather than a slow-motion cutscene. Heat, combo breaks, last-stand breathing, near misses, surface marks, rare finishes and Quick Fight rivalry records are cosmetic; rewards fly to the HUD only when actually credited.

**Settings → COMBAT FEEL** controls realism, enemy attack tells and reduced effects. Realism and tells default on; Reduce Effects defaults off. The new hold is visual only: melee contact windows, existing hit-stop, damage, HP, movement, cooldowns and CPU difficulty remain unchanged. Instant CPU skills receive a cast-time tell, not a new delay. Details: [`docs/IMPLEMENTATION-0.4.0.md`](docs/IMPLEMENTATION-0.4.0.md). The v0.4.1 performance follow-up is documented in [`docs/IMPLEMENTATION-0.4.1.md`](docs/IMPLEMENTATION-0.4.1.md); the player later reported that AUTO feels smooth, without a new FPS recording.

### Camera and arenas (0.4.2–0.4.3)

The camera follows living fighters beyond arena edges and down pits, zooms out quickly when they separate and eases back in when they regroup. In v0.4.3 it zooms in closer for nearby fighters while retaining HUD/control-safe framing. All 36 curated arenas have symmetric wings, varied ledges, paired interactions and low-cost themed scenery. The original central routes and combat/CPU constants remain; the larger maps can naturally change how a fight plays out. The editor and football keep their previous geometry. Details: [`docs/IMPLEMENTATION-0.4.2.md`](docs/IMPLEMENTATION-0.4.2.md) and [`docs/IMPLEMENTATION-0.4.3.md`](docs/IMPLEMENTATION-0.4.3.md).

Android CI is configured to run the full deterministic headless battery, `assembleDebug`, `testDebugUnitTest`, and `lintDebug` against the API-24 minimum; publish rendered screenshots; and upload an installable APK. A green build is not a substitute for physical-device gameplay testing; touch feel, OEM audio/TTS, sustained performance and full original-game parity remain separate validation tasks.

## Build and test

There are two build paths, and the fast one does not need Android at all.

**Headless (no Gradle, no SDK, no device):**

```bash
tools/headless/bootstrap.sh   # once per fresh checkout: fetches a JRE, javac and android.jar
tools/headless/build.sh       # compile stubs, API check, game, probes and test sources
tools/headless/battery        # 49 deterministic probes against the real engine
tools/headless/parity-baseline # combat traces on identical neutral ground vs v0.3.33
```

The current run compiles the game with a 41-file `android.*` stub layer,
checks it against the real API 29 `android.jar`, builds all 57 top-level probe sources
in `tools/verify`, and typechecks the Robolectric sources. The full battery took
about 90 seconds in the audit sandbox. Screenshots can be rasterised without a device:

```bash
tools/headless/probe Shots /tmp/shots 1600 720
python3 tools/verify/render_menu.py /tmp/shots
```

`docs/HEADLESS.md` is the full procedure, including why `javac` 1.8 has to be run
out of `tools.jar` with `android.jar` as its boot classpath, what each stage
proves, and what this path cannot do (run Robolectric, build an APK). `prompt.md`
is the standing brief for future contributors.

**Android build — JDK 17 and the Android SDK (compileSdk 34):**

```bash
gradle assembleDebug
gradle testDebugUnitTest
```

No Gradle wrapper is committed. CI installs Gradle 8.7 and the SDK, then publishes `stick-duelist-<run>.apk`. The current version is `0.4.6`; local debug builds default to `versionCode 44` and CI APKs use `100000 + GITHUB_RUN_NUMBER`. CI verifies two separately assembled APKs share the pinned public test-signing certificate and use increasing version codes.

## Structure

```text
app/src/main/java/com/arena/duelist/
  MainActivity.java   activity, immersive fullscreen, TTS announcer, haptics, diagnostics export
  GameView.java       SurfaceView, fixed-step loop, multi-touch routing, frame telemetry + AUTO quality feedback
  FrameHealth.java    allocation-free frame telemetry; percentiles + simulation/lock/draw/post phases, GC/battery/thermal
  Diagnostics.java    JSONL soak recorder, event markers, app-specific file + SAF export
  TextBuf.java        reusable CharSequence labels for allocation-free HUD/menu text
  Game.java           screens, match flow, dual-path double-move Evasion & Perfect Dodge, Daily Bounty, Arms Race / Bomb Tag / Crown Rush / KOOUT / Party, Special Skill engine, Weapon Mastery, stage saws/lasers & 3-slot map editor
  Fighter.java        movement, 3 evasion techniques & ghost afterimages, Golden Fists & Mastery glints, skill dash cliff-brake & armor, thermal burn & frost, wind tunnels, smooth jump/mantle, attacks, shield
  Ragdoll.java        11-joint Verlet body, constraints and one-way safe collision
  Weapons.java        50 weapon definitions (including Tesla Cannon & Vortex Blade), icons and skill descriptions
  Projectile.java     thrown/projectile state, arc-lightning, gyro vortex discs, rockets, potions, meteors, auto-turrets, ricochet chakrams, tethers
  Maps.java           36 arenas + custom arena serializer, patrolling Plasma Sawblades, cycling Plasma Laser Gates, skill pylons, shock bumpers, portals, wind zones, conveyors
  Football.java       ball physics, contacts, power kicks, goals and pitch rendering
  Cpu.java            5-tier tactical AI (EASY..IMPOSSIBLE, tactical Phantom Roll / Air-Dash evasion, 50-weapon skill spacing, Plasma Laser & Sawblade timing, Bomb Tag chase/kite, parries, micro-guards)
  Particles.java      combat and movement effects with an adaptive live particle budget
  Painter.java        Canvas drawing helpers
  SoundFx.java        packaged SoundPool sound effects
  Profile.java        coins, XP/levels, 50-weapon Mastery XP, 12 achievements, Daily Bounty & daily streak, back gear, 3-slot custom maps & records
app/src/test/java/com/arena/duelist/    Robolectric suites (run in CI)
tools/verify/                          57 top-level headless probe sources (49 in the battery)
tools/headless/                        bootstrap, build, stubs, JUnit fakes, battery
```

## Remaining parity work

- [ ] Side-by-side visual, animation and physics tuning against a selected current-version reference
- [ ] Full 66-weapon / 46-arena roster volume (currently at **50 weapons** / **36 curated arenas**)
- [x] 3–4 player local party matches (`4P FFA`, `2V2 TEAM`, `3P FFA` with 4 corner joysticks)
- [x] `Arms Race` (`ARMS`), `Bomb Tag` (`TAG`), Sumo `KOOUT` Ring-Out & `Crown Rush` (`CROWN`) objective minigames
- [x] Football category: independent CPU/local implementation
- [ ] Reference-verified football fidelity and additional original modes
- [x] In-game Custom Map Editor (3 independent custom slots, 12 brushes including patrolling plasma sawblades, cycling plasma laser gates, skill pylons, shock bumpers, mirrored warp portals & 6 themes)
- [x] Player Progression, Rank XP, Per-Weapon Mastery Ranks (`Bronze`/`Silver`/`Gold`), Daily Bounty Bout, 12 Achievements, Daily Login Rewards & 3-Tier Wardrobe (Skins, Headgear, Wings & Back Gear)
- [ ] Wi-Fi/LAN multiplayer
- [ ] Physical-device gameplay/performance validation (in-app recorder, JSONL export and soak protocol are ready in `docs/DEVICE-VALIDATION.md`; reports go in `docs/device-reports/`)
- [ ] Production signing, store assets and release hardening

---

Not affiliated with Neron's Brother. No assets from the original game are used.
