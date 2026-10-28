# v0.4.0 — Combat feel and realism

**Version:** `0.4.0`, `versionCode 38` · **Scope:** procedural presentation and readability, retaining the existing Canvas stick-figure style. No sprites, sound assets, network service, or cinematic K.O. sequence were added.

## What changed

- A per-fighter, preallocated visual rig covers all **50 weapons** in eight families: cut, draw, thrust, pole, overhead, flexible, twin and ranged. Its damped spring derives mass from the existing weapon data. Anticipation, follow-through, impact bite and whiff overshoot are draw-only; torso/hips, two-bone arms, counter-rotation, planted feet, guard, fatigue, breathing, dash trails and a tip-following ribbon add weight without changing the simulation pose.
- While a melee attack **or active parry** can make contact, the drawn primary weapon origin, angle and tip match the authoritative collision segment. Off-hand collision origins also remain authoritative. Blade flex is suppressed for that interval. Clash effects use closest visible segment points and opposing, mass-weighted visual recoil; the existing clash mechanics remain unchanged.
- Impacts have four grades (25/55/90/120 ms), directional camera kick, a translucent pose echo, a single arcing damage number, directional sparks, pitched existing sounds and graded haptics. **Those new grades are cosmetic holds, not extra simulation hit-stop:** existing hit-stop is left untouched to honor the no-timing-change requirement. Reduce Effects lowers the existing camera shake as well as new shake/flash, haptics and particle budget.
- K.O.s use a short ring and contact-driven corpse impulse, with a contextual line dismissible by any tap. Exceptional combo/perfect finishes get a larger flourish and a single line; there is no slow-motion replay or repeated celebration. Projectile K.O. attribution retains the projectile's weapon and direction, even if its owner has switched weapons.
- Reward flight appears when coins/XP are **actually credited**, rather than implying a reward for every K.O. Cosmetic heat, growing/broken combo feedback, last-stand breathing/vignette, projectile grazes, temporary surface marks, and a short announcer escalation add variety. Quick Fight stores rivalry match wins/losses separately by CPU weapon and difficulty; clearing progress clears those records.
- CPU swing wind-ups and skill casts get a faint tell; hostile projectiles get an approaching-path warning and soft tick. A skill that was already instantaneous gets a **cast-time** tell, not a newly inserted pre-cast delay. Tells can be disabled without changing CPU decisions. A graze requires a swept near-miss and never fires for a direct projectile contact.

## Player settings

**Settings → COMBAT FEEL**:

| Setting | Default | Effect |
|---|---|---|
| Realism | On | Visual spring, joint/stance and secondary-motion layer; off restores the authoritative weapon pose. |
| Read enemy attacks | On | CPU swing/skill tells and projected hostile-shot warnings; off suppresses new tells. |
| Reduce effects | Off | Reduces shake, flash, haptics and particle density. |

These choices persist locally. Config B remains intentionally limited to 1P combat; football and same-device multiplayer continue to use Config A.

## Important design constraints

- `Fighter.meleeActive()`, the swept collision and projectile contacts, weapon definitions, damage, HP, cooldowns, speeds, AI and difficulty are unchanged. The existing simulation hit-stop is unchanged. The new impact echoes and camera motion do not stall input, match clocks, or hit windows.
- The extra K.O. kick applies only to a **dead** ragdoll, not a living knockdown, the fighter's gameplay position, or a mode's scoring.
- G11 respects the tops and edges of existing platforms. The current platform model is axis-aligned rectangles and has no sloped surface geometry; there is no invented slope simulation.
- Audio material variation uses pitch/volume on the game's existing synthesized sounds, not newly recorded samples. Enemy tells are information, not a change to attack frequency or strength.
- Reward-flight counters show actual current profile totals. No new reward or stat bonus is granted by heat or the feel system.

## Verification

Run:

```bash
tools/headless/bootstrap.sh  # once in a fresh workspace
tools/headless/build.sh
tools/headless/battery
tools/headless/parity-baseline
```

The headless build passed with `STUBS=36 ANDROID_API_CHECK=29 GAME=55 HARNESS=103 TESTCHECK=7`. The 41-probe battery passed, including:

- `RealismAudit`: **25/0**; all 50 weapons and eight families, exact active blade contact alignment, no mutation of the physical body, surface-aware visual feet, bounded spring/flex, heavier-weapon inertia, alternating variants, and 500,000 seeded rig updates.
- `CombatFeelAudit`: **48/0**; events and settings, real menu hitboxes at ten sizes, saved preferences/rival records, real projectile warnings and grazes, K.O. attribution and dismissible input, SoundPool bounds, and a bit-identical fight trace with feel settings on versus off.
- `parity-baseline`: identical authoritative traces versus the shipped v0.3.33 commit (`b08b325`) for Sword vs Bow, Pistol vs Hammer and Spear vs Katana. Each trace includes real touch input, CPU decisions, live body hitboxes, HP, timers and projectiles; these are representative scenarios, not a formal proof for every possible match.
- `JUnitSuite` **153/0** (assertions run against stubs; Android/Robolectric runtime is a separate CI step); `AllocAudit` **4/0**, including simultaneous active feel effects at ~16 B/frame in this JVM; `Draw` **0** graphics objects/frame within its instrumented classes; `Fuzz` **57,600/0**; `Sweep` **1,080 matches/0 stalls**; `Balance` **4.7–8.8 s = 1.9×**.

The 0.3.32 HUAWEI ANE-LX1 report measured ~23.2 fps. Neither the earlier adaptive-rendering improvement nor v0.4.0's animation feel, frame rate, thermal behavior, haptics or OEM audio has been confirmed on that phone. A short unplugged recording using **GRAPHICS: AUTO** is enough to inspect; there is no 30-minute minimum. See [`DEVICE-VALIDATION.md`](DEVICE-VALIDATION.md). Diagnostics remain opt-in and are exported manually; the game does not upload telemetry.
