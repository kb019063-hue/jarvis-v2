# Combat Feel Proposal — "Project MOMENTUM"

**Status:** DESIGN ONLY. Nothing here is implemented. This document exists so we agree on what "exciting" means before a single line of animation code is written.
**Your brief, in your words:** *"They keep killing me, like shooting me… I sometimes kill them though so I'm not asking you to nerf them because even after I kill them, I don't feel excited. And their animation and their movement needs improvement too."*

---

## 0. The diagnosis

You are not asking for easier enemies. You are describing three different missing things:

1. **Input trust.** "The special skill button sometimes doesn't activate." — That was a real bug and is **already fixed in v0.3.33** (0.45 s input buffer, QUEUED / COOLDOWN feedback, deliberate drag threshold). This proposal does not touch it again.
2. **Impact.** Nothing escalates. A jab and a match-ending blow produce the same little spark and the same "K.O." text. Winning is a noun, not an event.
3. **Life.** The fighters read as moving stick-figure poses rather than bodies with weight. Movement is functional, not expressive.

So the goal is not "more damage" or "more effects". The goal is **contrast**: quiet moments vs. loud moments, stillness vs. snap, ordinary hits vs. a finisher. Below is a concrete, buildable design.

---

## 1. Pillar A — IMPACT (what a hit feels like)

Every landed hit currently costs about the same amount of attention. We make damage *legible*.

| Element | Design |
|---|---|
| **Weighted hit-stop** | Freeze frames scale with the blow: 25 ms jab → 55 ms medium → 90 ms heavy → 120 ms shield break / K.O. The existing `hitStop` becomes a curve, not a constant. |
| **Directional kick** | `shake` gets a direction. A hit from the left pushes the camera right and tilts the frame 1–2°. Big hits also punch `zoom` in by ~4 % for 0.12 s then ease back. |
| **Impact language** | Three tiers of the same vocabulary: **spark flecks** (light), **radial streak burst + expanding ring** (medium), **white frame flash + radial speed-lines + debris** (heavy). Colour is weapon-tinted. |
| **Damage numbers** | Small arcing numbers that fly off the victim, sized and coloured by weight (grey 8–14, gold 15–29, red 30+). They live in the existing pooled `Particles` system — no per-hit allocations. |
| **Hit-confirm sound** | The existing 7 SoundPool samples get pitch/rate variation by weight, and distinct layers for shield-break, parry and armour. A parry gets a bright metallic *ting*; a shield break gets a glassy shatter. |
| **Micro-haptics** | `host.vibrate()` is graded too (6 / 14 / 28 ms) instead of one blunt buzz. |

**Why this matters:** it makes the CPU's shooting readable. Today a hit is a health-bar change; afterwards it will be a physical event you can *see coming* and *feel landing* — on both sides.

---

## 2. Pillar B — THE FINISH (why a kill should feel good)

This is the direct answer to *"even after I kill them, I don't feel excited"*.

**The K.O. sequence (~1.1 s, all in-engine, no video):**

1. **The freeze.** On the killing blow: 120 ms of near-zero time (`timeScale = 0.05`), white frame flash, heavy hit-stop, hard zoom onto the loser.
2. **The fall.** Time eases 0.05 → 0.35 → 1.0 over ~0.7 s while the ragdoll launches. The camera tracks the body with a slight overshoot. Motion streaks follow the arc.
3. **The stamp.** A typographic **K.O.** slams in from 180 % scale with a shadow, plus the weapon name and a grade (below). The screen desaturates around a coloured vignette for the rest of the beat.
4. **The call.** A new short stinger (synth hit + riser) and, when voice is on, a TTS callout: *"Finish!"*, *"Demolished!"*, *"Untouchable!"*.
5. **The reward.** Coins and XP physically fly from the impact point into the HUD counters, the combo tally multiplies, and the winner holds a 0.5 s **victory pose** (weapon raised, cape flare) before the result screen appears.

**K.O. grades** — computed from the fight state, so each kill has a story:

| Grade | Condition |
|---|---|
| **CLEAN** | Plain K.O. |
| **BRUTAL** | ≥ 3-hit combo, or > 45 % of max health in the last 2 s |
| **SAVAGE** | Shield break into K.O., hazard/environment kill, or a K.O. from ≥ 1.5× weapon reach |
| **PERFECT** | Round won without taking damage |
| **COMEBACK** | Won from below 25 % health |

The grade is announced, shown on the result screen, and feeds a new **best-KO record** in the profile. That gives you a reason to chase a better kill, not just a win.

**Grade escalation is cosmetic only** — no extra damage, no balance change.

---

## 3. Pillar C — BODY (animation & movement)

This is the biggest craft item. It is procedural (the game already draws fighters from code, no sprites), so it stays small in APK size.

**Attack animation — three phases instead of one pose:**
- **Anticipation (60–110 ms):** wind-up. The weapon pulls back, the torso coils, the head tracks the target, a faint telegraph glow appears on the weapon arc.
- **Strike (50–90 ms):** fast snap. A **blade ribbon** (a tapered, fading quad along the swing path) replaces the current static line — you see the arc the weapon travelled.
- **Recovery (100–180 ms):** follow-through, weight settle, weapon returns. Heavy weapons recover slower; light weapons recover fast.

**Locomotion:**
- Proper **run cycle** with foot plants, alternating arm swing, head bob and weapon sway. Currently movement is a lean; we add a phase-driven gait so speed is visible in the body.
- **Squash & stretch**: 4–7 % vertical squash on landing (dust puff + tiny camera dip), stretch on jump apex, recoil compress on heavy swings.
- **Acceleration curve**: 3-frame ramp-in / 5-frame ramp-out on ground movement; air control at ~65 % authority; preserved coyote time and ledge mantle from v0.3.31.
- **Dash / dodge afterimages**: 3–5 ghost poses with decaying alpha along the dash path, plus a thin speed trail.
- **Wall & ledge**: wall-slide pose, ledge-vault hand plant, landing roll on high falls.

**Secondary motion:**
- Cape / scarf / hair uses a small verlet chain driven by velocity and a light wind (there is already `stepScarf()` to extend).
- Idle: subtle breathing, weight shift, occasional blink and weapon idle sway, so a standing fighter is never a frozen sprite.

**Reactions:**
- Light hit = flinch (head snap, shoulder recoil); heavy hit = full knockback arch with trailing limbs; shield break = stagger-back with spark shower; parry = sharp guard rebound.

---

## 4. Pillar D — TENSION (so the CPU shooting you is drama, not noise)

You said they keep killing you by shooting you. We do **not** nerf them — we make the danger readable and give you a comeback tool.

- **Incoming-shot telegraph.** When a hostile projectile will reach you within ~0.35 s, a thin warning line and a soft **"INCOMING"** tick appear. You can react; a random death becomes a missed dodge.
- **CPU wind-up tell.** Before a heavy attack or skill, the CPU's weapon gets the same telegraph glow as yours. Fair information, no stat changes.
- **Perfect Dodge → OVERDRIVE.** The existing perfect-dodge check grants a 2.5 s **OVERDRIVE** state: gold aura, faster skill cooldown, +12 % damage, and an announcer line. Skillful defence becomes offence.
- **Low-health drama.** Below 25 % HP: pulsing red vignette, heartbeat SFX, slightly stronger hit-stop on your own hits, and the **COMEBACK** K.O. grade becomes available.
- **Combo rank.** The existing combo counter grows into on-screen rank text — `NICE / BRUTAL / SAVAGE / UNTOUCHABLE` — with rising SFX pitch. It resets with a satisfying *clunk* when the combo breaks.

---

## 5. Pillar E — READABILITY (small, cheap, high value)

- Every state change gets exactly one clear cue: shield up (rim flash), shield broken (shatter), skill ready (gold pop + chime — already in 0.3.33), ammo reload (sweep), hazard imminent (rim pulse).
- A **Settings → "Reduce effects"** toggle scales down flashes, shake and slow-motion for players who dislike them or get motion sick. Accessibility, not an afterthought.
- All new effects use the pooled `Particles` and preallocated `TextBuf` — the `AllocAudit` gate (title ≤ 32 B/frame, duel ≤ 64 B, 4P ≤ 128 B) must stay green.

---

## 6. Suggested build order & scope packages

| Package | Contents | Risk | Effort |
|---|---|---|---|
| **A — JUICE** | Pillars A + B + E (impact, K.O. sequence, grades, reward flight, victory pose, reduce-effects toggle) | Low — additive, no physics/balance changes | Small |
| **B — FEEL** | A + Pillar C (animation & movement: three-phase attacks, run cycle, squash/stretch, trails, afterimages, reactions) | Medium — touches `Fighter.draw` and movement | Medium |
| **C — MOMENTUM** | B + Pillar D (telegraphs, Overdrive, low-health drama, combo ranks) | Higher — new states, must be balance-checked with `Balance` / `Sweep` | Large |
| **STAGED (recommended)** | Ship **B** first as `0.4.0`, then **C** as `0.4.1` after you play B on the phone | Keeps each release reviewable | Two steps |

**My recommendation: STAGED.** Your two explicit complaints — "killing doesn't feel exciting" and "animation/movement needs improvement" — are both fully answered by **B**. Pillar D changes how the game *plays*, which deserves a separate round after you've felt B.

Each package would ship with: new headless probes (deterministic state-machine tests for hit-stop tiers, KO grade classification, animation phase timing, Overdrive duration), `AllocAudit` still green, `Fuzz` / `Sweep` / `Balance` unchanged, and a fresh on-device re-soak to confirm the extra effects don't cost frame time.

---

## 7. What I need from you

Before writing any of this code, please pick:

1. **Scope** — A / B / C / STAGED.
2. **Visual flavour** — Cinematic & brutal / Arcade neon / Comedic & cartoon / Keep the current look, just more punch.
3. **K.O. treatment** — always full slow-motion / only on BRUTAL+ grades / short flash, no slow-motion / a Settings toggle.
4. **Difficulty stance** — purely cosmetic (no balance changes) / add player Overdrive + CPU telegraphs / something else.

There is also a companion question in the chat UI so you can just click your choices. Once those are locked, I'll turn this into an implementation plan and build it on this branch.
