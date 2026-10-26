> **Historical note (v0.3.31):** This file describes an earlier release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.31.md`. Do not use the numbers below as current totals.

# 0.3.11 — the long soak

0.3.10 ended with the game judged clean by a 300-match `Sweep` and a 22-program
battery. This round plays it much harder — **3,000 complete matches**, one
thousand more than asked — and finds two defects that only appear over volume.

## The soak

`tools/verify/Soak.java` runs complete matches across every mode with a bot that
actually plays: it grips the stick, walks, jumps, attacks, releases the stick to
cast the equipped skill, and in football and local play drives the second stick
too. Every frame is checked, every match is scored, and a match that does not
reach its result screen inside the format's own worst case is a stall.

`Soak 500` — 500 matches in each of six modes:

| mode | matches | avg s | max s | stalls | W/L/D |
|---|---|---|---|---|---|
| quick | 500 | 35.8 | 63 | 0 | 47/453/0 |
| local | 500 | 39.2 | 75 | 0 | 56/444/0 |
| survival | 500 | 15.7 | 36 | 0 | 0/500/0 |
| boss | 500 | 14.6 | 32 | 0 | 0/500/0 |
| football | 500 | 19.0 | 19 | 0 | 500/0/0 |
| football 2P | 500 | 48.7 | 49 | 0 | 250/250/0 |

```
matches=3000  stalls=0  exceptions=0  NaN=0
outcomes: 853 wins, 2147 losses, 0 draws (sum 3000)
coins: 250 -> 120275 (paid 120025 across the run)
peak per match: shots 7, drops 1, corpses 2; longest match 75 s
checks=6 failures=0
```

Six checks are enforced on every one of the 3,000 matches: the result screen is
always reached; a match never records more than one win or one loss; a finished
match always pays and never charges; the score never passes the mode's cap; no
frame ever contains NaN or Infinity in a position or a health value, a fighter
below the world, or a shot/drop count past 400/120; and nothing accumulates
across matches.

The first run at a 210 s cap reported one stall. It was the cap, not the game: a
legal duel can replay six drawn 90 s rounds (6 × (90 + 2.2 + 3.4) ≈ 573 s). Caps
are now set above each format's worst case — duel 620 s, boss 520 s, survival
420 s, football 170 s — and the stall count is 0.

## Defect 1 — the stick was refused during the countdown

`Game.pointerDown` returned early unless `phase == PH_FIGHT`. A thumb that
landed during the 3-2-1 countdown therefore never picked up the stick; the
player had to lift and press again once the fight started.

Found from the other end: a two-player football probe showed both fighters
frozen at their spawn points (P1 400, P2 1000, mean ball x 700) for a whole
match. After removing the early return:

| | before | after |
|---|---|---|
| 2P football probe | both fighters never move, 0-0 | fighters move, goals happen |

The early return was protecting nothing: `readControls()` only runs during
`PH_FIGHT`, `pointerUp()` only casts a skill during `PH_FIGHT`, and the two
tests that cover the countdown (`SmokeTest.countdownLocksInputAndClearsStaleMotion`,
`FootballRegressionTest.countdownAndPauseFreezeBallAndRejectPowerKick`) assert
that a press during the countdown cannot move, attack, jump or fire. They still
pass.

## Defect 2 — a 50/50 ball always went to player 2

`Football.update` resolved the ball against the players inside a loop over the
player array, writing the separation *and* the kick. Index 1 was therefore the
last writer, so whenever both fighters touched the ball in the same substep the
ball left along **P2's** aim.

Measured with the same geometry and every side swapped:

| scenario | ball left along | before | after |
|---|---|---|---|
| P1 left pushing right, P2 right pushing left | P2's aim (left) | — | neutral |
| P1 right pushing left, P2 left pushing right | P2's aim (right) | — | neutral |
| P1 alone pushing right | — | scores | scores |
| P2 alone pushing left | — | scores | scores |

The mirror pair is the proof: an engine that is fair cannot send the ball to the
same player's side twice with the picture flipped.

The fix gathers every toucher first and applies one result, so array order can
no longer decide anything:

- **one player on the ball** — unchanged. The ball is kicked at full strength
  (480 px/s plus up to 200 for run speed), exactly as before.
- **two players on the ball** — a shove. The ball is carried by how deep it sits
  inside each player, so the player winning the shove moves it, and a dead heat
  holds it still. The vertical hop of a clean kick is not re-applied, or a scrum
  would keep the ball in the air.
- A kick timer never decides a contest. Before the fix, the contest was settled
  by which player's 0.24 s kick cooldown happened to expire last.

A trapped ball is not a dead end: the player who stays on it takes it the moment
the other steps away, and either player can break a scrum with the release
skill, which is a 1,200 px/s power kick.

`tools/verify/ProbeFair.java` measures this directly and now runs as part of the
battery — 5 checks, `SYMMETRIC`:

```
P1 alone pushes right                          ok   R
P2 alone pushes left                           ok   L
dead heat mirrors                              ok    (0 / 0)
P2 steps away, P1 wins the ball                ok   R
P1 steps away, P2 wins the ball                ok   L
```

Three Robolectric tests in `FootballRegressionTest` pin the same rules in CI
(the suite is now 84 methods).

## Correction: the 0.3.10 football win rates were a bot artefact

I reported 265 wins / 2,735 losses and 205/295 for single-player football from
the 0.3.10 soak. Those numbers came from a bot that was accidentally favoured in
two ways, and they should not be read as measurements of the game:

1. **The bot jumped only for player 1**, on a random 1-in-64 frame. A jump lifts
   a fighter off the ball, so P1 kept breaking the CPU's press by accident. Both
   players now jump on the same frame.
2. **The bot never cast a skill.** It released the stick at the stick's *base*,
   which sends a zero vector and silently casts nothing. It now releases at the
   stick's real position, so both players fire their release skill.

Corrected, single-player football is decided by whether the bot shoots: with no
goal-directed shot it loses every match; with one it wins every match. That is a
statement about my bot and about the CPU's football attack, not about the
physics — and the CPU's football behaviour stays frozen until the difficulty
pass. Two-player football, where both sides run the same bot, is exactly
250/250, which is the same picture the mirrored probe measures.

## Everything else still passes

Full battery after the change (each program prints its own verdict):

| probe | result |
|---|---|
| `Sweep` | 300 matches, 0 stalls, 0 CPU self-deaths |
| `Stall` | 0/300 |
| `Clock` | duel ends at 572 s idle, football at 124 s with both players retreating |
| `Balance` | 4.8x fairness spread |
| `Risky` | 35 checks, 0 failures |
| `Harness` | 15 checks, 0 failures |
| `Draw` | 0.00 objects/frame |
| `TestMirror` | 23 checks, 0 failures |
| `WeaponHandling` | 13 checks, 0 failures |
| `ShieldTests` | 4 checks, 0 failures |
| `ClockTests` | 7 checks, 0 failures |
| `CpuClimb` | 41 checks, 0 failures |
| `Countdown` | 48 checks, 0 failures |
| `Zoom` | 0 fighter-frames outside the viewport (6,892 / 7,558 arena-frames) |
| `MapAudit` | 0 framing failures |
| `MenuGraph` | 0 failures, all 8 screens reachable |
| `ModeAudit` | 43 checks, 0 failures |
| `LayoutAudit` | 80 checks, 0 failures |
| `Timing` | 80.00 s round clock at 30/60/120/144 fps |
| `InputAudit` | 20 checks, 0 failures |
| `Persist` | 18 checks, 0 failures |
| `Soak` | 3,000 matches, 6 checks, 0 failures |
| `ProbeFair` | 5 checks, `SYMMETRIC` |
| `Fuzz` | 57,600 frames, 0 failures |

`Fuzz` (57,600 frames of random taps and drags across every screen and mode)
was also re-run after the change: `frames=57600 failures=0`.

## Files

- `app/src/main/java/com/arena/duelist/Game.java` — the stick can be grabbed in
  any phase.
- `app/src/main/java/com/arena/duelist/Football.java` — order-independent ball
  resolution.
- `app/src/test/java/com/arena/duelist/FootballRegressionTest.java` — three new
  tests (contested ball is neutral, the player left on it wins it, a lone touch
  is still a full kick).
- `tools/verify/Soak.java` — the long soak.
- `tools/verify/ProbeFair.java` — the football fairness probe.
