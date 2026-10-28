# Realism Design — how the sword (and every weapon) should actually move

**Status:** Approved design snapshot. v0.4.0 implements this track, including the chosen optional items; see [`IMPLEMENTATION-0.4.0.md`](IMPLEMENTATION-0.4.0.md) for what shipped and the no-timing-change adaptations. The recommendations and questions below are preserved as historical design context.
**Trigger:** *"I also want realisticness… How the sword currently swings etc."*

---

## 0. Good news: most of the scaffolding already exists

I read the actual animation code before designing anything. `Fighter.java` already has:

- three-phase swings (wind-up → strike → follow-through, via `smoothstep` on `progress`);
- a **5-sample blade slash ribbon** (`drawSlashTrail()`) driven by real `bladeAngVel`;
- a walking gait (`walkPhase`, `armSwing`, `bob`, `stride`);
- landing squash (`landSquashT`, `landDip`), breathing (`breath`), head tracking (`gazeX/gazeY`);
- Verlet scarf / headband physics (`stepScarf()`);
- an **11-joint Verlet ragdoll** (`Ragdoll.java`) with real distance constraints;
- **swept-arc hit detection** — combat tests the actual blade segment between frames (`prevWeaponHandX/Y`, `prevWeaponTipX/Y`, `sweptWeaponContactDistance()`), not a timer;
- **weapon mass** used in blade clashes (`weaponMass()`, `massA / massB` pushback).

So the game is not missing animation. The problem is that **all of it is kinematic**: poses are hand-tuned time offsets, not physical motion. That is exactly why the sword doesn't feel real.

---

## 1. The four things that make the current sword feel fake

Reading `poseNow()`, the default sword case is essentially:

```java
float progress = 1f - clamp(attackT / attackDur);
float windup = 1f - smoothstep(0f, 0.24f, progress);
float strike = smoothstep(0.18f, 0.50f, progress);
float follow = 1f - smoothstep(0.58f, 1f, progress);
offset = sign * (-0.82f * windup + 1.28f * strike * follow);
weaponAngle = baseAngle + offset;
handXr = shoulderX + armLen * cos(weaponAngle);   // arm is one rigid radius
handYr = shoulderY + armLen * sin(weaponAngle);
```

**1. The blade is welded to the upper arm.** `handXr` is a fixed-length radius from the shoulder and `weaponAngle` is used for both the arm and the blade. A real cut has a bent elbow and a wrist angle — the blade's direction is *not* the shoulder's direction, and the tip travels much faster than the hilt.

**2. The blade has no mass.** Its angle is a direct function of time. It starts and stops instantly, never overshoots, never wobbles, never lags behind the hand. Steel has inertia; it should trail on acceleration, overshoot on deceleration, and settle with a small damped oscillation.

**3. No kinetic chain.** `attackLean` is a scalar X-offset on the shoulder. A real cut starts at the ground: foot plant → hip rotation → torso twist → shoulder → elbow → wrist, each with a small phase lag, while the off-hand and torso counter-rotate for balance. Right now the whole body just shifts sideways by a few pixels.

**4. Every weapon uses the same motion.** Sword, hammer, spear and dagger all run the same `offset = -A*windup + B*strike*follow` formula with different constants. A hammer should be a committed overhead arc with a long, heavy recovery; a spear should thrust linearly with shaft slide; a dagger should be a short quick stab; a flail's head should arrive late. Coefficients cannot express that.

**Bonus issue:** the blade is drawn as a perfectly rigid straight line. Real blades flex slightly on impact.

---

## 2. The fix in one sentence

Replace the scripted angle offset with a **damped angular-spring weapon** carried by a **two-bone arm**, driven by a **kinetic chain**, with **8 weapon-family cut arcs** — while keeping every hitbox, hit window, damage value and cooldown exactly where it is today.

### HARD CONSTRAINT (non-negotiable)

> **Realism is visual and physical, not a gameplay change.** `meleeActive()` (the hit window), `sweptWeaponContactDistance()` (the blade hit test), `Weapons.DEFS` damage/reach/cooldown, movement speeds and CPU behaviour stay untouched.

Why this matters: making swings slower or recoveries longer would effectively nerf *you*, and you explicitly said you don't want a difficulty change. So the visual swing must sweep through the same world region during the same `attackT` window it does now. The spring's target curve is tuned to that — it looks heavier, but the blade still arrives on the same frame.

---

## 3. Section G — realism item list

These **replace / upgrade** build-sheet items A1, A2, A3, A4 and A8 rather than piling on top, so the total work does not double.

| ID | What changes | What you'd actually see | Default |
|---|---|---|---|
| **G1** | **Two-bone arm IK.** Shoulder → elbow → wrist with a real bend angle, instead of one rigid radius. Wrist angle is separate from arm angle. | The elbow leads, the wrist snaps, the blade whips through last. Instantly reads as a human arm. | ✅ |
| **G2** | **Inertial blade spring.** `weaponAngle` becomes a damped spring chasing the hand's target. Mass/inertia derived from existing `Def.damage`, `Def.reach`, `Def.cooldown` — no new data table. | Blade lags on the wind-up, overshoots ~8–15° past the target on the strike, settles with a tiny wobble. Hammers overshoot more and settle slower; daggers snap. | ✅ |
| **G3** | **Kinetic chain.** Phase-lagged rotation from foot plant → hips → torso → shoulder → elbow → wrist, with counter-rotation on the off-hand. | You see the power come from the ground. The whole body participates, not just an arm. | ✅ |
| **G4** | **8 weapon-family cut arcs** (derived from mass/type, applied to all 50 weapons without 50 hand-tuned animations): diagonal cut (sword), draw-cut (katana), thrust (dagger/rapier), linear thrust + shaft slide (spear/trident), overhead committed arc (hammer/axe/guitar), flexible delayed head (flail/whip/nunchucks), spin/twin arc (dual sabers/tonfa), bow/gun draw-recoil (ranged). | A hammer finally *feels* like a hammer; a spear stabs instead of swinging like a short sword. | ✅ |
| **G5** | **Blade flex + impact bite.** Small bend on contact, a brief vibration, and on a *hit* the blade decelerates sharply; on a *whiff* it overshoots further. | Hitting something feels like the blade bit into it. Missing feels like it cut air. This is the single biggest realism payoff. | ✅ |
| **G6** | **Weight transfer & footwork.** Feet plant during committed swings; hips shift forward; heavy attacks take a small visual step; airborne swings have no plant and visibly less authority. | Heavy swings look heavy. You can see footing matter. | ✅ |
| **G7** | **Conservation / recoil.** Tiny opposite body impulse on the swing, scaling with weapon mass; heavier weapons cause a larger counter-rotation. Landing while swinging compresses the legs. | The fighter doesn't swing in a vacuum — you see the equal-and-opposite reaction. | ✅ |
| **G8** | **Real guard stances + transitions.** A per-family ready/guard pose, and a smooth transition from idle → guard → swing → recover, instead of snapping from idle into an offset. | No more instant teleport into a slash. The wind-up reads as preparation. | ✅ |
| **G9** | **Parry / clash physics.** On blade-to-blade contact, both blades deflect along their contact normal with a mass-ratio-dependent rebound angle (extends the existing `massA/massB` clash push). Spark position derived from the actual contact point. | Clashes look like two objects colliding, not two lines crossing. | ✅ |
| **G10** | **Realistic slash ribbon v2.** Upgrade the existing 5-sample ribbon to follow the *spring-driven tip path* with a tapered width, edge-leading highlight and speed-based opacity. It stops being a uniform smear and starts tracing the real cut. | The trail shows the actual arc the blade travelled — including the overshoot. | ✅ |

### Optional realism extras

| ID | Idea | Default |
|---|---|---|
| **G11** | **Surface-aware foot plant** — feet align to platform slope / ledge edge during a swing. | ○ |
| **G12** | **Air resistance on the blade** — very fast swings show a faint compression streak at the tip. | ○ |
| **G13** | **Fatigue pose** — after many consecutive swings, the guard drops slightly and breathing deepens. Cosmetic only. | ○ |
| **G14** | **Weapon-specific sound by material** — light `ting` for blades, dull `thud` for hammers, `whoosh` pitch scaled by real tip speed (`bladeAngVel × reach`). | ○ |

---

## 4. How mass is derived (no new weapon data)

Rather than authoring 50 animation sets, each weapon's physical character comes from fields that already exist in `Weapons.Def`:

```
heaviness  = f(damage, cooldown)        // how much inertia / overshoot
length     = reach                      // tip speed = bladeAngVel × reach
flex       = type (blade / pole / chain / blunt)
arcFamily  = type + weapon id group     // one of the 8 families
```

So the hammer (`damage 27`, `cooldown 1.00`) automatically swings slower, overshoots more, flexes less and hits harder, while the Blink Dagger (`damage 11`, `cooldown 0.55`) snaps quickly with a small overshoot. **All 50 weapons get believable motion from one system.**

---

## 5. Where it lands in the code

| Area | File | Change |
|---|---|---|
| Spring-driven blade angle, two-bone IK, kinetic chain, guard poses | `Fighter.java` — `poseNow()`, new `WeaponRig` state | Replace the `offset` block; add preallocated spring state (no per-frame allocation) |
| 8 family arc definitions | `Fighter.java` (new `static final` family table) or `Weapons.java` | Static lookup by weapon id; no new assets |
| Blade flex / impact bite | `Fighter.java` `drawWeapon()` + `Game.java` `recordCombatHit()` | Pass a `bite` value from the hit into the draw state |
| Slash ribbon v2 | `Fighter.java` `drawSlashTrail()` | Use spring tip path instead of sampled angle |
| Parry / clash rebound | `Game.java` `resolveBladeClash()` | Extend existing mass-ratio push with a rebound angle |
| Foot plant / weight transfer | `Fighter.java` `poseNow()` | Drive foot/knee pose from swing phase + `onGround` |
| Sound by tip speed | `SoundFx.java`, `Game.java` | Existing samples, pitch from `bladeAngVel × reach` |

**Constraint:** everything stays inside the existing `AllocAudit` budgets (title ≤ 32 B/frame, duel ≤ 64 B, 4P ≤ 128 B). All spring state is preallocated fields; no objects created per frame.

---

## 6. Verification (headless, deterministic)

New probe `RealismAudit` will pin:

- the spring's tip still crosses the **existing hit window** (`attackT` 0.30–0.70 × `attackDur`) — proving visuals and hitboxes stay aligned;
- overshoot is bounded (< 20°) and settles within a fixed number of frames — no oscillation or NaN;
- heavier weapons have greater inertia than lighter ones (monotonic mass ordering);
- all 50 weapons resolve to one of the 8 families and produce finite pose coordinates across 10,000 seeded frames;
- blade flex never inverts the blade;
- `Fuzz` 57,600 frames, `Sweep` 1,080 matches, `Balance` (4.7–8.8 s = 1.9×) all **unchanged**;
- `AllocAudit` and `Draw` still at zero graphics-object allocations per frame.

---

## 7. The two things I need you to decide

1. **Realism dial.** "Believable but arcade-fast" (recommended: real physics, **zero gameplay change**, blade still arrives on the same frame) vs. "fully committed simulation" (longer recoveries and whiff punishment — this **does** change gameplay and would make the CPU relatively stronger, which conflicts with your no-nerf request).
2. **Weapon coverage.** All 50 weapons via the 8 families (recommended, one system) vs. melee only vs. just the sword + a few starters first as a smaller pilot.

I have not written any of this code yet.
