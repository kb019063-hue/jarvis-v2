# v0.4.1 — Performance follow-up

**Version:** `0.4.1`, `versionCode 39`

**Trigger:** the player reported lag during four v0.4.0 matches on the HUAWEI ANE-LX1. No diagnostic recording was made, so the current frame rate and exact bottleneck are unknown. The earlier ~23 fps report measured v0.3.32, not v0.4.0 or v0.4.1.

## Changes

### Direct reduced-size Surface buffers

`GameView` still uses the compatible software `SurfaceHolder.lockCanvas()` path. When quality requests a reduced resolution, it asks Android on the UI thread for a smaller Surface buffer using `setFixedSize`; the system composites that buffer to the view. `Game.drawToSurface` scales its drawing to the **actual** buffer dimensions while retaining the full view dimensions for layout, camera and touch. For a 2280×1080 view at the 0.55 tier, the requested buffer is **1254×594**, about 30% as many raster pixels as the full view. This is a pixel-count comparison, **not a predicted frame-rate gain**.

When the buffer is still too large during a resize, or an OEM does not accept the requested size, the existing cached offscreen Bitmap and filtered blit remain the fallback. If that allocation fails, drawing falls back to the actual Surface without retrying the same failed allocation every frame. A change to buffer size alone no longer resets the logical viewport or camera. View resizes, recreation, settings changes, and a return to native HIGH resolution are handled separately. Empty/failed Surface posts are no longer counted as rendered samples or fed to AUTO.

### Faster adaptation, simpler busy effects

| Setting | Requested scale | Behavior |
|---|---:|---|
| AUTO | 1.00 → 0.82 → 0.66 → 0.55 | Descends one tier per 30 sustained slow posted frames; recovers one tier only after eight fast windows during active combat. |
| HIGH | 1.00 | Full-quality fixed choice. |
| BALANCED | 0.82 | Fixed choice. |
| PERFORMANCE | 0.55 | Fixed choice prioritizing speed. |

A minimum buffer height of 360 pixels is retained when the view itself is at least that tall; on smaller views it stays at native height. A tier can therefore be visually simplified without reducing its physical resolution as far as the requested fraction on a small screen. Quality preferences remain persisted. Menus do not undo a tier learned in combat just because they are cheaper to draw.

At AUTO 0.66/0.55 and PERFORMANCE, hit/K.O. flashes become local contact blooms instead of full-screen alpha fills, and the software Canvas no longer rotates the entire world on impact. Directional shake, zoom, sparks, attack tells, damage numbers, K.O. feedback, visual weapon rigs and movement remain. Particle capacity is reduced to 96 for these tiers. HIGH retains the full impact flash and camera tilt; **Reduce Effects** remains an independent player preference. These are visual changes only: hit windows, damage, HP, movement, skills, CPU decisions and difficulty are unchanged.

### Telemetry correction

The old analysis overstated what `FrameHealth` proves. Its loop duration excludes the loop's explicit sleep but includes `lockCanvas`/posting, which may block on buffers or display pacing. The existing JSON field `dropped` counts work intervals exceeding the target; it is **not** a display presentation counter, and the data do not isolate CPU raster work from compositor waits. Historical documents now state that distinction. No telemetry is uploaded automatically.

## Verification

- `tools/headless/build.sh`: real API 29 compile plus stubs and test-source typecheck.
- `tools/headless/battery`: **42/42 probes green**, including `QualityAudit` **43/0**, `SurfacePerformanceAudit` **20/0**, `CombatFeelAudit` **49/0**, `RealismAudit` **25/0**, `JUnitSuite` **153/0**, `AllocAudit` **4/0**, `Fuzz` **57,600/0**, and `Sweep` **1,080/0 stalls**.
- Direct Surface tests cover five view shapes, real logical touch hitboxes, pending/ignored-size fallback, buffer-only callbacks, view resize/recreation, HIGH restoration, and cheaper hit effects. They exercise stubs, not an OEM compositor.
- `CombatFeelAudit` also compares a seeded live fight at HIGH and PERFORMANCE with direct Surface draws: authoritative traces match. Three representative traces also match both shipped v0.3.33 and v0.4.0 using `tools/headless/parity-baseline`.
- `RenderSurfaceTest` contains two native-Robolectric pixel/interaction checks; Android CI runs them with the rest of `testDebugUnitTest`. They are typechecked but not run by the no-pixel headless JUnitSuite.

**Limit:** no Android 9 hardware is attached here. A successful CI/headless run cannot establish how this build feels, whether the HUAWEI compositor accepts the requested size, or whether its frame rate improves. A brief subjective test is useful; a recording is optional and has no minimum duration.
