> **Historical note (v0.3.32):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.32.md`. Do not use the numbers below as current totals.

# 0.3.13 — Supreme Duelist matchup lobby and combat/movement realism

`versionCode 17`, `versionName 0.3.13`.

## 1. Pre-match matchup lobby (Supreme Duelist layout)

Pressing **1 PLAYER**, **2 PLAYERS**, **SURVIVAL**, or **BOSS** now opens a single
three-column matchup stage modelled after *Supreme Duelist Stickman*:

- **Left column (`1P`):** live animated stick fighter on a pedestal, tap-to-cycle
  skin/colour swatch, and an expandable **Weapon Box**.
- **Centre column (`ARENA`):** live miniature arena preview showing real platform
  tiers and hazards (`WATER` / `LAVA` / `SPIKES`), flanked by `<` / `>` arrows,
  a `RANDOM` map button, quick `GRAV` / `SHLD` / `KO!` house-rule pills, a
  `VIEW ALL 10 MAPS` overview toggle, and **FIGHT!**.
- **Right column (`CPU` / `2P`):** live opponent fighter on a matching pedestal,
  CPU difficulty cycler (`EASY` / `NORM` / `HARD`), and an independent expandable
  weapon box (`RANDOM` or any unlocked weapon).
- **Non-fullscreen scrollable weapon drawers:** expanding either fighter's weapon
  box opens an inline scrollable list sorted from `RANDOM` + free/low-cost
  starters (`Fists` -> `Sword` -> `Spear` -> ...) down to the newest, highest-tier
  unlocks (`Pistol` `700`, `Dual Sabers` `950`, `Energy Blade` `1500`) at the end.

Five gameplay UX upgrades shipped alongside the lobby:

1. **Floating vs Fixed Joystick** toggle in Settings (`profile.floatingStick`).
2. **Post-match combat telemetry** (`DMG DEALT`, `HITS LANDED`, `BEST COMBO`) and
   live golden `Nx COMBO!` callouts.
3. **Quick Rematch** on the result screen plus one-tap **House Rules** pills in
   the matchup lobby.
4. **Live Weapon Preview Swing** whenever a weapon row is selected or bought in
   the lobby.
5. **Independent 2P / CPU Loadout Drawer** with persistent `p2Weapon` (`-1` =
   Random).

## 2. Realism overhaul

### Athletic platform ledge grab & climb (`Fighter.java`)

- Airborne fighters whose hands or shins reach a platform lip (`tryGrabLedge`)
  catch the edge (`mantleT = 0.16 s`), plant both hands on the ledge in
  `poseNow()`, tuck their knees, and vault smoothly onto the platform top.
- Works on both thin elevated ledges and thick stage islands (`Lava Core`,
  `Volcano Rim`, `Orbital Deck`, `Chaos Pit`), preventing lateral side-wall
  bounces from knocking recovering players into lava or spikes.

### High-visibility, continuous energy shield (`Fighter.java`, `Game.java`)

- **Root cause fixed:** blocked hits previously set `hurtT = 0.22 s`, which
  cleared `canAct` on the very next frame and dropped `shieldOn = false` mid-burst
  even while the player held DOWN—allowing rapid `Pistol` shots and multi-hit
  combos to bypass the shield at full damage.
- Non-breaking blocks now keep `hurtT = 0` and `shieldOn = true` continuously,
  absorb **94 %** of incoming damage (`6 %` chip), suppress poise knockdown,
  brace horizontal pushback (`0.22x`), and intercept projectiles at the outer
  `47 px` dome wall rather than inside the torso.
- Guard break (`shield <= 0`) still triggers the full `0.45 s` stun, `35 %`
  recharge gate, crimson shatter ring, and `GUARD BREAK!` callout.
- Visual dome upgraded with translucent force-field fill, dark contrast outline,
  bright primary rim, `124°` reinforced directional front Aegis arc facing the
  threat, six orbiting energy nodes, impact shock flare (`shieldHitT`), colour
  shift by integrity (cyan -> amber -> crimson), and an overhead shield gauge.

### Sword & melee projectile deflection + blade clashes (`Game.java`)

- **Active slash deflection:** swinging `Sword`, `Dual Sabers`, or `Energy Blade`
  across an incoming projectile's swept path reflects bullets, arrows, kunai,
  magic bolts, and boomerangs back toward the shooter (`DEFLECT!`), while `Spear`
  and `Hammer` shatter shots (`PARRY!`) and bat live `Bomb` throws back across
  the arena (`BATTED!`).
- **Held-blade steel guard:** holding a melee weapon facing incoming gunfire
  catches direct blade hits (`CLANG!`, `0` HP damage, upward steel ricochet
  tracer, `0.36 s` cooldown).
- **Blade-on-blade steel clash:** simultaneous melee swings whose swept weapon
  segments intersect trigger `CLASH!` with sparks, shock ring, `0.045 s`
  hit-stop, zero HP loss, and weapon-mass-weighted recoil.

### Ballistics, anatomical hit zones & surface physics

- **Gunfire & ballistics:** `Pistol` fire emits a muzzle flash ring, gunsmoke,
  brass sparks, shooter kickback recoil, and supersonic world-space tracer
  streaks; `Bow` arrows and `Kunai` follow real gravitational arcs with sight-loft
  compensation and flight-vector pitch alignment.
- **Anatomical hit zones:** unshielded strikes and shots hitting `Ragdoll.HEAD`
  score `1.20x–1.22x` `HEADSHOT` crits; low strikes on `KNEE` / `FOOT` joints
  inflict `+30 %` poise break.
- **Weapon carry weight & surface traction:** light weapons (`Fists`, `Kunai`,
  `Dual Sabers`) move at `1.04x`, heavy weapons (`Hammer`, `Bomb`) at `0.93x`,
  `Frozen Lake` uses low-traction ice acceleration/braking, and landings,
  skids, ledge climbs, and hazards emit surface-matched particles.

## 3. Verification

All 27 headless probes pass (`0` failures), including 101 JUnit tests in
`JUnitSuite`, `Draw` (`0.00 objects/frame`), `ProbeFair` (`SYMMETRIC`), `Balance`
(`3.3x` fair-TTK spread), `CpuClimb` (`41/41`), and `Sweep` (`300` matches,
`0` stalls, `0` `cpuSelfDeaths`).
