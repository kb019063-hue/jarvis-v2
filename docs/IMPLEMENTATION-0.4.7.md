# 0.4.7 — Weapon art pass

**Scope:** the *drawing* of every weapon, in the arsenal grid and in the fighter's
hand. No damage, reach, cooldown, ammo, skill, hitbox or balance value changed.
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

## Two tooling additions, because this could not be judged from code

You cannot review art by reading a `switch`. Neither of these existed before:

1. **`tools/verify/Gallery.java`** — renders the whole catalogue, twice: once as
   arsenal cards at real card scale, and once as the silhouette a fighter
   carries, with a `zoom` mode for a single weapon at 4× so a barb or a chain
   link can be checked. Output goes through the existing display-list sink and
   `tools/verify/render_menu.py`.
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
- `Balance`, `CombatFeelAudit`, `SkillReliabilityAudit`, `RealismAudit` — unchanged,
  because no gameplay value was touched.

## Not verified

Physical-device appearance. These are the shapes the software Canvas renderer
produces; Android's own anti-aliasing will look slightly softer than the
supersampled PNGs in `docs/screenshots`. Touch feel and frame pacing are
untouched by this change and remain as measured in `docs/FIDELITY-AUDIT.md`.
