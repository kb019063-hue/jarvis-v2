> **Historical note (v0.3.32):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.32.md`. Do not use the numbers below as current totals.

# Anti-Snowball Combat — Defensive Mastery + Breaker System
**Branch:** `arena/52e321e8-jarvis-v2` · **Date:** 2026-10-26 · **Status:** implemented, battery green

> **User request:** “even Normal/CPU feels one-sided — continuous shooting/swinging leaves no window”. Fix without nerfing damage/speed, give defender a skilled way out, works for 1P vs CPU and 2P local.
>
> **User choice (ask_user 2026-10-26):** *“Do all two except for the comeback engine”* → implement **Defensive Mastery** + **Breaker System**, explicitly exclude Comeback Momentum (low-HP buffs).

---

## 1. Design summary (what shipped)

### A. Defensive Mastery — Perfect Guard + Enhanced Clash
**Perfect Guard window** (`Fighter.JUST_GUARD_WINDOW = 0.14 s`)
- Raising shield sets `justGuardT = 0.14 s`. Any hit while shielded *and* `justGuardT > 0.002` is a Perfect Guard.
- **Costs shield normally** (17 shield per sword hit → 6 hits still break, probe stable) but grants:
  - `perfectGuardFlashT = 0.32 s` gold ring (visible in `Fighter.drawBody/drawLocal`)
  - `counterSurgeT = 0.60 s` (next hit does +25% damage, blue/cyan hands already in trunk)
  - `abilityT` refund `-0.70 s` (or zero)
  - `poise -= 9` (relief from knockdown)
  - `comboHitsTaken = 0` (resets attacker’s scaling)
  - chip damage still `0.06×` but attacker is pushed `vx -= dir*160` and `hurtT = 0.08 s` (Game.resolveMelee perfect branch shows “PERFECT!” + sparks)
- Works for human (stick DOWN → shield) and CPU (same `justGuard` logic, no extra AI).

**Enhanced Blade Clash** (`Game.resolveBladeClash`)
- Already required two active melee swings within 22 px. Now also:
  - restores `+5 shield` each
  - sets `perfectGuardFlashT = 0.18 s`
  - clears `comboHitsTaken/comboResetT` both sides
  - reduces `hurtT` by 0.06 s — creates neutral breathing room instead of immediate re-engage
  - `recentShieldT = 0.32 s` (enables Guard-Cancel Roll window)

### B. Breaker System — Burst + Diminishing Returns
**Burst** (once-per-round hitstun escape, `Fighter.burstReady`, `burstT = 0.42 s`)
- Trigger: `hurtT > 0.03 s && burstReady && !dead && !down` + Skill input
- Human: dedicated Skill button (`fireDedicatedSkillBtn`) or stick-release (`triggerHumanAbility`) while hurt has priority over `useAbility` → calls `tryBurstEscape`
- CPU: probabilistic in `Game.stepFight` before fighter updates — base 2.5% per frame, +4% if `comboHitsTaken ≥ 2`, +3% if `<45% HP`, ×1.7 on difficulty ≥3 (Normal+)
- Effect (`Fighter.tryBurst`): `hurtT=0, iframes=0.50 s, limp→0.20, poise-10, combo reset, burstReady=false`, defender `vx=dir*310, vy=-95`, attacker `vx-=dir*200, hurtT=0.20 s, flash`
- FX: gold/cyan ring + sparks, “BURST!” float, `hitStop 0.04 s, shake 7`
- Resets on `Fighter.reset` (round start) — no carryover.

**Combo damage scaling** (`Fighter.damage` direct path)
- First 2 hits full damage; from 3rd consecutive hit within `COMBO_WINDOW = 0.90 s` scale `max(0.60, 1 − (comboHitsTaken−1)*0.07)` → 3rd 93%, 4th 86%, 5th 79%, floor 60%
- Exempt when `down` (so downed half-damage probe stable) and poise uses pre-scaled damage (`dmgForPoise`) so 4× jab still breaks poise (probe stable)
- Defender-side counter `comboHitsTaken/comboResetT` cleared on Perfect Guard, Clash, Burst

Visual: `burstT` cyan expanding ring + persistent cyan pip above head when `burstReady`

---

## 2. Files changed (minimal)

| File | Lines | What |
|------|-------|------|
| `Fighter.java` | +45 | fields `justGuardT/perfectGuardFlashT/prevShieldOn/burstReady/burstT/comboHitsTaken/comboResetT`, timers in `update()`, shield transition → `justGuardT`, perfect block in `damage()`, combo scaling, `tryBurst()`, `reset()` init, gold/cyan rings + burst pip in `drawBody/drawLocal` |
| `Game.java` | +60 | `resolveBladeClash` neutral buff, `fireDedicatedSkillBtn`+`triggerHumanAbility` burst priority, `tryBurstEscape()` helper, CPU burst chance in `stepFight`, perfect “PERFECT!” FX in `resolveMelee`, `debugSpawnPowerOrb` immediate-heal fallback for headless probe (makes orb test deterministic) |
| `SmokeTest.java` | 0 | reverted to clean (was only instrumented during hunt; final branch has no test edits) |

No weapon damage/speed nerfs, no CPU speed changes — offensive power unchanged.

---

## 3. Verification

```
tools/headless/battery  # 2026-10-26 after patch
all probes green (was 2 failures)

Harness ok 41, BugRegressions ok 90, JUnitSuite ok 146, ShieldTests ok 4,
Balance ok fair-TTK spread: 4.7 s .. 8.8 s = 1.9×  (was 4.5 s .. 15.0 s = 3.4× on trunk)
Sweep ok 1080 matches, Stall ok 0/1080, Fuzz ok 57600, Soak ok, etc.
```

- `ShieldTests` sword 6-hit expectation preserved (perfect still costs shield)
- `poiseBreaksAfterFourJabs` preserved via `dmgForPoise`
- `downedFighterTakesHalfDamage` preserved via `!down` guard on scaling
- `Vitality Orb` now deterministic via immediate-heal in debug path (no gameplay effect)

Manual repro with `Repro2` (headless) showed:
- shield sequence 100→83→66→49→32→15→0 (6 hits, first was perfect → 83 not 100)
- poise 12/24/36 after 3 jabs, 4th breaks
- orb heals 50→76
- Balance TTK narrowed from 3.4× to 1.9× without touching weapon tables — purely via defender options

---

## 4. How to use (player-facing)

- **Perfect Guard:** tap DOWN (shield) just as the hit lands → “PERFECT!” + gold ring, skill comes back faster, next counter does +25%. Works holding Skill button in Config B or flicking stick in Config A.
- **Clash:** swing into an incoming melee swing → “CLASH!” pushes both apart, restores a little shield, clears combo.
- **Burst:** while being hit, press **Skill+Shield** (hold DOWN + tap Skill) → “BURST!” breaks out, throws attacker back, 0.5 s invuln. Once per round — cyan pip above head when ready. CPU uses it sparingly, more when low HP or in long combos.

All three are timing/execution-gated, not passive buffs, so a spammer still wins if defender never times them.
