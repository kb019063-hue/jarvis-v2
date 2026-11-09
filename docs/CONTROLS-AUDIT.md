# Controls, Controller & Input Audit

> **Follow-up:** the two remaining ergonomics items in §3.1 and §3.7 are now implemented. `SETTINGS → EDIT CONTROLS` provides independent position/size editing, opacity, mirroring and presets; controls use density-aware sizes with 48 dp minimum action targets. See [`CONTROL-LAYOUT.md`](CONTROL-LAYOUT.md). The measurements below remain the historical audit that motivated that work.

**Date:** 2026-11-05 · **Branch:** `arena/d232afe4-jarvis-v2` · **Scope:** the whole touch-control path — `GameView` input plumbing, the `Stick`/`ActionBtn` gesture readers, the two control configurations, the 1P/2P/4P layouts, and the render loop that paces all of it.

> **2026-11-09 follow-up — overlapping action-button fingers.** `ActionBtn.grab()` used to reject a second DOWN while the first finger owned the button. When the first finger lifted, the still-present second finger had no owner and did nothing until it was lifted and pressed again. Newest DOWN now takes ownership, so the older UP is ignored safely. `InputAudit` covers movement-held Skill→Attack, Attack/Skill handoff, 64 overlapping taps and no phantom holds; `ControlsAudit` verifies that queued DOWN/UP transitions retain their order. Full battery: **49/49 probes green**, with `InputAudit 33/0` and `ControlsAudit 18/0`.

> **Verdict.** The control scheme is rich and mostly well hardened — buffered skill presses, pointer-ID multi-touch, hit-stop-safe evade deferral and a padded skill drag threshold are all genuinely good engineering. This pass found **eight real defects**, one of them player-visible in every match: *walking slowly sideways made the fighter dodge on its own*. All eight are fixed; `ControlsAudit` pins the seven control regressions (17 checks) and the new `StickPlacement` probe pins the player-placeable joystick (§2.8, 31 checks). The rest of the document lists what was measured, what was deliberately not changed, and the ranked improvement list.

---

## 1. What was validated

| Command | Result after this pass |
|---|---|
| `tools/headless/build.sh` | `STUBS=40 ANDROID_API_CHECK=29 GAME=63 HARNESS=125 TESTCHECK=17` |
| `tools/headless/probe ControlsAudit` (new) | `checks=17 failures=0` |
| `tools/headless/probe StickPlacement` (new) | `checks=31 failures=0` |
| `tools/headless/battery` | **48/48 probes green**, including `InputAudit 26/0`, `MultiTouchAudit 5/0`, `ControlConfigAudit 73/0`, `SkillReliabilityAudit 27/0`, `JumpFeel`, `AllocAudit`, `Fuzz` (57,600 frames) and `Sweep` (1,080 matches) |

The battery was green *before* the changes too — every defect below was invisible to the existing 47 probes, which is why they survived. Each one was reproduced with a throw-away probe first, then fixed, then pinned in `ControlsAudit`.

Stubs had to grow by three members to compile the new platform calls (`View.getRootWindowInsets`, `View.setSystemGestureExclusionRects`, `WindowInsets.getDisplayCutout` + a `DisplayCutout` stub, and `RectF.set(RectF)`/`RectF.inset`). They model "no cutout, no system gesture area", which is exactly how the headless tests should see a plain screen.

---

## 2. Confirmed defects, now fixed

### 2.1 [HIGH] A steady slow walk dodged by itself

**Symptom.** Push the stick gently to the side and hold it there — a normal walking speed — and the fighter rolls/dashes sideways without a second thumb movement. Measured on the old code: a 4-frame gentle walk (`dx ≈ 0.30`) followed by pushing harder evaded, spending the 1.25 s evade cooldown and throwing the fighter ~250 px across the arena. Because the fighter is invulnerable during the roll and `checkPerfectDodge()` pays `+25 %` Counter-Strike Surge for anything that connects, this also silently handed out free rewards.

**Root cause.** `applyStick()`'s held-nudge state machine used two thresholds that overlapped: "lateral" started at `EVADE_STICK_X = 0.28` and "returned to centre" accepted anything at or below `EVADE_NEUTRAL_X = 0.32`. For any deflection in **0.28 … 0.32** both predicates were true, so the sequence

```
frame N   : rising edge → nudgePhase = 1     ("pushed out")
frame N+1 : inNeutral   → nudgePhase = 2     ("returned to centre" — it never moved)
frame N+2 : horizStrong → triggerFighterEvade()
```

completed while the thumb was completely still. `nudgePhase == 2` also accepted a *held* deflection as the second nudge (`else if (horizStrong)` with no edge test), so even a walk that passed through the band once could fire on a later frame.

**Fix** (`Game.applyStick`, `EVADE_NEUTRAL_*`):
- The neutral window is now strictly inside the lateral one (`0.22` horizontal, `0.48` magnitude) and it is only valid while the stick is **not** lateral (`inNeutral = !horizStrong && …`).
- The second nudge must be a **rising edge** (`horizStrong && !prevHorizStrong`), i.e. the player really has to push out twice.
- Timeouts, the diagonal ratio, the guard-release protection and the lift-and-flick path are untouched, so the documented gesture still works in both configurations (pinned by four of the new checks, including a 0.23 s first nudge and both directions).

### 2.2 [MEDIUM] The gold "release to cast" chevron armed before the release could cast

**Symptom.** The stick turned gold (armed) at `mag >= 0.35`, but `triggerHumanAbility()` refused anything below `0.40`. A release at 0.35–0.40 showed "your skill is ready" and then did nothing — read by players as "the skill button is unreliable".

**Root cause.** Four unrelated magic numbers described one concept: `0.12` (dead zone), `0.26` (angle tracking), `0.32` (auto-attack), `0.35` (chevron), `0.40` (cast + intent capture).

**Fix.** Three named constants — `STICK_DEAD_ZONE`, `STICK_ATTACK_MIN`, `STICK_SKILL_MIN` — now drive the reader *and* `drawStick()`, so the chevron, the intent capture, the buffered-aim guard (`queueSkill`) and the cast itself test the same number. `ControlsAudit` proves a release at 0.30/0.38 is refused and at 0.60 casts.

### 2.3 [MEDIUM] One frame hitch dropped every control at once

**Symptom.** During a GC pause, a Surface resize or a thermal stall, all sticks and buttons released simultaneously mid-fight; the player had to lift and re-press. A `input_queue_overflow` diagnostic was recorded each time.

**Root cause.** `GameView.InputQueue` was a 128-slot ring with a single overflow policy: collapse the whole queue to one `CANCEL`. A dragging finger emits up to two `ACTION_MOVE` events per frame per pointer, so four fingers fill 128 slots in roughly 260 ms of stall — and every one of those 128 entries was a *position sample*, not a state change.

**Fix.** `offer()` now coalesces: a `MOVE` for a pointer that already has a queued `MOVE` overwrites the stored position instead of consuming a slot. `DOWN`/`UP`/`CANCEL` always take their own slot, so a release can never be lost and the `CANCEL` fallback is now practically unreachable. Behaviour is unchanged for the simulation — the loop already drained the queue before each tick, so only the newest position per pointer ever mattered.

### 2.4 [MEDIUM] Up to one extra frame of input latency from the idle sleep

**Symptom.** Every tap outside a live match (title, settings, lobby, weapon drawer, **pause menu**) could sit for a whole idle frame — 33 ms — before the game even read it, and then another frame before the result was drawn.

**Root cause.** The loop paced itself with `Thread.sleep(remaining)` at 30 Hz for non-match screens. Input produced by the UI thread could only be consumed when the sleep expired.

**Fix.** The loop now waits on the input-queue monitor (`idleWait`) instead of sleeping, and `offer()` notifies it. A press or a release wakes the loop immediately; a `MOVE`-only backlog does not (`hasPendingPress()`), which keeps an idle menu at its 30 Hz battery budget instead of redrawing for every drag sample. The frame schedule is self-correcting: after an early wake the loop still sleeps the remainder of the frame, so pacing, `StepClock` and `FrameHealth` are unchanged.

### 2.5 [MEDIUM] The pause button was about 27 dp on a phone

**Symptom.** Hard to hit while moving. The layout is normalised to `viewH = 540` units, so a "40×40" pause square is 40/540 of the screen height — 360 dp of height on a 1080p phone in landscape means **one unit ≈ 0.67 dp**, so the drawn glyph was ~27 dp and the touch target was *identical* to the glyph. Android's minimum is 48 dp.

**Fix.** `pauseRect` (drawn, unchanged) and `pauseHit` (inflated by `PAUSE_HIT_PAD = 14` and clamped to the view) are now separate: **68 × 68 units ≈ 45 dp** on a 360 dp-tall phone and ≈ 100 dp on a tablet. `pointerDown` hit-tests `pauseHit`; `drawControls` still draws `pauseRect`, so nothing on screen moves. 45 dp is still a shade under the 48 dp guideline on phones — see §3.1 for the dp-based sizing that would finish the job.

### 2.6 [MEDIUM] No safe-area or system-gesture handling

**Symptom.** The app runs edge to edge (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES` + immersive sticky) but every control offset was measured from the physical screen edge. On a landscape phone with a notch — including the **HUAWEI ANE-LX1 that produced the only device report in this repository** — the 3P/4P top corner sticks, the pause glyph and (on narrow windows) the attack cluster can sit under the cutout. On Android 10+ gesture navigation, the left/right edge back-gesture zones overlap the stick columns, so a thumb that starts a drag near the edge can be stolen by the system.

**Fix.**
- `Game.setSafeInsets(l, t, r, b)` (surface px, clamped, stored as logical units) is applied by `layoutControls()` to all four sticks, both button clusters and the pause button. Zero insets reproduce the previous layout exactly, which is why no existing test moved.
- `GameView.updateSafeInsets()` reads `getDisplayCutout()` (API 28+, wrapped in `try/catch` — some OEM builds throw while the window is re-created) and re-reads it after the first layout pass via `post()`.
- `GameView.applyGestureExclusion()` publishes two full-height exclusion strips over the left and right stick columns (`setSystemGestureExclusionRects`, API 29+), sized from the live control geometry by `Game.controlGestureExclusion()`.

`ControlsAudit` proves the insets move the sticks, the buttons **and** the pause hitbox together (the old pause spot stops working, the new one works), and that the exclusion strips actually cover the stick columns.

### 2.7 [MEDIUM] A slide across BUY spent coins permanently

**Symptom.** Every menu control in this game fires on touch-**down** (`handleMenuTap` from `pointerDown`), and the drawer's `BUY` button sits in the footer strip directly under the scrollable weapon list. A thumb that came down on BUY while reaching for the list — or a mis-tap followed by a slide — purchased instantly. There is no undo: `A_WEAPON_BUY` deducts the coins and calls `profile.saveDurable()` in the same action, so the purchase survives a restart.

**Root cause.** Press-to-act is the right trade for responsiveness on a large arcade button, but it is the wrong trade for the one control that spends a permanent resource. The drawer's *cards* were already protected (they only select, and the list scroll only activates on a tap that is not a drag); the footer action was not.

**Fix.** `A_WEAPON_BUY` is now armed on press (`pressCostPointer`, `pressCostRect`, `pressCostScreen`) and only fires on release **if the finger is still inside the same control on the same screen**. 26 logical units (≈17 dp) of travel, leaving the rect, a screen change, a second tap, a pointer cancel, a pause or a global control release all disarm it. Every other button still fires on touch-down, and the drawer's drag-scroll path is untouched.

`ControlsAudit` proves a real tap still buys exactly once and that a 70-unit slide off the button spends nothing and unlocks nothing; `PickerFlow` (88 checks: prices, double-charging, affordability) and `InputAudit` (three taps buy once) stay green.

### 2.8 [MEDIUM] The standing joystick was nailed to one corner - and could not have been grabbable anywhere else

**Symptom.** `Fixed 1P joystick` only chose between "the stick floats to the thumb" and "the stick stays where the code puts it". That position was a literal `92 + safeL, viewH - 92 - safeB` in `layoutControls`, identical on every device, with no control anywhere to change it. On a phone whose thumb rests further inboard - or with a case, a gesture bar or a rounded corner over that spot - the player's only options were a stick they cannot comfortably reach or no fixed anchor at all. The gap was visible before the first match, because the ring is drawn at that same position.

**Root cause.** Two separate things. The home was a constant, and the 1P input path tested `x < viewW * 0.50f` *before* calling `stickA.grabFixed`. That gate exists so the *floating* stick cannot swallow taps on the right half; applied to a fixed stick it would also have made any hand-placed anchor outside the left half completely dead - so the position could not have been changed even if something had written one.

**Fix.**

- `Profile.stickOffsetX/Y` store the player's own placement as a delta in logical units from the layout's default home (`stick_dx`/`stick_dy`), validated by `Profile.validStickOffset` (NaN/Infinity to 0, capped at ±2000). A delta rather than an absolute point, so it survives mode, aspect, resolution and cutout changes; `(0,0)` is the historical position, so no existing player's stick moves until they move it.
- `layoutControls` derives P1's home as `default + offset` and clamps it into a **placement box** (at least 26 units from the safe edge, at most 62 % of the width, at least 30 % of the height, at least 26 units off the bottom), then writes the clamped value back - so a thumb dragged past the limit resumes moving the ring the moment it comes back instead of first unwinding an invisible overshoot.
- **Settings, MOVE STICK** (new, on the same row as the existing `Fixed 1P joystick` switch) opens a placement editor that draws the *real* control at the real size over a dimmed settings screen, with a ghost of the default home and the placement box drawn in. Dragging writes straight into the profile offset, so the preview is literally the next match's layout. `RESET` restores the default, `SAVE` persists, and `BACK` - plus pausing or leaving the screen - restores the placement that was in use before the editor opened.
- The 1P `pointerDown` path grabs a **fixed** stick before the left-half gate (the gate still guards the floating stick), which is what makes an anchor anywhere on the screen playable.
- Turning `Fixed 1P joystick` on now announces that `MOVE STICK` repositions it - the switch alone gives no hint that the position is editable.
- `controlGestureExclusion` is capped at 220 logical units per side. Android discards *both* exclusion rects once either exceeds 200 dp, so an unbounded strip derived from a ring placed inboard would have silently unprotected the right-hand button column as well.

**Coverage.** `StickPlacement` (31 checks) walks the whole path: the settings row and its hitbox, open/close, one-for-one dragging, both clamp edges, resume-from-clamp, RESET, BACK-cancels, SAVE-persists, the next match using the saved home, the moved ring still driving the fighter, a resize re-deriving instead of pinning pixels, a fixed stick placed right of centre being grabbable (the gate bug), an absurd saved offset being clamped and written back, NaN rejection, the 3P party layout honouring the same placement, and the editor's own controls staying on screen and non-overlapping at 800x600. `Persist` (41 checks) pins the round-trip and the corrupt-value clamp, and `SmokeTest.joystickPlacementMovesTheStandingAnchorAndSurvivesPersist` mirrors it on device.

---

## 3. Measured, reviewed, deliberately unchanged

These are real observations, but each is either a deliberate trade-off or too invasive to change without a device session. They are listed with the numbers so a future pass can decide.

### 3.1 Control sizes are proportional to screen height, not to density

`1 logical unit = viewH/540`. On a landscape phone (≈360 dp tall) that means:

| Control | Logical | ≈ dp on a 360 dp-tall phone | Guideline |
|---|---|---|---|
| Movement stick (radius) | 74 | 99 (diameter) | ok |
| Attack button (diameter) | 86 | 57 | ok |
| Skill button (diameter) | 66 | 44 | slightly small |
| Pause (drawn / touch) | 40 / 68 | 27 / 45 | **was too small** (now borderline) |

On a 800 dp-tall tablet the same controls are ~2.2× larger in dp, i.e. the layout is "right" on tablets and small on phones. Sizing controls from `density` instead of screen height would make them consistent, but it changes every hitbox on every device, so it needs a device session. Recommended: `unitDp = 540 / (viewHeightDp)`, then define sticks/buttons in dp (≈49 dp stick radius, 48 dp buttons, 48 dp pause).

### 3.2 Rendering is blocked during the draw

`Game.drawToSurface()` is `synchronized` on the `Game` for the entire frame, and `GameView` calls `game.surfaceRenderScale()` (also synchronized) from the UI thread on every size/scale change. A resize or a scale change can therefore wait a full frame. Cheap improvement: publish the render scale into a `volatile float` before the draw and read that from the UI thread.

### 3.3 An over-budget frame gets no idle time at all

```java
} else {
    Thread.yield();   // frame already over budget
}
```

The yield is not a spin by itself — the frame is genuinely over budget, so the loop is busy drawing. The effect is that on a device which cannot hit the target (the ANE-LX1 report measured ~23 fps / 100 % dropped frames) the app performs back-to-back full-cost frames for the entire session, which is the worst thermal input for a phone that is already throttling. The adaptive AUTO tier is the real remedy; a 1 ms sleep after a run of over-budget frames would also give the compositor and the governor some room, at ≤ 1 ms of latency.

### 3.4 Menus, the pause overlay and the weapon drawer render at 30 Hz

`wantsHighFrameRate()` is only true for `S_PLAY && !paused`. Deflection is fine (battery), and §2.4 already removed the input-latency half of the cost, but drag-scrolling the weapon drawer is still visibly 30 fps. A middle ground: raise the target for ~0.4 s after any touch, or while a drawer drag is in progress.

### 3.5 Input is sampled once per tick, and only from current positions

- A flick that begins *and* ends inside one 16.7 ms frame is invisible to `peakHorizMag`; `MotionEvent.getHistoricalX/Y` would catch it (the queue would need to carry a peak, not just a position).
- `readControls()` is skipped entirely while `hitStop > 0`, so skill *releases* are deferred by the hit-stop (≤ ~0.1 s). The buffer makes this invisible in practice; worth knowing.

### 3.6 No controller support

There is no `onKeyDown`, `onGenericMotionEvent` or `KeyEvent` handling anywhere: a Bluetooth pad, a DeX keyboard or a gamepad is completely inert. The one-stick scheme maps to `AXIS_X/AXIS_Y` (left stick) + two buttons almost 1:1, so this is a contained addition with an obvious accessibility payoff.

### 3.7 No control customization

### 3.7 Still no control customization beyond position

§2.8 gives the player the joystick *position* - the one part of the layout this pass could fix without a design decision - but stick **size**, button size, dead zone, left-handed mirror and "flip the button cluster" are still hard-coded. Combined with §3.1 (sizes scale with screen height, not density) this is still the biggest ergonomics gap for real users, and the §2.8 placement editor is the natural hook for the rest: one editor, more handles.

### 3.8 Smaller notes

- `ACTION_MOVE` fans out to all eight control objects on every event (`pointerMove`), each with a `sqrt`. Measured cost is negligible (a few thousand `sqrt`/s), but a per-pointer `target` index would make it explicit.
- `requestUnbufferedDispatch()` on `ACTION_DOWN` (API 21+) would shave the input batching window on some devices.
- Config B's `atkBtnB`/`skillBtnB` are permanently disabled (`layoutControls` always sets them off, Config B being 1P-only), so the 2P button branch in `pointerUp` and `drawActionCluster` is unreachable code. Harmless, but it reads like a supported feature.
- A skill refused by cooldown in **Config A** is silent (no `deniedT` equivalent on the stick); Config B shows `COOLDOWN 2.3s`. A short red rim pulse on the stick would close that loop.
- `readHumanFighterControls` resets `setJumpInputHeld(false)` every frame, which is what makes a thumb lift produce a short hop; that invariant is load-bearing and undocumented outside the code — worth a test (`JumpFeel` covers the timing, not the thumb-lift path).

---

## 4. Regression coverage added

`tools/verify/ControlsAudit` (17 checks, added to `tools/headless/battery`):

| Check | Pins |
|---|---|
| steady lateral walk never dodges | §2.1, 7 deflections × 2 configurations |
| slow walk with vertical drift never dodges | §2.1, four drift angles |
| held double-nudge still dodges (A and B) | the documented gesture survived the fix |
| …to the left / after a 0.23 s first nudge | direction and timing independence |
| release inside the dead zone never spends the skill | §2.2 (0.30, 0.38) |
| release past the threshold fires the skill | §2.2 (0.60) |
| Config B: the stick never attacks and never casts | the core promise of the default scheme |
| pause has a padded target and no stray hit area | §2.5 |
| cutout insets push sticks and buttons inward | §2.6 |
| the pause hitbox follows the safe-area layout | §2.6 (hitbox and glyph move together) |
| gesture exclusion covers both stick columns | §2.6 |
| 200 drag samples coalesce and the release still arrives | §2.3 |
| only a press or release wakes an idle render loop | §2.4 |
| a real tap on BUY still buys exactly once | §2.7 |
| sliding off BUY never spends coins | §2.7 |

`tools/verify/StickPlacement` (31 checks, added to `tools/headless/battery`):

| Check | Pins |
|---|---|
| an untouched profile keeps the 92,448 corner home | §2.8, backward compatibility |
| the default layout still excludes the whole stick column | §2.6/§2.8, no regression |
| Settings offers MOVE STICK, on screen, no overlap | §2.8 (the settings row) |
| MOVE STICK opens the editor at the real control | §2.8 |
| dragging moves the ring one-for-one | §2.8 |
| the drag is stored as an offset from the default | §2.8 (persistence shape) |
| a drag past the right limit / above the top edge stops | §2.8 clamp |
| dragging back from a clamped edge resumes immediately | §2.8 write-back |
| RESET restores the default home | §2.8 |
| BACK closes and cancels the move | §2.8 |
| SAVE keeps the position and closes | §2.8 |
| a new match uses the saved position | §2.8 |
| a thumb on the moved ring still drives the fighter | §2.8 input path |
| a resize re-derives the placement | §2.8 (delta, not pixels) |
| a fixed stick placed right of centre is grabbable | §2.8 (the left-half gate) |
| a push up from the placed anchor still jumps | §2.8, the stick's other gestures |
| a placed ring cannot inflate the gesture-exclusion strips | §2.6/§2.8, the 200 dp limit |
| an absurd offset is clamped and written back | §2.8 |
| a NaN offset is rejected | §2.8 |
| the 3P party layout honours the same placement | §2.8, every mode |
| the editor fits an 800x600 window | §2.8 layout |

## 5. Files changed

| File | Change |
|---|---|
| `app/src/main/java/com/arena/duelist/Game.java` | evade gesture rising-edge + non-overlapping neutral window; `STICK_*` threshold constants used by reader and drawing; `setSafeInsets`, `controlGestureExclusion`, `pauseHit`, guarded `layoutControls`; armed/fire-on-release `A_WEAPON_BUY`; player-placed joystick (`stickHomeX/Y`, the placement box, `A_STICK_PLACE/SAVE/RESET/CLOSE`, `drawStickPlacement`, fixed stick grabbed ahead of the left-half gate) |
| `app/src/main/java/com/arena/duelist/GameView.java` | `MOVE` coalescing, `hasPendingPress`/notify, `idleWait` loop pacing, cutout insets, system gesture exclusion |
| `app/src/main/java/com/arena/duelist/Profile.java` | `stickOffsetX/Y` + `validStickOffset`; `stick_dx`/`stick_dy` load and save |
| `tools/verify/ControlsAudit.java` | new probe (17 checks) |
| `tools/verify/StickPlacement.java` | new probe (31 checks) - player-placed joystick |
| `tools/verify/Persist.java` | placement round-trip and corrupt-float clamp (41 checks) |
| `app/src/test/java/com/arena/duelist/SmokeTest.java` | `joystickPlacementMovesTheStandingAnchorAndSurvivesPersist` |
| `tools/headless/battery` | runs `ControlsAudit` and `StickPlacement` |
| `tools/headless/stubs/...` | `View.getRootWindowInsets`, `View.setSystemGestureExclusionRects`, `WindowInsets.getDisplayCutout`, `DisplayCutout`, `RectF.set(RectF)`, `RectF.inset` |
| `docs/HEADLESS.md` | probe table/count |
| `README.md` | controls section note |

## 6. Verification boundary

Everything above is proven in the headless engine: same `Game` class, same draw calls, real pointer IDs, real tick loop. What it **cannot** prove is feel on glass:

- whether 45 dp is genuinely comfortable for the pause button (it is still under 48 dp on a 360 dp-tall phone);
- whether the excluded gesture strips are honoured by a given OEM's back-gesture implementation;
- actual tap-to-photon latency, and whether the wake-up change is perceptible;
- how the cutout insets look on a real notched device (the only device report in the repo is a HUAWEI ANE-LX1, and it predates this change);
- the double-nudge timing with a real thumb (the probe uses exact 16.7 ms steps; capacitive input jitters);
- whether the placement box is the *right* box. It is a reasoned guess — never behind the thumb's arc, never under the notch, never on the buttons — and a device session may well want it taller or wider.

## 7. Recommended next work, in order

1. **Device soak on the ANE-LX1** with the diagnostics recorder: confirm the pause target, the notch-aware 4P layout, the gesture exclusion, the reach of a placed joystick and the absence of `input_queue_overflow` / `action_cancel` events during normal play.
2. **Sizing in dp, not screen-height units** (§3.1) — the one change that would help every phone user, with a settings handle for stick scale; the §2.8 placement editor is the obvious home for it.
3. **Gamepad support** (§3.6): axes → stick vector, two buttons → attack/skill, plus `onKeyDown` for pause/back.
4. **Cheap loop work** (§3.2, §3.3): volatile render scale to keep the UI thread off the draw lock, and a 1 ms sleep instead of `yield()` when over budget.
5. **Config A cooldown feedback** and a haptic tick when the chevron arms — both close "did my input register?" gaps without touching the simulation.
