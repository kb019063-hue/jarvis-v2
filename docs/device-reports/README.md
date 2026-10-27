# Device soak reports

Put the `.jsonl` files produced by the in-game **DIAGNOSTICS → SAVE REPORT** flow here, on the `main` branch.

## Naming

```
<device>-<YYYYMMDD-HHmm>.jsonl
```

Examples:

```
pixel3a-20261026-2031.jsonl
galaxy-a50-20261027-0912.jsonl
```

Use lowercase, hyphens, and a UTC-ish timestamp. A 30-minute report is normally under 100 KB, so it is fine to commit.

## How to get it here

1. On the phone, **SAVE REPORT** and choose Downloads (or Drive/Files).
2. Copy the file to this repository folder. Either:
   - use Git:
     ```bash
     git checkout main
     git pull
     cp ~/Downloads/stick-duelist-soak-*.jsonl docs/device-reports/<device>-<date>.jsonl
     git add docs/device-reports/
     git commit -m "device soak: <device> <date>"
     git push origin main
     ```
   - or use the GitHub web UI: open this folder on `main`, **Add file → Upload files**, and commit directly to `main`.
3. Tell the agent the exact path, e.g. `docs/device-reports/galaxy-a50-20261027-0912.jsonl`.

The agent will retrieve it without leaving its working branch:

```bash
git fetch origin main
git show origin/main:docs/device-reports/galaxy-a50-20261027-0912.jsonl
```

Then it can compute p50/p95/p99, dropped-frame rate, GC/thermal trends, and correlate `user_mark` / `action_cancel` / `tts_*` / `sfx_*` events with the frame data.

## Privacy

The report contains only telemetry: app version, device model/Android version, refresh rate, mode/arena settings, frame/GC/battery/thermal numbers, and event names. It does not contain contacts, accounts, location, or gameplay video. Still, review the `session` field before uploading if you consider the chosen mode/arena sensitive.

See [`../DEVICE-VALIDATION.md`](../DEVICE-VALIDATION.md) for the full soak protocol and acceptance gates.

## Events added in 0.3.33

`quality_auto_<pct>` / `quality_<MODE>` record render-scale decisions; `skill_fire`, `skill_buffered`, `skill_buffered_fire` and `skill_denied_cooldown` record special-skill input handling. These exist to make the performance and input fixes measurable on a real phone — see [`../DEVICE-VALIDATION.md`](../DEVICE-VALIDATION.md).

## Analyses

Each uploaded `.jsonl` can be accompanied by a Markdown analysis named `<device>-<date>-analysis.md`. The first one is [`ANE-LX1-20261026-analysis.md`](ANE-LX1-20261026-analysis.md), covering a 13.8-minute 1P run on a HUAWEI ANE-LX1 (Android 9). It found ~23 fps and 100% dropped frames with no GC/audio/lifecycle failures, and recommends render-scale and static-layer caching work.
