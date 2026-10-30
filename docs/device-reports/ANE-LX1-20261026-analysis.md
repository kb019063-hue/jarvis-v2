# Device soak analysis — HUAWEI ANE-LX1 (Android 9)

**Report:** [`ANE-LX1-20261026-2324.jsonl`](ANE-LX1-20261026-2324.jsonl)  
**Originally uploaded as:** root file `2091997` in commit `42e62dd` (no `.jsonl` extension). The byte-identical root duplicate was removed in the 2026-10-30 audit; this named report is the retained source of truth.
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

The recorder captured approximately **23 game-loop frames per second** on this device, below the intended 60 Hz target. It does not isolate CPU, GPU, compositor or Surface buffer waits.

| Metric | Measured | Gate | Verdict |
|---|---|---|---|
| Effective frame rate | **23.2 fps** (19,195 frames / 828.5 s) | smooth 60 fps | ❌ fail |
| p50 frame time | median **39.5 ms**, mean 41.5 ms | ≤ 16.7 ms | ❌ fail |
| p95 frame time | median **61.2 ms**, mean 61.3 ms | ≤ 20 ms | ❌ fail |
| p99 frame time | median **74.4 ms**, mean 75.0 ms | ≤ 33 ms | ❌ fail |
| Loop work intervals over target (`dropped` field) | **19,195 / 19,195 = 100%** | < 2% | ❌ fail |
| Long GC pauses | 0 (`gcCountDelta` / `gcTimeDelta` all zero) | none > 8 ms | ✅ pass |
| Audio/TTS | no `tts_*` / `sfx_*` failure events | none | ✅ pass |
| Lifecycle | one clean pause/resume, surface recreated once | no black/duplicate loop | ✅ pass |
| Touch events | no `action_cancel` or stuck-control events recorded | clean | no failure recorded (1P only; not proof of firmware behavior) |

All **165** five-second windows had `dropped == frames`: every measured loop work interval exceeded 16.67 ms. **Correction (v0.4.1):** although the explicit loop sleep is excluded, `lockCanvas` and `unlockCanvasAndPost` can themselves wait for buffers or display pacing. The recorded `dropped` field is a work-budget overrun count, not a measurement of display-presented frames; the report cannot attribute the delay to a particular rendering component.

## What the report does *not* show

- **No recorded GC events.** Every available GC delta is 0, though this alone cannot prove all memory behavior is healthy.
- **No recorded audio failure.** TTS and SoundPool produced no failure events.
- **No recorded lifecycle failure.** The single pause/resume at 780 s completed; this report alone cannot prove every fighter/input state was correct.
- **No clear progressive p50 slowdown.** A linear fit is slightly *negative* (about −2.5 ms over the full run). Android 9 did not expose the thermal status to this recorder, so throttling itself cannot be ruled out.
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

The game renders through the software `SurfaceHolder.lockCanvas()` path. At `2280x1080` the virtual coordinate system is scaled by **2.0** (`viewH=540`), so geometry and text are drawn into a full-resolution surface buffer. A headless display-list dump of a 1P match at this resolution contains roughly **240–300 Canvas operations per frame**; a 4P Party scene is closer to **470**. That makes raster and buffer work plausible contributors, but the report cannot measure them separately from Surface/compositor waits or prove a single cause.

## Follow-up status

- v0.3.33 introduced adaptive offscreen scaling and skill buffering. Its effect on this phone was not measured.
- v0.4.0 added combat-feel work without changing CPU strength or combat balance. The player subsequently reported lag after four matches, without a recording; that is meaningful feedback but does not identify the bottleneck.
- v0.4.1 reduces Surface rendering and combat-effect work and adapts faster. It still needs a real-device check; a short subjective test is useful, and a diagnostic recording is optional with no minimum length. See [`../IMPLEMENTATION-0.4.1.md`](../IMPLEMENTATION-0.4.1.md).

## Verdict

The Android 9 diagnostics export worked without ADB. The v0.3.32 run showed roughly **23 submitted game-loop frames/s**, with every measured work interval above budget and loop p95 about 61 ms. It did not identify the cause or measure actual display presentations. Later versions have not yet been measured on this device.
