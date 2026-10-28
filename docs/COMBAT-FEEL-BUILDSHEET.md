# Combat Feel — Build Sheet (v2 itemised)

**Status:** Approved design snapshot. v0.4.0 implements this track, including the chosen optional items; see [`IMPLEMENTATION-0.4.0.md`](IMPLEMENTATION-0.4.0.md) for what shipped and the no-timing-change adaptations. The recommendations and questions below are preserved as historical design context.

**How to use this:** reply with item IDs. e.g. *"Keep A1–A5, B1–B4, C1–C2, E1. Drop C3, C4, D3. Make B1 shorter. Add F2."* Anything you don't mention stays at its default. Every item is independently switchable at build time, so we can also ship a subset and add more later.

**Defaults:** ✅ = in my recommended build · ○ = optional, off unless you ask.

> **Update after the realism request:** I read `Fighter.java` and found that a lot of section A already exists in primitive form — three-phase swings, a 5-sample slash ribbon, a walking gait, landing squash, breathing, Verlet scarf physics, an 11-joint ragdoll, and **swept-arc blade hit detection with weapon mass**. So A1/A2/A3/A4/A6/A7/A8 are **upgrades, not greenfield additions**. The new **section G (REALISM)** replaces the scripted angle offsets with a real spring-driven, two-bone, kinetic-chain weapon rig. See [`REALISM-DESIGN.md`](REALISM-DESIGN.md). Section G supersedes the mechanical parts of A1, A2, A3, A4 and A8 — it does **not** double the work.

---

## A. BODY — animation & movement (your explicit ask)

This is the biggest chunk. It is 100 % procedural: no sprites, no new art style, no new assets.

| ID | What you'd actually see / feel | Tweak knob | Default |
|---|---|---|---|
| **A1** | **Three-phase attacks.** Every swing now has a wind-up (weapon pulls back, torso coils), a fast snap, and a recovery where weight settles. Heavy weapons recover slower; fists snap back fast. | Phase durations: 60–110 ms / 50–90 ms / 100–180 ms | ✅ |
| **A2** | **Weapon ribbons.** A tapered, fading streak follows the *actual arc* the weapon travelled, instead of today's static line. Colour = weapon tint. | Trail length, opacity, taper | ✅ |
| **A3** | **Run cycle + momentum.** Alternating foot plants, arm swing, head bob and weapon sway. Acceleration ramps in over ~3 frames and out over ~5; air control ~65 % authority. Today movement is just a lean — afterwards you can *see* speed in the body. | Gait speed, ramp lengths, air authority | ✅ |
| **A4** | **Squash & stretch.** 4–7 % vertical squash on landing (with a dust puff and tiny camera dip), stretch at jump apex, recoil compress on heavy swings. | Amount, dust count | ✅ |
| **A5** | **Dash afterimages.** 3–5 fading ghost poses along the dash path + a thin speed trail. Makes evasion feel fast instead of teleporty. | Ghost count, fade time | ✅ |
| **A6** | **Idle life.** Breathing, weight shift, occasional blink, weapon idle sway. A standing fighter is never a frozen drawing. | Subtlety (can be dialled to almost invisible) | ✅ |
| **A7** | **Secondary motion.** Cape / scarf / hair as a small physics chain driven by velocity (extends the existing `stepScarf()`). | Stiffness, wind | ✅ |
| **A8** | **Hit reactions with variants.** Light hit = head-snap flinch; heavy = full knockback arch; shield break = stagger-back; parry = sharp guard rebound. Several variants chosen from impact vector + weapon, so they don't repeat predictably. | Variant count | ✅ |

**Risk:** medium — this rewrites `Fighter.draw()` and part of movement. Mitigated by keeping all gameplay numbers (hitboxes, damage, speeds, timings) untouched; only the *pose* changes.

---

## B. IMPACT — hits that are never identical

No canned hit animation. Everything is generated from the real physics of the blow.

| ID | What you'd actually see / feel | Tweak knob | Default |
|---|---|---|---|
| **B1** | **Graded hit-stop.** Freeze frames scale with the blow: 25 ms jab → 55 ms medium → 90 ms heavy → 120 ms shield break / K.O. Today it's a flat value. | All four durations (you said "maybe shorter" — easy to halve) | ✅ |
| **B2** | **Directional camera kick.** Shake pushes *away* from the hit side, with a 1–2° frame tilt on heavy blows and a tiny zoom punch. Because the vector comes from the hit, no two feel the same. | Shake strength, tilt, zoom | ✅ |
| **B3** | **Procedural sparks + damage numbers.** Fleck count, spread, speed and colour derive from the real hit vector, weapon tint and victim velocity. Damage numbers arc off along the impact normal (grey / gold / red by weight). | Particle count, number size | ✅ |
| **B4** | **Graded sound + haptics.** Existing 7 SoundPool samples get pitch/rate variation by weight; distinct layers for parry and shield break; vibration 6 / 14 / 28 ms instead of one blunt buzz. | Pitch range, vibration ms | ✅ |
| **B5** | **"Never repeat" rule.** A deterministic variant selector guarantees two consecutive hits on the same fighter never use the same reaction/spark pattern. This is the anti-boring mechanism. | Variant pool size | ✅ |

**Risk:** low — additive, uses the existing pooled `Particles` and `TextBuf`. `AllocAudit` budgets must stay green.

---

## C. K.O. — a consequence, not a cutscene

You said no cinematic finisher for now. So there is **no slow-motion, no full-screen K.O. stamp, no victory pose loop, no interruption longer than ~0.12 s.**

| ID | What you'd actually see / feel | Tweak knob | Default |
|---|---|---|---|
| **C1** | **One short freeze** (~120 ms) on the killing blow — a punctuation mark, not a pause. | Duration (can be 0) | ✅ |
| **C2** | **Physics-driven launch.** The ragdoll impulse is amplified and rotated by the *actual* killing-blow vector, so the body flies differently every time. Plus a shockwave ring and extra debris at the contact point. | Launch multiplier, debris count | ✅ |
| **C3** | **One-line contextual callout.** Text assembled from what happened, not a fixed list: e.g. *"Spear · 4-hit combo"*, *"Shield break"*, *"Edge guard"*. Skippable by any tap, never blocks input. | On/off, how chatty | ○ |
| **C4** | **Reward flight.** Coins/XP visibly travel from the impact point into the HUD counters over ~0.4 s. That's the "you earned something" beat, without stopping play. | Flight time | ✅ |
| **C5** | **Rare special finish** (e.g. only on a 5+ combo or a perfect round): a slightly bigger ring + a single announcer line. Never on an ordinary kill. | Threshold | ○ |

**Risk:** low. C3/C5 are optional — if you think even a text line would get repetitive, drop them and keep only C1/C2/C4.

---

## D. MOMENTUM — visible, but zero stats

This is the part that makes killing feel good *before* it happens. **No damage, speed, cooldown or HP change.**

| ID | What you'd actually see / feel | Tweak knob | Default |
|---|---|---|---|
| **D1** | **Heat state (0–100).** Rises when you land hits, dodge, parry or break a shield; decays when you take damage or stall. Purely a visual value. | Rise/decay rates | ✅ |
| **D2** | **Cosmetic escalation.** At high heat: thicker weapon trail, subtle aura, footstep sparks, more aggressive *looking* posture, announcer pitch rises. Your fighter looks "on fire" when you're playing well. | Intensity | ✅ |
| **D3** | **Combo readout** that grows with the streak and breaks with a satisfying *clunk* when the combo ends. | Size, position | ✅ |
| **D4** | **Rivalry tag.** The CPU that keeps beating you gets tracked head-to-head (wins/losses against that specific weapon + difficulty). Beating it after a losing streak earns a short contextual line. Meaning without a cutscene. | On/off, streak threshold | ○ |

**Risk:** low. D4 touches `Profile` persistence; D1–D3 are in-memory cosmetic state.

---

## E. READABILITY — the part you asked me to include

Still **zero balance changes**. This is pure information so that being shot feels *learned* rather than *random*. Nothing here touches damage, HP, AI decision-making, cooldowns or weapon stats.

| ID | What you'd actually see / feel | Tweak knob | Default |
|---|---|---|---|
| **E1** | **CPU wind-up tell.** Before a heavy attack or skill, the CPU's weapon gets the same faint telegraph glow/arc that yours gets from A1. You get ~100 ms of warning — enough to react, not enough to make the CPU passive. | Glow intensity, lead time | ✅ (on) |
| **E2** | **Incoming-shot warning.** When a hostile projectile will reach you within ~0.35 s, a thin line/tracer appears on its path plus a soft tick. A random death becomes a missed dodge you can learn from. | Lead time, tracer opacity | ✅ (on) |
| **E3** | **Settings toggle** — "Read enemy attacks" (default ON), plus a general **"Reduce effects"** toggle that scales down shake/flash/particles for comfort or motion sickness. | Default on/off | ✅ |

**Important:** the CPU still shoots exactly as often and hits exactly as hard. We only *show* you the information earlier. If that still feels like too much hand-holding, set the default to OFF or drop E2 and keep only E1.

**Risk:** low. E1/E2 are draw-only; E3 is a `Profile` boolean.

---

## F. Bonus ideas — cheap, high-variety, pick any

| ID | Idea | Default |
|---|---|---|
| **F1** | **Weapon-specific K.O. flourish.** Gun kill leaves a brief smoke ring; hammer leaves a short impact decal on the ground; energy blade leaves a fading plasma scorch. Purely cosmetic, ~1 s, different per weapon. | ○ |
| **F2** | **Near-miss "graze" spark.** When a shot passes within ~20 px of you, a tiny spark + a soft *whiff* sound. Makes almost-dying feel close instead of invisible. | ○ |
| **F3** | **Surface impact marks.** Heavy hits near a wall/ground leave a temporary scorch/crack that fades in ~2 s. The arena starts telling the story of the fight. | ○ |
| **F4** | **Crowd-free announcer escalation.** The TTS announcer's lines get shorter and more urgent as your combo grows (no new audio assets, just line selection + pitch). | ○ |
| **F5** | **"Last stand" visual.** Below 25 % HP: a subtle pulsing vignette and heavier breathing pose. Cosmetic only — no comeback damage bonus. | ○ |

---

## G. REALISM — the sword (and every weapon) as a physical object

You added: *"I also want realisticness… How the sword currently swings etc."* This is the newest requirement and it changes the animation work at the root. Full detail in [`REALISM-DESIGN.md`](REALISM-DESIGN.md); short version below.

**The core problem:** in `poseNow()` the sword is one rigid radius from the shoulder, and its angle is a direct `smoothstep` of time. No elbow, no wrist, no mass, no inertia, no overshoot, no kinetic chain — and all 50 weapons share that same formula with different constants. That is why it feels fake.

| ID | What changes | Default |
|---|---|---|
| **G1** | Two-bone arm IK — shoulder → elbow → wrist, real bend, wrist angle separate from blade angle | ✅ |
| **G2** | Inertial blade spring — lags on wind-up, overshoots 8–15° on strike, settles with a damped wobble; mass derived from existing `Def.damage/cooldown/reach` | ✅ |
| **G3** | Kinetic chain — phase-lagged foot plant → hips → torso → shoulder → elbow → wrist, with off-hand counter-rotation | ✅ |
| **G4** | 8 weapon-family cut arcs (diagonal cut, draw-cut, thrust, polearm slide, overhead committed, flexible delayed head, twin/spin, ranged draw-recoil) covering all 50 weapons from one system | ✅ |
| **G5** | Blade flex + impact bite — on a hit the blade decelerates sharply; on a whiff it overshoots further; brief vibration | ✅ |
| **G6** | Weight transfer & footwork — feet plant on committed swings, hips shift, airborne swings have no plant | ✅ |
| **G7** | Conservation / recoil — small opposite body impulse scaled by weapon mass | ✅ |
| **G8** | Real guard stances + smooth idle → guard → swing → recover transitions | ✅ |
| **G9** | Parry / clash physics — blades deflect along the contact normal with mass-ratio rebound | ✅ |
| **G10** | Slash ribbon v2 — follows the real spring tip path with taper, edge highlight, speed-based opacity | ✅ |
| **G11** | *(optional)* Surface-aware foot plant on slopes / ledges | ○ |
| **G12** | *(optional)* Air-compression streak at the tip on very fast swings | ○ |
| **G13** | *(optional)* Fatigue pose after many consecutive swings (cosmetic) | ○ |
| **G14** | *(optional)* Material-based sound — `ting` for blades, `thud` for blunt, whoosh pitch from real tip speed | ○ |

**Hard constraint:** realism is visual/physical, **not** a gameplay change. Hit windows (`meleeActive()`), swept-arc hit detection, damage, reach, cooldowns, movement speeds and CPU behaviour stay exactly as they are. The spring is tuned so the blade still sweeps the same world region on the same frame — it just *looks* like it has mass. Making recoveries longer would effectively nerf you, which you said you don't want.

**Risk:** medium-high — this rewrites the core pose function. Mitigated by a new `RealismAudit` probe that pins the hit-window alignment, bounded overshoot, all-50-weapon finiteness, and unchanged `Fuzz`/`Sweep`/`Balance` results.

---

## My recommended default build

**A1–A8, B1–B5, C1/C2/C4, D1–D3, E1–E3, G1–G10** — all of A, B, the short K.O. reaction, the visual momentum layer, readability, and the realism rig. Optional extras (C3, C5, D4, F1–F5, G11–G14) left out for now. You said you like them all, so I can also include the ○ items if you want — just say so.

That is a focused single release, `v0.4.0`, with:

- no slow-motion cutscene,
- no balance change,
- current art style intact,
- nothing that repeats the same animation twice,
- nothing that stops play for more than ~0.12 s.

**Cut it down if you want:** the leanest useful version is **G1/G2/G5 + A3, B1–B3, C1/C2, E1** — the inertial blade, impact bite and hit-stop, with readability. That's roughly a third of the work and already fixes "the sword swing looks fake".

---

## What I need from you

Tell me your edits in item IDs. Anything you don't mention stays at its default. Then I'll build it, validate with the full headless battery, and ship an APK so you can feel it before we tune anything.

I will not write code until you confirm.
