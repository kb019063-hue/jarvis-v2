# Device soak analysis — HUAWEI ANE-LX1 (Android 9)

**Report:** [`ANE-LX1-20261026-2324.jsonl`](ANE-LX1-20261026-2324.jsonl)  
**Uploaded to `main` as:** root file `2091997` in commit `42e62dd` (no `.jsonl` extension). Copied here with a proper name for reference.  
**Retrieved with:** `git fetch origin main && git show origin/main:2091997`  
**Analysed:** 2026-10-27.

## Device / session

| Field | Value |
|---|---|
| Device | HUAWEI ANE-LX1 (P20 Lite class) |
| Android | 9 / API 28 |
| Display | 60.000004 Hz, surface `2280x1080` |
| App | `com.arena.duelist.debug`, `0.3.32`, `versionCode 36` |
| Mode | `1 PLAYER`, Quick Fight |
| Arena | Rooftop Dusk |
| Modifier | Standard Rules |
| Controls | Config B, sound + voice on |
| Duration | **828.5 s = 13 min 48.5 s** |
| Report rows | 165 (one per 5 s) + 12 events = 178 lines |

## Headline result

The recorder worked exactly as designed. The game, however, is **CPU/GPU-bound on this device** and missed the 60 Hz target for the entire run.

| Metric | Measured | Gate | Verdict |
|---|---|---|---|
| Effective frame rate | **23.2 fps** (19,195 frames / 828.5 s) | smooth 60 fps | ❌ fail |
| p50 frame time | median **39.5 ms**, mean 41.5 ms | ≤ 16.7 ms | ❌ fail |
| p95 frame time | median **61.2 ms**, mean 61.3 ms | ≤ 20 ms | ❌ fail |
| p99 frame time | median **74.4 ms**, mean 75.0 ms | ≤ 33 ms | ❌ fail |
| Dropped frames | **19,195 / 19,195 = 100%** | < 2% | ❌ fail |
| Long GC pauses | 0 (`gcCountDelta` / `gcTimeDelta` all zero) | none > 8 ms | ✅ pass |
| Audio/TTS | no `tts_*` / `sfx_*` failure events | none | ✅ pass |
| Lifecycle | one clean pause/resume, surface recreated once | no black/duplicate loop | ✅ pass |
| Multi-touch | no `action_cancel`, no stuck-control events | clean | ✅ pass (1P run only) |

All **165** five-second windows had `dropped == frames`. In other words, not a single frame in the run met the 16.67 ms budget. This is not a vsync/sleep artefact: `FrameHealth` measures only the work portion of the loop (simulation + `lockCanvas` + `game.draw` + `unlockCanvasAndPost`), so ~40 ms of real work per frame is the bottleneck.

## What the report does *not* show

- **No memory/GC problem.** Every GC delta is 0. The allocation-free HUD work from `0.3.31` is holding up on a real device.
- **No audio failure.** TTS and SoundPool produced no failure events.
- **No crash, no NaN/stuck fighter, no duplicate render loop.** The single pause/resume at 780 s was handled cleanly.
- **No progressive thermal throttle.** A linear fit of p50 vs time is slightly *negative* (about −2.5 ms over the full run). The worst windows are at startup and immediately after the 780 s resume, not at the end of a long heat soak.
- **Battery trend is unusable.** Charge went **75% → 79%**, so the device was almost certainly plugged in. `thermal=-2` is expected on API 28 because `PowerManager.getCurrentThermalStatus()` needs API 29+.
- **No subjective stutter markers.** No `user_mark` events were recorded, so I cannot correlate “it felt laggy here” with a specific window.

## Performance over time

| Bucket | Window | Mean p50 | Mean p95 | Mean p99 | Frames/s |
|---|---|---|---|---|---|
| 1 | 0–82 s | 50.9 ms | 71.5 ms | 82.1 ms | 19.8 |
| 2 | 82–165 s | 43.0 ms | 64.7 ms | 78.8 ms | 21.4 |
| 3 | 165–247 s | 38.3 ms | 54.9 ms | 71.4 ms | 25.6 |
| 4 | 247–330 s | 38.1 ms | 55.1 ms | 66.4 ms | 24.3 |
| 5 | 330–412 s | 39.0 ms | 53.0 ms | 69.6 ms | 24.1 |
| 6 | 412–495 s | 39.2 ms | 58.8 ms | 71.9 ms | 25.2 |
| 7 | 495–577 s | 39.1 ms | 58.8 ms | 72.5 ms | 23.7 |
| 8 | 577–659 s | 40.6 ms | 66.3 ms | 77.9 ms | 24.1 |
| 9 | 659–742 s | 39.0 ms | 64.2 ms | 76.5 ms | 23.5 |
| 10 | 742–824 s | 47.6 ms | 65.8 ms | 84.4 ms | 19.9 |

Steady state is a fairly consistent **~23–25 fps**. The first bucket includes JIT/warm-up; bucket 10 includes the pause/resume at 780 s and the worst single window:

```
t=788.9s  frames=61  p50=81.4ms  p95=110.4ms  p99=141.7ms  dropped=61
```

That post-resume spike suggests surface recreation / shader re-warm is expensive, but it recovers; it is not a permanent leak.

## Likely cause

The game renders through `android.graphics.Canvas` into a `SurfaceView`. At `2280x1080` the virtual coordinate system is scaled by **2.0** (`viewH=540`), so every `drawCircle`, `drawRoundRect`, `drawText`, gradient, particle and ragdoll joint is rasterised at full 1080p on a mid-range Kirin-class GPU. A headless display-list dump of a 1P match at this resolution contains roughly **240–300 Canvas operations per frame**; a 4P Party scene is closer to **470**. Even with zero allocations, that is a lot of anti-aliased geometry and text for this SoC.

This is consistent with the evidence: GC is quiet, memory is fine, but raw draw work is ~40 ms/frame. It is a **rendering-cost problem**, not a Java-allocation or lifecycle problem.

## Recommended next steps

1. **Add an internal render-scale / performance mode.** Render the world into an offscreen `Bitmap` at e.g. 0.75× or 0.6× of the surface resolution, then `drawBitmap` it scaled up. On this device 0.6× would cut fragment work by ~64% and could plausibly move p50 from ~40 ms toward ~16–20 ms. Keep hitboxes in virtual units so gameplay is unchanged.
2. **Cache static layers.** Arena backgrounds, gradients and non-animated decor should be drawn once into a Bitmap per arena/resize and blitted each frame, rather than re-issuing gradient/rect ops every frame.
3. **Trim per-frame Canvas work.** Reduce `save/restore` nesting, avoid re-creating `Paint`/shader state, batch particle draws, and consider a lower-detail ragdoll/particle mode when frame time exceeds a threshold.
4. **Profile with Perfetto/atrace** on this device to confirm whether the bottleneck is `Choreographer#doFrame` (CPU) or `RenderThread`/GPU completion. The existing `DEVICE-VALIDATION.md` has the commands.
5. **Re-test with a shorter 4P Party run** after the above. The 30-minute two-OEM gate can stay as a later release check; a 5–10 minute run is enough to see whether the render-scale change worked.
6. **Gameplay variety.** The tester reported the run was “boring”. Independently of performance, adding pacing/variety (dynamic events, mode rotation, escalating hazards, shorter objective rounds) would make validation runs less tedious and improve the game itself.

## Verdict

The **diagnostics pipeline is a success**: a real Android 9 device produced a complete, parseable report without ADB and the agent retrieved it from `main`. The **game performance on this device is the failure**: ~23 fps, 100% dropped frames, p95 ~61 ms. No crash, GC, audio or lifecycle defect appeared in this 13.8-minute 1P run. The next engineering priority should be render-cost reduction (resolution scaling + static-layer caching), followed by a repeat soak.
