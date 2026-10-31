# Screen-Clutter Pass — Combat Text Reduction

**Date:** 2026-10-31 · **Branch:** `arena/1753f7f9-jarvis-v2`

## Problem
The combat layer was printing **~70 floating-text labels** across the fight path. Many fired on every projectile-vs-projectile meeting, every status tick, or on events already clearly communicated by particles, rings, shake and sfx. In a busy 2–4 second trade the screen could display 10+ words simultaneously.

## Principle
Particles, rings, sparks, coloured flash-tints, shake, haptics and sfx already convey the event. Reserve on-screen WORDS for moments the player needs to *read*: K.O., RING OUT, KABOOM, CROWN CLAIMED, TAGGED, GUARD BREAK, PERFECT, HEADSHOT, TIER UP, MASTERY, wave/boss awards, gravity/mirror changes, `COMBO BROKEN`.

## Exact list of removed floatText() calls
Every line below was `fx.floatText(...)`. Search for the string to locate (and uncomment/restore) any that you miss.

| String | Where | Why removed |
|---|---|---|
| `"STEAM!"` | `resolveProjectileClash` fire-frost reaction | Happens every fire/frost collision; white dust + ring + sfx already show the steam. |
| `"CLASH!"` | `resolveProjectileClash` aPower==bPower | Equal-power mid-air projectile clash; white ring + sparks already mark it. |
| `"ABSORB!"` | `resolveProjectileClash` CLASH_ABSORBING (void scepter) | Purple ring marks absorption. |
| `"PIERCE!"` | `resolveProjectileClash` CLASH_PIERCING winner | Shoots through; visual continuation reads as "kept going". |
| `"BREAK!"` | `resolveProjectileClash` default winner | Sparks + continuation of the winner already reads. |
| `"RETRACT!"` / `"RETURN!"` | `depleteClashProjectile` RETURNING/TETHERED | The projectile visibly reverses direction; no extra label needed. |
| `"FIZZLE!"` | `depleteClashProjectile` VOLATILE early-dud | Grey dust poof shows the dud. |
| `"COLLAPSE!"` | `depleteClashProjectile` CLASH_ABSORBING post-implosion | Big purple implosion ring already plays. |
| `"COUNTER!"` | `counterDetonate` | Counters are signalled by the gold ring + sfx + damage; and `PERFECT!`/`COUNTER!` still fire on melee perfect-parry hits at `recordCombatHit` (line 4561). |
| `"SHATTER!"` | blade-parry potion shatter | Flask particles + shatter sound already play. |
| `"PARRY!"` (blade parry on boomerang/yo-yo/chain hook) | blade-parry code | Gold parry ring + sfx already play; the generic "PARRY!" text fired 3 separate times on a parried boomerang/yo-yo/hook. |
| `"BATTED!"` | blade-parry reflect (sniper/rocket) | The shot visibly reflects back toward the shooter. |
| `"DEFLECT!"` | blade-parry reflect (sword/katana/etc.) | Cyan-blue ring + sparks + direction change reads clearly. |
| `"PARRY!"` (passive-blade clang) | passive-blade auto-parry | Tiny gold sparks + CLANG sfx are sufficient for a passive event. |
| `"CLANG!"` | passiveBladeClang (small-arms bounce off held blade) | Same as above. |
| `"SHIELD CORRODE"` | acid-on-shield | Green corrosion sparks + shield-bar drop already read; guard break text still fires if shield breaks. |
| `"CORRODED!"` | acid body hit (potion) | Green acid dust + DoT + lingering green tint already show the debuff. |
| `"STEAM!"` | fire-on-chill quench | White dust cloud already shows the quench reaction. |
| `"IGNITED!"` | fire body hit | Orange fire particles + burnT visual already show ignition. |
| `"FROST QUENCH!"` / `"FROZEN!"` | frost body hit | Blue ring + blue sparks + chillT slow already show the freeze. |
| `"ARC SHOCK!"` | volt body hit | Lightning yellow/blue ring + sparks + brief stun already show the shock. |
| `"VOID PULL!"` | void/portal body hit | Purple pull ring + screen tint already show it. |
| `"PAINTED!"` (projectile + melee) | paint brush/cards | Coloured paint splatter is visible on the fighter sprite. |
| `"PLASMA CUT!"` | plasma body hit | White core + plasma ring + cut already show it. |
| `"RESONANCE!"` | sonic body hit (bell/guitar) | Yellow resonance ring + stun read clearly. |
| `"HOOKED!"` | chain hook yank | The harpoon visibly attaches + tugs; the yank is the cue. |
| `"CRYO BREW!"` | shattered frost potion | Uses same frost FX as the ice-staff frost hit. |
| `"WARPED!"` | portal gun teleport | Orange ring appears at the destination and the fighter visibly teleports. |
| `"SEAL BURST!"` | ninja scroll talisman burst | Red-yellow explosion + vertical knock-up already read. |
| `"COUNTER!"` (projectile zone counter) | projectile hit counterStrike branch | Already covered by melee PERFECT/HEADSHOT labels; redundant. |
| `"LASER GUARD"` / `"ZAPPED!"` | `updateStageLasers` | The laser beam + ring + sfx are unmistakable. |
| `"SAW GUARD"` / `"SLICED!"` | `updateStageSaws` | Same as above. |
| `"+26 HP"` | power orb heal | Green ring + HUD HP bar jump up already show the heal. |
| `"OVERCHARGE!"` | power orb skill refill | Yellow ring + skill icon flash show it. |
| weapon name (pickup drop-swap) | `updatePickups` | The weapon visibly appears in the fighter's hand + coloured ring. |
| `"SKILL READY!"` | skill pylon pickup | Cyan pylon ring + sfx + skill icon flash. |
| `"RELOADING"` | ammo-out shot | Ammo counter in the HUD already shows RELOADING; no mid-air word needed. |
| `"+N HP"` (scythe on-hit heal, potion elixir) | scythe/potion skills | Replaced with a small purple/green ring; HUD bar updates. |
| `"EVADE!"` / `"AIR DASH!"` / `"GUARD ROLL!"` | `triggerEvade` | Ghost after-images + cyan ring + haptic already signal evasion; `PERFECT DODGE!` on a near-miss is KEPT because that is a high-skill reward. |
| `"DOWN!"` | knockdown (justDown) | Fighter visibly ragdolls + dust ring + 7f shake. |

## Strings kept (intentionally)
- `"K.O.!", "RING OUT!", "KABOOM!", "TAGGED!", "CROWN CLAIMED!", "CROWN DROPPED!", "+2.5s K.O.!"`
- `"GUARD BREAK!", "PERFECT!", "HEADSHOT!", "PERFECT DODGE!", "BURST!", "CLASH!"` (melee clash at 4410)
- `"FINAL TIER · GOLDEN FISTS!", "TIER N/6 …", "CHAMPION! GOLDEN K.O.!"`, `"<rank> MASTERY!"`
- `"+20"`, `"+25"` (survival wave / boss kill coin rewards)
- `"MOON GRAVITY!"`, `"HEAVY GRAVITY!"`, `"NORMAL GRAVITY"` (battle-mod changes are a rule change, worth announcing)
- `"MIRROR:"` / shared-weapon labels on mystery swap
- `"BOOM -"` damage number over barrel explosions
- `"COMBO BROKEN"` (always shows on a dropped streak)
- Damage numbers (`floatNumber`) over every hit — KEPT. The `"-23"` arc numbers are core combat feedback.

## How to restore a label
Search the file for the string (it will be commented out or replaced by a preceding comment). To restore e.g. "IGNITED!", find `if (announce) fx.floatText(..., "IGNITED!", ...)` in the history (git log) and re-add it. Every removed line was a single `fx.floatText(...)` call — there were no semantic changes around them, so adding a line back is safe.

## Additional tuning
1. **Combo threshold raised** from 2 → 4 hits (`FeelFx.drawCombo`, `shown < threshold`). 2-3 hit jabs (which happen on almost every trade) no longer flash a center-screen banner; meaningful streaks of 4+ still do. `COMBO BROKEN` still fires on a dropped streak regardless of length.
2. **Float-text lifespan shortened** from 0.90 s → 0.75 s (`Particles.floatText`), with `vy = -80` (was -70) so surviving text rises faster and clears sooner.

## Result
`floatText`/`floatNumber` call sites in `Game.java`: **70 → 26** (63% reduction). All 26 survivors are once-per-fight, once-per-round, or genuinely informational moments. Draw probe: 0 graphics allocations/frame. JUnitSuite 194/0, Fuzz 57,600 frames 0 failures, Sweep 1080 matches 0 stalls, ModeSweep 45/0, Balance spread unchanged 4.8s..9.0s.
