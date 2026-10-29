# 0.4.5: character discovery and whole-match pace

## What the player asked for

The character controls in 0.4.4 were hard to find, and the fighting felt too fast at the STANDARD battle modifier. The player did not confirm that the in-match clock was actually racing, so a timing regression has **not** been established. This update makes the choices obvious and offers a reversible, saved whole-match pace; it does not lower CPU difficulty or change a weapon's individual statistics.

## Find and select characters

- The title's former unlabeled person icon is now the wide **CHARACTERS** button. The four choices are at the top of **CHARACTERS & STYLE**; the screen's **1P / 2P** selector controls which independent character and wardrobe is edited. Headgear, body color, back gear, and weapons remain independent of character.
- Pre-match lobbies include a **CHARACTER** cycle pill for P1 and, when a second human is selected, P2. **GEAR** retains the old headgear cycle. This includes Local Duel, 2-human objective modes and Party. In 3–4 human Party, P3 continues to share P1's character and back gear while P4 shares P2's; their Party colors and headgear use the existing default styling. The P2 preview and match now consistently use P2's saved color and gear when P2 is human. Football starts directly from the title, so use CHARACTERS first.
- Classic, Everyday, Trained and Ninja are cosmetic movement/rig styles, not gameplay classes; selecting them does not change their stats.

## Speed options and their real-world effect

The lobby and every match's pause menu expose **SPEED**, cycled in this order:

| Label | Simulation rate | Default | Real-time duration of a fixed simulation-time event |
|---|---:|---|---:|
| SLOW 80% | 48 ticks/s | Yes, including upgraded profiles without this preference | ~1.25× NORMAL |
| SLOWER 65% | 39 ticks/s | No | ~1.54× NORMAL |
| NORMAL 100% | 60 ticks/s | No; restores previous fixed-step pace | 1× |

A valid selection is saved in `match_pace`; a missing or invalid value falls back to SLOW 80%. The simulation still receives the same `1/60` second delta per update. The update budget is scaled for the entire live match, including fighters, CPU, weapons, projectiles, hazards, effects, countdown, objective/round clocks and match phases. Thus cooldown and hit-window durations are also stretched **in real seconds**, but not in simulation ticks or relative to the rest of the match. Menus and pause stay at 100%; input is applied at the next simulation step. Audio samples play at their ordinary playback rate.

At 80% or 65%, updates happen less often even if the device renders 60 frames/s: the draw loop can show the same state on consecutive frames. No physical Android 9 frame-rate or smoothness measurement has been made for this version. Existing hitch protection still discards elapsed time beyond 100 ms instead of applying a giant catch-up burst, so prolonged rendering stalls can make the match slower than the nominal setting; the percentage is not a promise of real-device FPS.

`GameView.StepClock` maintains a monotonic, integer nanosecond/tick-credit budget and never rounds up into the future. The surface loop now serializes starts/stops so repeated or concurrent callbacks cannot launch competing game loops; an interrupted join restores the caller's interrupt status. This protects against a possible duplicate-loop race but is not proof that the player's previous build had one. Settings and manually saved diagnostics use the installed package's actual version, including the `.debug` application ID, instead of stale hardcoded/reflection-based metadata.

## Verification and limitations

- `MatchPaceTest`: saved preference and corrupt-value fallback; character and pace interactions; pause in all 11 modes; rate budgets at 10–144 Hz; Android package metadata; identical 312-update fight traces at all three rates, exercising actual attacks, projectiles, damage and both ragdolls. Same simulation ticks take different wall times.
- `PaceAudit`: five screen sizes (including 2280×1080 and square); real hitbox taps for title, character screen, 1P/2P/objective/4P Party and football; all modes' pause controls; budgets at 10–240 Hz, jitter, stalls and backwards time; timed JVM `GameView` thread and concurrent surface callbacks. These are not a measurement of the user's phone.
- `LayoutAudit`, `CharacterMotionAudit`, full headless regression battery and neutral-baseline gameplay parity guard controls, hitboxes, visual alignment, CPU decisions and weapon physics in simulated time. CI builds the actual APK and exercises Android 9 preference-preserving updates and touchscreen character/pace controls on an emulator. No Android physical-device or battery/performance claim is implied by those checks.

The signed APKs are public-key **test** builds, not production-signed releases; see [`tools/test-signing/README.md`](../tools/test-signing/README.md). Older ephemeral-key installs may require uninstalling once, which removes their data. Compatible stable-key builds can update in place.
