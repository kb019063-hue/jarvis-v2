# 0.3.12 — the menu, and the weapon picker as the shop

The two requests this round were "make the menu like the original" and "after you
press Duel Match, let people pick their weapon from the whole list, including the
ones they have not bought — that is where buying happens". They turned out to be
the same job, because the original's flow is exactly that: mode button, weapon,
map, fight.

## What the original menu looks like

The store listing and community wikis establish the game (`Supreme Duelist
Stickman`, Neron's Brother / Xeike and Neron, 2018) and its systems: 66 weapons,
46 maps, coins and EXP as the unlock currencies, one joystick where releasing is
the weapon skill, up to four players, and a house-rules list including gravity,
instant KO and the energy shield. The menu screenshot shows the arrangement:

- dark blue gradient background;
- a white logo plate with an orange ribbon, top centre;
- three stacked centre buttons with glyphs — **1 player** blue, **2 player**
  green, **survival** red/orange;
- a smaller **map editor** bar to the bottom right;
- sound and shield icons top left, social icons bottom left;
- stick figures flanking the buttons;
- a home-bar strip along the bottom.

0.3.12 reproduces that arrangement rather than the exact artwork:

| Original | Here |
|---|---|
| logo plate + ribbon, top centre | the same plate and ribbon, with the title and `0.3.12` |
| 1 player / 2 player / survival, stacked, blue / green / red | the same three, in the same order and colours, with stick-figure glyphs |
| map editor bar (bottom right) | ARSENAL bar, bottom right, opening the shop |
| sound / shield icons (top left) | a sound toggle, top left |
| social icons (bottom left) | SETTINGS, CUSTOMIZE and HOW TO PLAY, bottom left |
| flanking stick figures | two sparring silhouettes at the outer edges |
| home bar | a footer line, with the coin balance in the top-right corner |

BOSS and the football mode were added as chips on the row under the three main
buttons, so all six modes are reachable from the title without a separate menu.

## The picker is the shop

Every mode press goes through the same path:

```
TITLE --(1P / 2P / SURVIVAL / BOSS / QUICK)--> WEAPON PICKER --> ARENA GRID --> MATCH
```

The picker lists **all twelve weapons**, owned or not, in a card grid. Nothing is
hidden behind a filter or a second screen, so the roster and its prices are
visible in one place before every fight — that is where buying happens.

Owned and locked cards are drawn differently, and the detail strip under the grid
always describes the highlighted card:

- owned and equipped: `EQUIPPED`;
- owned, not equipped: `EQUIP`;
- locked: greyed card, padlock badge in the corner, coin-and-price tag at the
  bottom of the card, and in the strip a `BUY 250` button that is disabled when
  the balance is short.

Purchase rules, tightened this round:

- Only the **BUY** button spends coins. Tapping a card selects it, so a mis-tap
  costs nothing. The previous screen's "tap once to arm, tap again to buy" is
  gone — that was the one path where a stray second tap could charge you.
- A purchase unlocks and equips in the same step, and is written to
  `SharedPreferences` immediately, so it survives a kill.
- The price is checked against the live balance at the moment of the press;
  insufficient funds changes nothing and the button stays visibly disabled.
- The starter weapon is free and always owned, so the picker is never empty of
  something to equip.

## The arena grid

Once a weapon is chosen, the arena grid shows all twelve maps with the selection
as a highlighted card. On a wide window a side panel carries the loadout: the
weapon icon, name, damage and reach, then **CHANGE WEAPON** (back to the picker)
and **START MATCH**. Tapping an arena card only selects it; START launches. That
split is deliberate — the old grid started the match on the card tap, which made
it impossible to change your mind about the map without starting a fight.

## Verification

The menu work was driven by headless probes against the real `Game` class, and by
rendering the real draw commands to PNG so the layout could be inspected without
a device (`tools/verify/Shots.java` → `tools/verify/render_menu.py`).

| Probe | Result |
|---|---|
| `PickerFlow` — menu → picker → arena → match, buy rules, BACK chain | `checks=52 failures=0` |
| `MenuGraph` — every reachable screen and transition | `failures=0`, all 9 screens seen |
| `LayoutAudit` — every button inside the safe area, no overlaps | `checks=90 failures=0` |
| `InputAudit` — taps, drags, repeat purchases, edge taps | `checks=20 failures=0` |
| `Draw` — menu and match draw paths after pooling | `checks=2 failures=0`, `0.00 objects/frame` |
| `Fuzz` — 57,600 random input frames | `failures=0` |
| `ModeAudit`, `Timing`, `Persist`, `Sweep`, `Soak` | unchanged, all green |

Three stale probes were repaired as part of this: `Draw`, `InputAudit` and
`Fuzz` all still encoded the pre-picker flow (a card tap starting the match, and
a screen-id ceiling of seven). The `Fuzz` failure was the useful one — screen id
8 (`S_LOADOUT`) was outside the probe's allow-list, which is exactly the kind of
gap a monkey test is meant to catch.

The three Robolectric tests were updated to the new flow (arena card selects,
START launches) and typecheck against the stubs; they still cannot be executed in
this sandbox because the Maven dependencies are unreachable, so they run in CI
only.

## Renders

`docs/screenshots/01-title.png`, `10-weapon-picker.png`,
`10b-arena-picker.png` and `11-arsenal.png` were regenerated. The renderer also
produces a live match frame to prove it handles the world, not just menus.
