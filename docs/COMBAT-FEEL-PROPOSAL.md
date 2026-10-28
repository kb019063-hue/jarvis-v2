# Combat Feel Proposal — "Project MOMENTUM", v2

**Status:** Approved design snapshot. v0.4.0 implements this track, including the chosen optional items; see [`IMPLEMENTATION-0.4.0.md`](IMPLEMENTATION-0.4.0.md) for what shipped and the no-timing-change adaptations. The recommendations and questions below are preserved as historical design context.

**Your brief:** *"They keep killing me, like shooting me… I sometimes kill them though so I'm not asking you to nerf them because even after I kill them, I don't feel excited. And their animation and their movement needs improvement too."*

---

## 0. What your answers ruled out

| Question | Your answer | Consequence |
|---|---|---|
| Scope packages | "None of these" | One focused plan, not a bundle menu. |
| Visual flavour | "Keep the current one" | **No new art direction.** Work inside today's stick-figure look. |
| K.O. treatment | "No (for now)… it could be boring" | **No cinematic finisher, no slow-motion cutscene.** A canned celebration repeated 30 times would be the new boring thing. |
| Pillar D / balance | "None" | **No Overdrive, no new stats, no difficulty changes.** Purely cosmetic and responsive. |

The v3.33 fixes (adaptive graphics, skill input buffering) also mean we no longer need to solve "the button doesn't work" here.

---

## 1. The pivot: excitement must be *emergent*, not *scripted*

Your K.O. objection is the key insight. A fixed 1.1 s freeze → slow-mo → stamp → victory pose would feel great twice and then become wallpaper — exactly the "boring" you're complaining about. Same for a single victory animation.

So the new rule:

> **Never show the same reaction twice in a row. Never stop the game to celebrate. Every bit of excitement must be a visible consequence of what YOU just did.**

That means the update is not a "K.O. cutscene". It is a **feel system**: the fighters become expressive, hits become physical and variable, and your own momentum becomes visible while you play. The joy comes from *control and variety*, not from watching a replay.

---

## 2. The single plan — four workstreams, no cutscene, no balance changes

### 2.1 LIVING BODIES (your explicit ask: animation + movement)

Procedural, within the existing stick-figure art style. No sprites, no new assets.

**Attacks get three phases instead of one static pose**
- **Anticipation** (60–110 ms): weapon coils back, torso twists, head tracks the target. A faint arc on the weapon shows the incoming swing.
- **Strike** (50–90 ms): fast snap with a **tapered blade ribbon** along the actual travelled arc (not a static line).
- **Recovery** (100–180 ms, scaled by weapon weight): follow-through and weight settle.

**Movement gets weight**
- A real **run cycle**: alternating foot plants, arm swing, head bob, weapon sway. Speed becomes visible in the body.
- **Squash & stretch** on jump apex, landing (with dust puff and a tiny camera dip), and heavy recoil.
- **Momentum curves**: short ramp-in/ramp-out on ground acceleration, ~65 % air authority, preserved coyote time and ledge mantle.
- **Dash afterimages**: 3–5 fading ghost poses along the dash path + a thin speed trail.
- **Idle life**: breathing, weight shift, occasional blink, weapon idle sway — a standing fighter is never frozen.

**Secondary motion & reactions**
- Cape / scarf / hair as a small verlet chain driven by velocity (extends the existing `stepScarf()`).
- Light hit = head-snap flinch; heavy hit = full knockback arch; shield break = stagger-back; parry = sharp guard rebound. Each has several variants chosen from the impact vector and weapon, so they don't repeat predictably.

### 2.2 HITS THAT ARE NEVER IDENTICAL

No canned hit animation. Every impact is generated from real fight state:

- **Graded hit-stop** (25 / 55 / 90 / 120 ms) driven by damage, weapon weight and whether the hit ended a combo.
- **Directional camera kick** — shake pushes away from the hit side, with a 1–2° frame tilt on heavy blows. No two vectors are the same.
- **Procedural sparks** — fleck count, spread, colour and speed derive from the actual hit vector, weapon tint and victim velocity. A jab and a launcher look physically different.
- **Damage numbers** that arc off along the impact normal, sized/coloured by weight (grey / gold / red).
- **Sound + haptics graded the same way** (pitch by weight, 6/14/28 ms vibration), reusing the existing 7 SoundPool samples.

Because it is all derived from the physics of the hit, it stays fresh — which is the opposite of a repeated animation.

### 2.3 K.O. AS A CONSEQUENCE, NOT A CUTSCENE

Honouring your "no for now" on the cinematic. No time dilation, no full-screen stamp, no victory pose loop.

- **One short freeze** (~120 ms, existing `hitStop` mechanism) — a punctuation mark, not a pause.
- **A bigger physical reaction**: the ragdoll impulse is amplified and rotated by the killing blow's actual vector, so the body flies differently every time. Extra debris + a shockwave ring at the contact point.
- **A one-line contextual callout**, assembled from what happened, not from a fixed list: weapon name + how it ended (e.g. *"Spear · 4-hit combo"*, *"Shield break"*, *"Edge guard"*). Only on text, never blocking input, and skippable by any tap.
- **Reward flight**: coins/XP visibly travel from the impact point into the HUD counters. That's the "you earned something" beat, and it takes 0.4 s without stopping play.

If this still feels flat to you after playing, we can *then* discuss a grade system or a rare special finish — but only for exceptional kills, never every kill.

### 2.4 MOMENTUM YOU CAN SEE (purely visual, zero stats)

This is the part that makes killing feel good *before* the kill happens.

- A **visual heat state** (0–100) rises when you land hits, dodge, parry or break a shield; decays when you take damage or stall. It changes only cosmetics: weapon trail intensity, a subtle aura, footstep sparks, fighter posture.
- At high heat your fighter visibly moves with more snap (trail thicker, recovery slightly more aggressive *visually*), and the announcer's pitch rises. **No damage / speed / cooldown change.**
- A **combo readout** that grows with the streak and breaks with a satisfying *clunk*.
- A small **rivalry tag**: the CPU that keeps beating you gets tracked head-to-head (wins/losses against that specific weapon+difficulty). Beating it after a losing streak earns a short contextual line. Meaning without a cutscene.

### 2.5 READABILITY (optional, off by default)

You said "None" on balance, so this is **not** in the default build. If you ever want it: a thin telegraph glow on CPU wind-ups and incoming-shot warning lines — pure information, zero stat changes. It would be a Settings toggle, not a mechanic. Say the word and I'll add it; otherwise I leave it out.

---

## 3. What is explicitly OUT of this plan

- ❌ Any damage, HP, cooldown, AI difficulty or weapon stat change. **No nerfs, no buffs.**
- ❌ Slow-motion K.O. cutscene, victory pose loop, full-screen "K.O." stamp.
- ❌ New art style, new characters, new modes, new music assets.
- ❌ Anything that stops play for more than ~0.12 s or blocks input.
- ❌ Anything that requires you to watch the same animation twice.

---

## 4. Where it lands in the code

| Area | File | Nature of change |
|---|---|---|
| Fighter pose / phases / gait / reactions | `Fighter.java` | Procedural pose state machine, no new allocations |
| Movement curves, landing, dash trails | `Fighter.java`, `Game.java` | Velocity-driven cosmetic state |
| Weapon ribbons, ghost poses | `Fighter.java`, `Painter.java`, `Weapons.java` | Reuse existing `drawPath` / pooled scratch |
| Graded hit-stop, directional shake | `Game.java` (`hitStop`, `shake`), `GameView.java` | Curve + vector instead of a scalar |
| Procedural sparks / damage numbers | `Particles.java` (pooled) | Extend `sparks` / `floatText` with a variant parameter |
| Heat / combo / rivalry cosmetics | `Game.java`, `Profile.java` | New purely-visual counters + persisted head-to-head record |
| Announcer lines | `MainActivity.java` (TTS), `SoundFx.java` | Contextual one-liners, rate-limited |
| Optional "reduce effects" toggle | `Profile.java`, `Game.java` settings | Accessibility; off by default |

Everything must stay inside the existing `AllocAudit` budgets (title ≤ 32 B/frame, duel ≤ 64 B, 4P ≤ 128 B) and use pooled `Particles` / `TextBuf`. New headless probes will pin the pose-phase timing, hit-stop tiers, heat decay and the "no two consecutive identical reactions" rule deterministically; `Fuzz`/`Sweep`/`Balance` must stay unchanged.

---

## 5. The one decision I need

This is a focused, single-release plan: **living animation + variable impacts + consequence-driven K.O.s + visible momentum — no cutscene, no balance changes, current art style.**

- If you say **"build it"**, I implement it as `v0.4.0` on this branch, validate with the full headless battery, and ship an APK so you can actually feel it before we tune anything.
- If you say **"simpler"**, I cut §2.4 (heat/rivalry) and ship only §2.1–2.3 — the pure animation + impact update.
- If you say **"different"**, tell me what "exciting" looks like to you — a game, a moment, a feeling — and I'll redesign around that instead of guessing.

I am not writing any of this code until you agree.
