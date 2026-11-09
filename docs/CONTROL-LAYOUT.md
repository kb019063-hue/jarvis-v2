# Control layout editor and density-aware targets

## Player controls

Open **Settings → EDIT CONTROLS**, beside **Fixed 1P joystick**.

- Tap **Joystick**, **Attack**, **Skill**, or **Pause** in the live preview to select it. A gold outline identifies the selection.
- Drag the selected control to move only that control. Positions are stored independently as offsets from the layout defaults and are clamped to the usable safe area.
- **SIZE −/+** changes the selected control in 10% steps, from 70% to 160%.
- **OPACITY −/+** changes the complete controller in 10% steps, from 25% to 100%.
- **MIRROR** swaps the movement and action sides in one-player modes. The floating joystick accepts touches on that same side. Same-device multiplayer deliberately keeps P1 and P2 in their original corners.
- **PHONE**, **TABLET**, and **LEFT HAND** are built-in starting presets. Tablet uses 115% action/joystick sizing and 90% opacity; Left Hand enables mirroring.
- **FIXED** retains the existing standing-versus-floating joystick choice.
- **RESET** restores the Phone defaults. **SAVE** persists the complete active layout. **BACK** restores all positions, scales, opacity, and mirroring from the editor-entry snapshot.

The preview calls the same renderers and layout code as a real match. Attack, Skill, and Pause remain available in the editor even when Config A is selected, so their positions can be prepared before switching to Config B.

## Density and touch targets

The game still uses its 540-unit-high logical viewport and retains the historical default control positions. Visual control sizes now convert Android density-independent pixels with:

```text
logical units = dp × display density / viewport scale
```

On a typical 360 dp-tall landscape phone, the default joystick and Attack sizes match their previous dimensions. Skill's default visible diameter is now 48 dp instead of approximately 44 dp. On larger/higher-resolution viewports, controls no longer grow merely because the viewport has more physical pixels.

Attack, Skill, and Pause have separate visual and touch geometry:

- Attack and Skill use at least a 48 dp touch diameter.
- Pause uses at least a 48 dp touch width and height while retaining its quieter glyph.
- Reducing a control's visual scale does not reduce its target below 48 dp.
- Position clamping accounts for the hit target, not only the visible glyph, so the minimum target remains on screen at safe-area edges.
- Existing display-cutout offsets, safe areas, and Android gesture-exclusion handling remain active.

These changes affect presentation, positioning, and hit-testing only. Attack behavior, joystick thresholds, aiming, gestures, cooldowns, damage, CPU logic, and match pacing are unchanged.

## Persistence and validation

`Profile` validates and persists every independent offset, scale, opacity, and mirror value. Missing preferences retain the original defaults; NaN, Infinity, and out-of-range values are rejected or clamped.

`tools/verify/ControlLayout.java` adds 24 checks covering physical size consistency, minimum targets, independent dragging and scaling, opacity, presets, mirroring, Save/Back, lifecycle-safe cancellation, local-multiplayer separation, and small-window editor hitboxes. `Persist.java` now has 45 checks, including the new preference round-trip and corrupt-value handling.

The full headless battery contains 49 probes. The implementation also passes Android API 29 compilation and Robolectric source typechecking. Real-device thumb comfort and OEM touch behavior still require an on-device session.
