> **Historical note (v0.3.33):** This file describes the 0.3.32 release snapshot. Current
> behaviour, counts and validation live in `README.md`, `docs/HEADLESS.md`,
> `docs/BUG-HUNT-CURRENT.md`, `docs/DEVICE-VALIDATION.md` and
> `docs/IMPLEMENTATION-0.3.33.md`. Do not use the numbers below as current totals.

# Implementation Notes — `v0.3.32` (`versionCode 36`)

**Date:** 2026-10-26 · **Branch:** `arena/6a3e92ed-jarvis-v2` · **Theme:** make the physical-device soak doable without ADB, and make the report easy to hand back to the agent via `main`.

## What changed

A single user-facing feature: an **in-app diagnostics recorder** that writes a `.jsonl` soak report to app-specific storage and exports it through the Android document picker. This removes the PC/`adb logcat` requirement from the release-gate protocol.

### New / modified sources

| File | Change |
|---|---|
| `Diagnostics.java` | New singleton `FrameHealth.ReportSink`. Writes JSON Lines (meta header, 5-second report rows, event rows) from a daemon writer thread. Stores the file under `getExternalFilesDir(null)/diagnostics/`, exposes `start/stop/mark/copyTo`, and copies to a SAF `Uri`. |
| `FrameHealth.java` | Added `ReportSink` and `maybeReport(Context, ReportSink)`. `Log.i` still fires; the sink receives the same snapshot string. A broken sink is caught so it cannot kill the render loop. |
| `GameView.java` | Feeds `Diagnostics.get()` into `maybeReport`, and marks `surface_created` / `surface_changed_WxH` / `surface_destroyed` / `app_pause` / `app_resume` / `action_cancel`. Implements the new `Game.Host` diagnostics hooks by delegating to `MainActivity`. |
| `Game.java` | Added `Game.Host` **default** diagnostics methods (no other host needed edits), a `DIAGNOSTICS` button in Settings, a full-screen diagnostics modal (RECORD / STOP, SAVE REPORT, MARK LAG, CLOSE), `A_DIAG_*` actions, `diagOpen` state with back-button handling, `diagnosticsSession()` metadata, and `debugIsDiagOpen()`. Footer version bumped to `0.3.32`. |
| `MainActivity.java` | Wraps recorder start/stop/export on the UI thread, shows Toasts, launches `ACTION_CREATE_DOCUMENT`, handles `onActivityResult` via `Diagnostics.copyTo`, closes the recorder on destroy, and marks TTS/lifecycle failures. |
| `SoundFx.java` | Marks `sfx_load_failed_*`, `sfx_rejected_*`, `sfx_init_failed`, `sfx_play_failed_*` events. |
| `app/build.gradle` | `versionCode 35 → 36`, `versionName 0.3.31 → 0.3.32` (per `prompt.md`, every round bumps both). |

### Headless stubs

Added `android.content.Intent`, `android.net.Uri`, `android.content.ContentResolver`, `android.widget.Toast`. Extended `Context` (`getPackageName`, `getExternalFilesDir`, `getFilesDir`, `getContentResolver`), `Activity` (`startActivityForResult`, `onActivityResult`) and `Build` (`MANUFACTURER`, `MODEL`, `DISPLAY`, `VERSION.RELEASE`). Stub count **32 → 36**; the game still compiles against the real API 29 `android.jar`.

### Tests / probes

- New `tools/verify/DiagnosticsAudit.java` — 18 checks: file creation, meta header, session, parsed percentiles, direct `FrameHealth → ReportSink` path, events, stop event, suffix stripping, and SAF copy byte-for-byte equality. Added to `tools/headless/battery` (battery **36 → 37**).
- `SmokeTest.java` gained `diagnosticsRecorderWritesAndExportsJsonl()` — covers JSONL content, `Diagnostics.copyToFile()` export, and the Settings → DIAGNOSTICS → modal open/close UI path. `JUnitSuite` **146 → 147** checks. A Robolectric test cannot resolve a `file://` Uri through `ContentResolver`, so the production SAF path is proven headlessly by `DiagnosticsAudit` while Robolectric exercises the shared file-copy helper.
- `Game.Host` methods are `default`, so ~30 existing probe/test hosts compile unchanged.

### Docs

- `docs/DEVICE-VALIDATION.md` rewritten with the **no-ADB in-app recorder** fast path, Android 9 path (`Android/data/com.arena.duelist.debug/files/diagnostics/`), JSONL example, and the **commit-to-`main` → agent `git show`** retrieval workflow. The ADB/Perfetto path remains as an advanced option.
- New `docs/device-reports/README.md` with the report naming/commit convention.
- `README.md`, `docs/BUG-HUNT-CURRENT.md`, `docs/FIDELITY-AUDIT.md`, `docs/HEADLESS.md`, `tools/verify/README.md`, `prompt.md` and every historical-doc banner refreshed to `0.3.32` / `versionCode 36`, 45 probe sources, 37-probe battery, 147 JUnit checks.
- `docs/IMPLEMENTATION-0.3.31.md` now carries a historical banner.

## Validation

| Command | Result |
|---|---|
| `tools/headless/build.sh` | `STUBS=36 ANDROID_API_CHECK=29 GAME=52 HARNESS=91 TESTCHECK=7` |
| `tools/headless/battery` | **37/37 probes green** (~72 s) |
| `tools/headless/probe JUnitSuite` (×10) | `checks=147 failures=0` every run |
| `tools/headless/probe DiagnosticsAudit` (×10) | `checks=18 failures=0` every run |
| `tools/headless/probe AllocAudit` | title / duel / 4P HUD all **16.0 B/frame**, 3/3 budgets pass |
| `tools/headless/probe FrameHealthAudit` | `checks=8 failures=0` |
| `tools/headless/probe Fuzz` | 57,600 frames, 0 failures |
| `tools/headless/probe Sweep` | 1,080 matches, 0 stalls |
| `tools/headless/probe Balance` | `4.7s .. 8.8s = 1.9x` |

The only remaining release gate is still a human running the soak on real phones — but now the APK can produce the report itself, and the user can put that report on `main` for the agent to retrieve.

## Android 9 note

The tester is on Android 9 (API 28). `getExternalFilesDir(null)` maps to `Android/data/com.arena.duelist.debug/files/`, which is visible to normal file managers on API 28 and needs no permission. `ACTION_CREATE_DOCUMENT` is available from API 19, so the **SAVE REPORT** picker works on Android 9 without adding AndroidX or `FileProvider`. On Android 11+ the raw `Android/data` path can be hidden, but the picker still exports to Downloads/Drive.
