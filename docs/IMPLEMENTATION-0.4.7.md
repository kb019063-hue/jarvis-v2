# 0.4.7 — Weapon art pass

**Scope:** the *drawing* and *animation* of every weapon, in the arsenal grid, in
the fighter's hand, and while it is being used. No damage, reach, cooldown, ammo,
skill, hitbox, spawn frame or balance value changed.
`Balance` still reports `4.8s .. 9.0s = 1.9x`, and every other gameplay probe is
unchanged.

## The problem

The complaint was precise: several weapons did not look like the thing they were
supposed to be. Reviewing the code against that, the arsenal had two separate
failures.

**Cards that were abstract rather than literal.** These were not stylised
weapons, they were shapes:

| Card | Before | Now |
|---|---|---|
| War Pickaxe | two mirrored blades = scissors | one long curved beak plus a flat adze |
| Flail | a plus sign next to a circle | chain of links ending in a spiked ball |
| Chain Hook | a stick with two prongs = tuning fork | flukes that curl back toward the shaft |
| Reaper Scythe | a chevron | true crescent swept off the shaft, tapering at both tips |
| Boomerang | a `>` | two tapered wings meeting at a rounded elbow |
| Battle Guitar | three diverging strokes | flying-V body, bound neck, tuners, strings |
| Crossbow | a bird shape | stock, steel prod, drawn string, loaded bolt |
| Hammer | brown bar + box | warhammer head with bevel face, peen and banded haft |
| Trident | a comb | three spaced barbed prongs, middle one proud |
| Chakram Rings | a cog | flat rings with blade fins and a hollow hub |
| Fists / Gauntlets | one pale block | knuckle plates separated by seams, wrist wrap, thumb |
| Wand | a stick with a dot | slim tapered shaft, flared collar, faceted crystal |
| Void Scepter | goblet of wine | orb caged by prongs, ringed by an accretion disc |

**Cards that were literally the same drawing.** Eleven weapons — every sword,
spear, staff and blade that was not individually authored — fell through to one
shared "kinetic chevrons" glyph. A player choosing between two of them had the
name and nothing else.

Every one of the 50 now has its own literal drawing.

## What changed in code

- `Weapons.icon(...)` was rewritten case by case. Every card is a small
  illustration that keeps the part which names the object: the flail's chain and
  spikes, the hook's barb, the bell's flare and clapper, the pickaxe's long
  taper, the parasol's ribs.
- Ambiguous-tool hazards were drawn **upright** instead of diagonally (pickaxe,
  wrench, scepter, battle guitar), because at a 40° tilt a beard of rotated
  parts turns into a blob.
- Held weapons in `Fighter.drawWeapon(...)` were fixed for the same 13 weapons
  that failed the same test in the hand: scythe, flail, whip, pickaxe, parasol,
  bell, scepter, chakram, twinblade, potion, cards, tonfa, wrench. Two in-match
  bugs fell out of it: the flail's head was drawn past its own reach (off the
  card, and off-screen in a fight), and the battle parasol's shaft poked out
  through its own canopy like an arrow.
- Nothing new is allocated per frame. The card art reuses one static scratch
  `Path` and one scratch `RectF`; `Draw` still reports 0 objects/frame for
  duel and lobby draws, and `AllocAudit` is green.

## The bow now behaves like a bow

A silhouette that reads correctly in a still frame still felt dead in play. The
bow was the worst offender: nothing about it moved as the archer used it. It now
has a visible draw cycle.

- **The string is loaded, not slack.** The bow sits braced only while it has no
  shot; during the recovery window the archer re-nocks and hauls the string back,
  and it stays at full draw — visibly loaded — until the next arrow is loosed. The
  pull is deliberate (eases in) and the release is a snap (~40/s), so the two
  halves of the cycle read differently.
- **The drawing hand rides the nock.** `poseNow()` places `HAND_L` by
  `3 + BOW_STRING_TRAVEL * flex` behind the riser, and the artwork computes the
  nock from the *same* value, so the hand and the string physically cannot drift
  apart. The hand gap goes from 3 px braced to 18 px at full draw.
- **The limbs bend and then whip forward.** `bowLimbFlex()` is the share of the
  draw, plus a damped ring after the shot that swings *negative* — the limbs pass
  in front of their braced shape before settling. That, not a colour change, is
  what sells the release.
- **The nocked arrow is present whenever a shot is available**, with its tail on
  the nock and its broadhead rotated along the true aim vector
  (`atan2(aimY, aimX) - wAng`), so it always points where the arrow will actually
  go. It disappears the frame the shot is away.
- **Strain at full draw:** the limbs tremble slightly and the head catches a
  glint only when the bow is actually at full draw, so a loaded bow looks loaded
  even in a still frame.

### It could not change when the arrow fires

`fireIfNeeded()` looses on the **first** frame of the swing, which is exactly why
a draw that tracked the wind-up would have been invisible. The visuals therefore
run off the cooldown/recovery window instead, and nothing gameplay-readable reads
them. `WeaponHandling` now proves it rather than asserting it:

- the same 4-second duel is run twice — once normally and once with `bowDraw`
  forced to `1` on every single frame — and the frames the arrows spawn on are
  identical (`[30]` vs `[30]`);
- an arrow still leaves on the first frame of the swing;
- the string does snap slack on release and then draw back to full;
- the drawing hand travels with the string (5.1 px -> 18.0 px).

Screenshots: `docs/screenshots/bow-draw-cycle.png` is one bow at brace, loading,
near full and full draw driven through the real `update()`; and
`docs/screenshots/bow-release-snap.png` is the 0.26 s after the shot, where the
limbs spring forward past rest and ring back.

## The firearms now cycle

The same test applied to the other two weapons whose mechanism is visible from
the side: a gun that does nothing when it fires reads as a prop.

**Pistol.** The slide was welded to the frame; now it is a separate part.

- At rest its nose is flush with the muzzle, so the gun is a clean silhouette.
- On the shot it blows back off the frame and **uncovers the barrel**, which was
  previously hidden behind it — that uncovered barrel is what makes the travel
  visible rather than a 3 px nudge nobody can see.
- The **muzzle and barrel do not move**; the slide cycles around them, which is
  what a locked-breech pistol looks like from the side.
- A **spent brass casing** is flung out of the ejection port and tumbles away,
  and the **hammer falls** as the slide travels.
- The grip got a rake and checkering, because a perfectly rectangular frame is
  the other half of why it read as a grey block.

**Crossbow.** It spends most of its life being cocked, so the string is the
moving part.

- The **string always spans the current nock**, so how loaded the weapon is is
  legible in a single frame: drawn back to the nut with a bolt on the rail, or
  forward at rest after the shot.
- The **prod is one continuous recurve** — a shallow arc that bows forward at the
  middle and sweeps back to steel-tipped lugs — not the funnel it was before.
  It flexes flatter as the string is hauled back.
- A **ratcheting winch** turns as the string is cocked, and the **bolt's
  fletching and tapered head** appear only when a bolt is actually loaded.
- Pulling is slow and the release is instant, matching the bow.

Screenshots: `docs/screenshots/pistol-slide-cycle.png` and
`docs/screenshots/crossbow-string-cycle.png` step each weapon through its cycle
(each includes the reload), and `docs/screenshots/pistol-slide-in-match.png`
shows the slide back on a real fighter mid-fight, with
`docs/screenshots/sniper-bolt-in-match.png` doing the same for the sniper.

## Three more weapons that now have a mechanism

**Flail: the head actually hangs off the chain.** This is the one weapon whose
whole identity is physical rather than decorative, so it is *simulated* rather
than animated: a damped spring chases the negative of the haft's own angular
velocity, with a gravity bias. The result is what a chained weight really does —
it hangs below the haft at rest, trails behind as the haft comes round, and keeps
travelling after the haft stops dead.

![flail](docs/screenshots/flail-chain-lag.png)

That is eight frames of one real `update()` swing, with the simulated lag printed
under each frame: `+0.42` at rest, driven to `-0.15` mid-swing when the haft
accelerates past it, then overshooting to `+0.97` after the haft has stopped. The
chain links are strung along the same arc and alternate across the tangent, so
the chain carries the weight instead of being a dashed line.

**Sniper: it had no bolt at all.** The rifle was a block with a barrel. It now
has the mechanism that says "precision rifle": a bolt handle that rides back with
the shot and returns to battery, an ejection port that only opens while the bolt
is back, a spent case thrown clear, and a scope that sits on visible mounts.

![sniper](docs/screenshots/sniper-bolt-cycle.png)

**Chain hook: the claw clamps.** The grapple was two static prongs, so the tether —
the reason to pick the weapon — was invisible. It is now three talons that sweep
out and hook *back* toward the launcher (the backward turn is what makes it a
grapple and not a trident), clamped shut on the shot and opening again as a fresh
hook loads, with a winch drum spinning while the chain is reeled in.

![chain hook](docs/screenshots/chain-hook-claw.png)

## The yoyo, and the spell implements reacting to a cast

**Yo-Yo: it now does the thing a yoyo does.** The disc was a circle that bobbed
on a sine wave. It is now a real cycle:

- **The string is a slack curve** from the hand to the axle, straightening out as
  the disc is thrown.
- **It sleeps at the end of a short string** while the weapon is idle, is **thrown
  to full extension** on a swing, and is **reeled back in more slowly than it
  falls** — a yoyo climbs slower than it drops, and getting that ratio wrong is
  what makes an animated one look wrong.
- **The disc spins**, fast enough that the face decal blurs; a yoyo that does not
  turn reads as a coin on a string.
- Its **special runs the disc all the way round the hand**, string taut the whole
  way. The loop is driven by `skillCastT` — the honest "a special just fired"
  signal — rather than `abilityT`, which is only the skill cooldown and is already
  non-zero the moment the weapon is picked up. That distinction is why the first
  version of this drifted and never fired.

![yoyo](docs/screenshots/yoyo-cycle.png)

**Wand, Ice Staff and Void Scepter: casting now has a source.** All three idled
prettily and then did nothing at the moment the spell left. All three now read a
shared `castFlare()` — taken straight off the skill-flash timer the game already
keeps, with no state of its own — so on a cast:

- the wand's crystal swells, a shock ring bursts off it and the sparkles multiply;
- the ice staff's shard grows, its frozen suspension ring closes in and cold
  vapour falls away;
- the scepter's orb blooms a halo and its accretion ring is flung outward.

![implements](docs/screenshots/implement-cast-flare.png)

Each row is rest / mid-cast / full flare, driven by the real `skillFlashT`.

## Two tooling additions, because this could not be judged from code

You cannot review art by reading a `switch`. Neither of these existed before:

1. **`tools/verify/Gallery.java`** — renders the whole catalogue, twice: once as
   arsenal cards at real card scale, and once as the silhouette a fighter
   carries, with a `zoom` mode for a single weapon at 4× so a barb or a chain
   link can be checked, and a `bow` mode that steps a single bow through its draw
   cycle and release, the pistol, crossbow, sniper and chain hook through theirs,
   the flail through one whole swing, the yoyo through its whole cycle, and the
   three spell implements at rest and mid-cast — all driven by the real
   `update()` / `skillFlashT` rather than hand-picked values. Output goes through the existing display-list sink and
   `tools/verify/render_menu.py`. `Shots` also grew `bow-brace`,
   `bow-loading` and `bow-full-draw`: the real fighter, in a real match, at three
   points of the draw.
2. **A rasteriser fix.** `render_menu.py` mapped only the *bounding corners* of
   an oval through the current transform. On a rotated canvas — which is how
   every weapon is drawn — that inflated circles into wide axis-aligned ovals.
   Several weapons looked wrong in review *only* because of this: the flail head
   and the astral staff's sun were drawn as saucers. Rotated ovals are now
   sampled as polygons. Anyone regenerating the doc screenshots will see this
   correction.

Screenshots: `docs/screenshots/weapon-art-sheet-1.png` and `-2.png` are the full
catalogue rendered from this build.

## Verification

- `tools/headless/battery` — all probes green.
- `Draw` — 0 objects/frame on title, duel, spike arena and the both-drawers lobby.
- `LayoutAudit` (120), `JUnitSuite` (196), `PickerFlow` (88), `Harness` (41),
  `BugRegressions` (97), `ModeAudit` (59) — no failures. The arsenal grid still
  exposes all 50 cards in every mode's drawer.
- `WeaponHandling` (26) — the bow, firearms and flail assertions, plus:
  - the head hangs at rest (`+0.41 rad`), trails the swing and overshoots it
    (`+1.45` / `-0.63` against a `+0.41` rest), which is the lag being real;
  - the same flail duel is run twice, once with the head pinned to `±1.3 rad` on
    alternating frames, and the damage dealt is identical (`21` / `21`).

  the yoyo:
  - it sleeps on a short string, spins even at rest, is thrown to full extension
    on a swing, and runs its around-the-world loop off a real cast signal — all
    four checked in one assertion;
  - with the string pinned wide open on **every** frame, a whole magazine of
    throws still lands on exactly the same frames (`15/15`).

  and the firearms:
  - each firearm's full magazine is fired twice, once normally and once with
    recoil pinned to its maximum on **every** frame, and the frames every shot
    leaves on are identical (`pistol 19/19`, `crossbow 10/10`);
  - both weapons are actually seen cycling (`peak kick 1.00`);
  - the crossbow's string is drawn when loaded, springs forward on the shot and
    is hauled back by the reload.
- `Balance`, `CombatFeelAudit`, `SkillReliabilityAudit`, `RealismAudit` — unchanged,
  because no gameplay value was touched.

## Not verified

Physical-device appearance. These are the shapes the software Canvas renderer
produces; Android's own anti-aliasing will look slightly softer than the
supersampled PNGs in `docs/screenshots`. Touch feel and frame pacing are
untouched by this change and remain as measured in `docs/FIDELITY-AUDIT.md`.
