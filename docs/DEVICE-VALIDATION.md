# On-device performance and fidelity validation

**Status:** release-gate protocol. The headless battery cannot run on ART, rasterise with the GPU, drive real multi-touch, or exercise OEM TTS/SoundPool implementations. Since `v0.3.32` the APK also contains an **in-app diagnostics recorder** that writes an exportable JSON Lines report, so a human can run the soak without ADB and upload the result to `main`. The first real report has since been captured and analysed — see [`device-reports/ANE-LX1-20261026-analysis.md`](device-reports/ANE-LX1-20261026-analysis.md). This document is the procedure for the **confirmation soak**, not a claim that the 0.3.33 improvements are validated on hardware yet.

## Runtime instrumentation

Two classes cooperate:

- `FrameHealth` runs inside `GameView` and samples every rendered frame into a preallocated ring buffer. Every five seconds it computes p50/p95/p99 frame time, dropped frames, ART GC deltas, battery percent and thermal status.
- `Diagnostics` is the optional file sink. It receives each `FrameHealth` snapshot through `FrameHealth.ReportSink`, adds lifecycle / touch / TTS / SoundPool / user-mark events, and writes one JSON object per line to a `.jsonl` file on a dedicated daemon thread. The render loop only offers preformatted strings to a queue, so the recorder does not add per-frame work.

Logcat still receives the same line every five seconds under tag `StickDuelist/FrameHealth`:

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

`FrameHealth.onFrame()` only writes into a preallocated `long[]`; `Diagnostics` writes at most once per five seconds plus rare events. `tools/verify/FrameHealthAudit` proves the percentiles, dropped-frame count and report path headlessly; `tools/verify/DiagnosticsAudit` proves the JSONL file, event markers and SAF export.

## Fast path: in-app recorder (no ADB, works on Android 9)

This is the path for a single tester who wants to send the agent a report.

1. **Install the debug APK built from `main`.** On push, CI publishes `stick-duelist-<run>.apk` as a GitHub release asset; allow unknown sources and install it. The debug build uses package `com.arena.duelist.debug`, so on **Android 9 (API 28)** the report folder is:

   ```
   Android/data/com.arena.duelist.debug/files/diagnostics/
   ```

   A normal file manager can browse that folder on Android 9. No storage permission and no PC are required.

2. **Open the recorder.** Go to **Settings → DIAGNOSTICS**. The modal shows the current status and the shortened file path.

3. **Tap RECORD.** The app creates `stick-duelist-soak-<UTC timestamp>.jsonl` and starts logging. The header records `versionName`, `versionCode`, `buildTag=diag1`, manufacturer, model, Android release, API level, display refresh rate, and a session descriptor (mode, party rule, human count, arena, modifier, control config, sound/voice flags).

4. **Run the worst-case scene.** Select `PARTY` with four human sticks, `4P FFA`, maximum combat effects, and a hazard-heavy arena (saws + lasers + jump pads). Keep the screen in landscape, disable battery saver, and play for as long as is practical. **Short runs are fine** — a 5–15 minute recording still gives frame percentiles, GC, battery/thermal and event correlation; 30 minutes is only a worst-case thermal-soak target. Use **MARK LAG** whenever something stutters; that inserts a timestamped `user_mark` event.

5. **Tap SAVE REPORT.** This flushes and closes the file, then launches Android's `ACTION_CREATE_DOCUMENT` picker. Choose **Downloads** (or Drive/Files) and confirm. The app copies the `.jsonl` there. No ADB command is needed.

6. **Put the file on `main`.** Commit the exported file to the repository, preferably as:

   ```
   docs/device-reports/<device>-<YYYYMMDD-HHmm>.jsonl
   ```

   See [`docs/device-reports/README.md`](device-reports/README.md) for the exact convention. Then tell the agent the path. The agent will run:

   ```bash
   git fetch origin main
   git show origin/main:docs/device-reports/<your-file>.jsonl
   ```

   and analyse the report directly from `main` without switching branches.

Example report (one object per line):

```json
{"type":"meta","schema":1,"buildTag":"diag1","startedAt":"2026-10-26T20:31:00Z","package":"com.arena.duelist.debug","versionName":"0.3.33","versionCode":37,"manufacturer":"samsung","model":"SM-A505F","display":"PPR1.180610.011","release":"9","api":28,"refreshHz":60.0,"session":"PARTY ARENA | PARTY · 4P FFA | humans=4 | fighters=4 | arena=Saw Mill | mod=Standard Rules | cfg=A | sound=true | voice=true","file":"stick-duelist-soak-20261026-203100.jsonl"}
{"type":"event","t":0,"name":"recording_started"}
{"type":"report","t":5000,"frames":300,"p50":8.2,"p95":17.9,"p99":31.4,"dropped":12,"gcCountDelta":2,"gcTimeDelta":6,"battery":78,"thermal":0,"api":28}
{"type":"event","t":12034,"name":"action_cancel"}
{"type":"event","t":152000,"name":"user_mark"}
{"type":"event","t":161240,"name":"quality_auto_66"}
{"type":"event","t":161880,"name":"skill_buffered"}
{"type":"event","t":162190,"name":"skill_buffered_fire"}
{"type":"event","t":1800000,"name":"recording_stopped"}
```

A 30-minute soak produces roughly 360 report rows plus events — well under 100 KB.


### New in 0.3.33 — events that answer "did the fix work?"

| Event | Meaning |
|---|---|
| `quality_auto_<pct>` | AUTO changed its internal render scale (`quality_auto_88` = 0.88). One per tier change. |
| `quality_<MODE>` | The player cycled GRAPHICS in Settings (`quality_AUTO`, `quality_HIGH`, `quality_BALANCED`, `quality_PERFORMANCE`). |
| `skill_fire` | A human special skill cast immediately and succeeded. |
| `skill_buffered` | A human skill press could not cast yet and was queued for up to 0.45 s. |
| `skill_buffered_fire` | A queued press was delivered as soon as the fighter could act. |
| `skill_denied_cooldown` | A press was refused because more than 0.45 s of cooldown remained. |

A high `skill_buffered` count with matching `skill_buffered_fire` confirms the input fix. A `quality_auto_*` event followed by lower p50/p95 confirms the render-scale fix.

## Confirmation soak for 0.3.33 / current v0.4.0

A short 5–15 minute run is useful; **there is no minimum recording length**. Build 166 isolates v0.3.33, while a current v0.4.0 APK also measures the new combat-feel effects. When comparing them, note the version and settings, and do not assume their frame costs are identical.

The first report (HUAWEI ANE-LX1, Android 9, 2280x1080) measured **23.2 fps / 100 % dropped frames / p50 39.5 ms** on `v0.3.32`. `v0.3.33` adds adaptive render scaling and fixes skill input buffering. To confirm:

1. Install the APK built from the `v0.3.33` (`versionCode 37`) build.
2. Open **Settings → GRAPHICS** and leave it on **AUTO** (the default). Optionally also try **PERFORMANCE** for a fixed 0.66 scale.
3. Start **RECORD**, play the same 1P Quick Fight on Rooftop Dusk for 5–15 minutes, and use **MARK LAG** on any stutter.
4. Tap skill buttons while being shot at — the report should contain `skill_buffered` / `skill_buffered_fire` pairs rather than lost presses.
5. **SAVE REPORT**, commit the `.jsonl` under `docs/device-reports/` on `main`, and tell the agent the path.

Success criteria for this confirmation run: p50 closer to 16.7 ms, p95 meaningfully below the old 61 ms, a lower dropped-frame percentage, and at least one `quality_auto_*` event. Battery must be recorded with the device **unplugged** — the first run was charging (75 % → 79 %), so its battery trend was unusable.

## Device matrix

For a real release gate, repeat the soak on at least two OEMs with different SoCs:

- one mid-range device (e.g. Snapdragon 6-series / Exynos mid-range), API 24–29;
- one recent flagship or upper-mid device, API 30–34.

Keep the device unplugged after starting the run so battery/thermal behaviour is real; record the starting charge level.

## 30-minute 4P Party soak (advanced ADB / Perfetto path)

The in-app recorder is enough to produce the report. If a PC with ADB is available, the following captures a system trace alongside it.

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

4. **Exercise audio explicitly.** With TTS enabled, trigger `Ready`, `Fight`, K.O. and match-result announcements. Confirm SoundPool effects fire on hit, shield break, pickup and goal. Repeat with TTS disabled and with the device locale set to a language with no US English voice data. Failures are recorded as `tts_*` / `sfx_*` events in the JSONL report.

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

Until this table is filled for at least two OEMs — preferably from JSONL reports committed to `docs/device-reports/` on `main` — `docs/FIDELITY-AUDIT.md` correctly keeps physical-device performance listed as an open validation item.
