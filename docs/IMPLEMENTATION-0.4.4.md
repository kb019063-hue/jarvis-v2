# v0.4.4 — Characters with their own movement

## Player-facing design

- The current stick figure remains selectable as **Classic**. Three additional, free identities are available under **Customize → Character & Motion**: **Everyday**, **Trained**, and **Ninja**. Everyday is more upright and relaxed; Trained is centered, guarded and economical; Ninja leans lower and forward, has compact knee recovery and tucks more on takeoff. The styles share a small smooth run/air/landing transition layer, and have different posture, arm and leg accents. The Ninja has a small mask and sash and Trained has a wrap; no bitmap or external art assets are required.
- The preview cycles through stance, running and a jump/landing, so the player can compare characters before entering a match. P1 and P2 choices persist independently. The existing body color, headgear, back gear and selected weapons are **not** replaced on selection. This makes the existing Ninja headband independent of the new Ninja identity.
- Both human and CPU fighters get a style. Survival selects a style per new wave; bosses get an appropriate style; 3P/4P human Party slots reuse the P1/P2 character selections in the same way they reuse those owners' wardrobe choices. There are no character-specific unlocks, abilities, damage, health or speed bonuses.

## Integration and guardrails

`CharacterMotion.Rig` is preallocated per `Fighter` and only changes copied drawing joints. It blends speed, travel direction, ascent and landing, then varies body, elbows and knees by identity. The underlying pose and Verlet body remain unchanged. Character differences are therefore bounded presentation, not an assertion that their game physics are realistic or different. The existing weapon-family rig and weapon-dependent grips remain in charge during fighting. Mantling/dodging and downed/dead ragdoll motion take priority; hit-driven limp fades the new overlay.

Both drawn hands always remain at the authoritative weapon and projectile origins. Active melee and blade-parry angles/tips remain aligned with their combat segments. Feet are limited to 2.5 drawing units per axis from their real joints and are exact during contact or whenever Hover Boots are equipped; torso/head/elbows/knees are limited to at most 5 units per axis from the simulated body, including the existing combat-feel layer. An offset can still create a small visual-versus-physical difference for body/projectile hits, so this is **not** a claim of pixel-perfect body collision. Scarf/headband drawing follows the cosmetic anchor while the scarf physics remains untouched.

Neither the player animation choice nor CPU identity selection changes movement, jump buffering, attack timing, health, damage, hitboxes, CPU logic, game RNG, camera behavior or control configuration. Config B remains intentionally 1P-combat-only; football, local and 2–4 human Party continue using Config A. `Realism: OFF` still disables the older cosmetic weapon rig; character identity is independently selectable.

## Verification

```bash
tools/headless/bootstrap.sh  # once in a fresh environment
tools/headless/build.sh
tools/headless/probe CharacterMotionAudit
tools/headless/battery
DUELIST_PARITY_BASE=dfcd9844751abeb24c1d2f07c922d608accfde4e tools/headless/parity-baseline
```

The headless battery passed **45/45 probes**; `CharacterMotionAudit` passed **24/24**, and the headless JUnit runner passed **162/162** tests. The four-style, four-fighter allocation check stayed within its JVM budget. These are not Android phone frame-rate measurements. Neutral-stage combat traces match v0.4.3 (`dfcd984`) and v0.3.33 (`b08b325`) for three representative matchups.

`CharacterMotionAudit` exercises real on-screen selection at four sizes; persistence and invalid preferences; all 11 mode families; P1/P2 and the shared P3/P4 choices; survival/boss styling; distinct run/jump pose samples; bounded and non-mutating joints; exact hands, contact segments and Hover Boots feet over all 50 weapons and four characters; mirrored movement and transition continuity; and bit-identical real fight traces across four styles for three weapon matchups. `CharacterMotionTest` adds Android/Robolectric coverage including 50-weapon physical traces. Android CI separately runs the real Android Gradle/Robolectric suite and Android 9 emulator update check. A parity trace is evidence for those scenarios, not proof of every possible match.

No physical phone was attached. Android 9 performance, appearance during motion and an in-place update from the user's installed build still need a brief device check. AUTO does not upload telemetry, and a recording is optional. The APK uses the existing public test signing key; it is not a production release.
