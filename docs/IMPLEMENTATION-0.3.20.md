> **Historical note (v0.3.32):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.32.md`. Do not use the numbers below as current totals.

# Stick Duelist `v0.3.20` (`versionCode 24`) — Phase 11 Implementation Notes

## Summary

Phase 11 expands Stick Duelist across four core *Supreme Duelist Stickman* pillars while maintaining `0.00 objects/frame` draw allocation and passing all 27 headless verification probes:

1. **Sumo `KOOUT` Ring-Out Minigame (`M_KOOUT = 7`, `A_KOOUT = 643`)**
   - **Infinite HP + Smash-Style Escalating Knockback Meter (`0% .. 300%+`)**: Combatants never die from hit damage (`health` stays full at `100`); every landed blow increases `kooutDamage` `%`, scaling launch velocity up to `4.4x` with an upward launch pop.
   - **Open Blast Zones & Hazard Ring-Outs**: Left/right Sumo Blast-Zone beams, sky blast-outs, bottom pits, and stage hazards trigger dramatic `RING OUT!` eliminations (`Ragdoll.openSideBounds` lets knocked-down ragdolls fly cleanly through side blast zones).
   - **1P vs CPU & 2P Local Support**: Title Screen `KOOUT` chip opens the pre-match lobby defaulted to **Sumo Shrine**, with `SUMO · 1P VS CPU` / `SUMO · 2P LOCAL` toggle (`A_KOOUT_HUMANS`), dedicated `% KNOCKBACK` HUD meters, overhead heat gauges, and CPU blast-zone edge awareness.

2. **Dynamic Kinetic Arenas (`12 -> 16` Curated Stages)**
   - **Motorized Conveyor Belts (`Maps.Conveyor`)**: Animated scrolling hazard-chevron belts apply physical horizontal drift to grounded fighters and explosive barrels without affecting airborne jumps or spawn points.
   - **Oscillating Hover Platforms (`Maps.Platform` motion)**: Thruster-lit platforms oscillate smoothly along X/Y (`baseX/baseY`, `resetMotion()` on match/round start, `stepMotion()` carrying grounded riders and barrels) while staying 1-jump reachable at every phase.
   - **4 New Stages (`4x4` Arena Grid)**:
     - `12` **Factory Belt** — dual upper/lower conveyor lanes feeding flanking lava furnaces + sliding center bridge.
     - `13` **Pendulum Rift** — four synchronized oscillating crystal hover ledges over flanking spike chasms.
     - `14` **Neon Pinball** — high-speed opposing conveyor lanes + 4 kinetic jump pads + sliding arcade bumper deck.
     - `15` **Sumo Shrine** — compact raised wooden dohyo with outer tawara edge belts, floating lantern eaves, and wide water ring-out moats.

3. **Arsenal Expanded `24 -> 30` Signature Weapons (`Weapons.java`, `Projectile.java`, `Fighter.java`, `Game.java`)**
   - `24` **Laser Gun** (`1280c`, `RANGED`, `special = 8`) — hyper-velocity zero-gravity plasma beam piercing up to 2 targets & barrels; release fires a 3-beam burst with recoil hop.
   - `25` **Flail** (`660c`, `MELEE`) — articulated chain + spiked morningstar ball; release triggers a 360° whirlwind maul lunge.
   - `26` **Razor Cards** (`500c`, `THROW`) — fast flat-trajectory spinning card deck; release throws a 5-card Royal Flush fan.
   - `27` **War Pickaxe** (`560c`, `MELEE`) — armor-cracking war pick dealing bonus `+12` shield chip & extra poise break; release slams a seismic crystal shockwave.
   - `28` **Battle Parasol** (`780c`, `MELEE`) — opens in mid-air to cap terminal fall speed (`<= 215 px/s` air-glide), reflects projectiles on swing, and vaults skyward on release with an updraft gust wave.
   - `29` **Void Scepter** (`1460c`, `RANGED`, `special = 9`) — dark-matter orb that continuously pulls nearby enemies toward its trajectory and implodes into an inward gravity vortex on impact.
   - `WEAPON_PRICE_ORDER` strictly ascends `0 -> 1500` with `Energy Blade` (`1500c`) anchored last.

4. **Battle Modifiers Expanded `8 -> 10`**
   - `MOD_MIRROR` (`8`, *Mirror Match*) — synchronizes all fighters onto an identical random weapon at round start and mirror-swaps everyone together every `10.0s`.
   - `MOD_NO_HP_BAR` (`9`, *Blind Health*) — conceals overhead health bars and replaces HUD health gauges with `??? BLIND HP`.

## Verification Evidence

- `tools/headless/build.sh && ANDROID_API_CHECK=29 tools/headless/battery`: **27/27 probes green** (`JUnitSuite` `125/125`, `PickerFlow` `88/88`, `LayoutAudit` `120/120`, `ModeAudit` `47/47`, `Draw` `0.00 objects/frame`, `Sweep` `480` matches `0` stalls, `Balance` `5.9s..15.8s = 2.7x`, `Fuzz` `57,600` frames `0` failures).
