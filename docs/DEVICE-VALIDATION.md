# On-device performance and fidelity validation

**Status:** release-gate protocol. The headless battery cannot run on ART, rasterise with the GPU, drive real multi-touch, or exercise OEM TTS/SoundPool implementations. This document is the procedure for the physical-device soak that remains after the `0.3.31` code fixes. It is intentionally a checklist with numbers, not a claim that the soak has already happened.

## Runtime instrumentation

`FrameHealth` runs inside `GameView` and logs one line every five seconds to logcat tag `StickDuelist/FrameHealth`:

```
frames=300 p50=8.2ms p95=17.9ms p99=31.4ms dropped=12 gcCountDelta=2 gcTimeDelta=6 battery=78% thermal=0 api=33
```

Fields:

| Field | Meaning |
|---|---|
| `frames` | Rendered frames in the five-second window. |
| `p50` / `p95` / `p99` | Frame-time percentiles from the ring buffer. |
| `dropped` | Frames whose measured duration exceeded the active 60 Hz / idle 30 Hz target. |
| `gcCountDelta` / `gcTimeDelta` | ART GC count/time deltas from `Debug.getRuntimeStat`; `-1` means unavailable on that runtime. |
| `battery` | `BatteryManager.BATTERY_PROPERTY_CAPACITY`; `-1` means unavailable. |
| `thermal` | `PowerManager.getCurrentThermalStatus()` on API 29+; `-2` means pre-29, `-1` unavailable. |
| `api` | `Build.VERSION.SDK_INT`. |

`onFrame()` only writes into a preallocated `long[]`, so telemetry itself does not add per-frame allocations. `tools/verify/FrameHealthAudit` proves the percentiles, dropped-frame count and report path headlessly.

## Device matrix

Run the soak on at least two OEMs with different SoCs:

- one mid-range device (e.g. Snapdragon 6-series / Exynos mid-range), API 24–29;
- one recent flagship or upper-mid device, API 30–34.

Install the debug APK produced by CI. Keep the device unplugged after starting the run so battery/thermal behaviour is real; record the starting charge level.

## 30-minute 4P Party soak

1. **Start logcat and Perfetto.**

   ```bash
   adb logcat -c
   adb logcat -s 'StickDuelist/FrameHealth:I' > framehealth.log &
   adb shell perfetto \
     -o /data/misc/perfetto-traces/duelist.pftrace \
     -t 30m \
     gfx view sched freq idle am wm binder_driver hal &
   ```

   On devices without `perfetto`, use `atrace` with the same categories and stop it after the run.

2. **Configure the worst-case scene.** Select `PARTY` with four human sticks, `4P FFA`, maximum combat effects, and a hazard-heavy arena (saws + lasers + jump pads). Keep the screen in landscape and disable battery saver.

3. **Drive four simultaneous pointers for 30 minutes.** Use a four-pointer test jig, a manufacturer multi-touch tester, or a scripted `adb shell input` sequence that keeps all four corner sticks active. Include at least 20 deliberate `ACTION_CANCEL` interruptions (home/recents/notification shade) and five orientation/surface resizes. The headless `MultiTouchAudit` and `Fuzz` probes cover the logic; this step covers real touch firmware and SurfaceView behaviour.

4. **Exercise audio explicitly.** With TTS enabled, trigger `Ready`, `Fight`, K.O. and match-result announcements. Confirm SoundPool effects fire on hit, shield break, pickup and goal. Repeat with TTS disabled and with the device locale set to a language with no US English voice data.

5. **Stop the trace and pull artifacts.**

   ```bash
   adb shell atrace --async_stop > trace.html          # if using atrace
   adb pull /data/misc/perfetto-traces/duelist.pftrace # if using perfetto
   adb shell dumpsys battery > battery.txt
   adb shell dumpsys thermalservice > thermal.txt      # or: adb shell cmd thermalservice
   ```

6. **Record p50/p95/p99 frame time, GC pauses, dropped frames, battery delta and thermal state** for each device. Open the Perfetto trace in `ui.perfetto.dev` and inspect `Choreographer#doFrame`, `RenderThread`, GPU completion and CPU frequency.

## Suggested acceptance gates

These are release gates, not headless assertions:

| Metric | Gate |
|---|---|
| p95 frame time | ≤ 20 ms (50 Hz) sustained |
| p99 frame time | ≤ 33 ms (one dropped frame) |
| Dropped frames | < 2% of rendered frames |
| Long GC pauses | none > 8 ms during active combat |
| Thermal | no sustained throttle below 45 fps in the final 10 minutes |
| Battery/thermal | no shutdown, no `THERMAL_STATUS_CRITICAL` |
| Multi-touch | no stuck stick after `ACTION_CANCEL`; all four fighters remain finite |
| Audio | no TTS init failure with a supported locale; SFX audible after load; no > 150 ms one-shot latency |
| Lifecycle | no black SurfaceView or duplicate render loop after five pause/resume cycles |

## Results template

| Device | API | SoC | Duration | p50 | p95 | p99 | Dropped | GC pauses | Battery delta | Thermal peak | TTS/SFX | Verdict |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| _fill_ | _fill_ | _fill_ | 30 min | _ms_ | _ms_ | _ms_ | _%_ | _ms_ | _%_ | _status_ | pass/fail | pass/fail |

Until this table is filled for at least two OEMs, `docs/FIDELITY-AUDIT.md` correctly keeps physical-device performance listed as an open validation item.
