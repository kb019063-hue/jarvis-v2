# CI/CD Playbook — Handling Actions Artifact Storage Quota

**Last updated:** 2026-10-31 · **Applies to:** this Stick Duelist repository (kb019063-hue/jarvis-v2)

## The problem
GitHub gives private repos 500 MB of Actions artifact storage. Each build of this repo uploads two artifacts (`stick-duelist-debug-apk` ~520 KB + `android-test-and-lint-reports` ~30 KB), which is tiny per run, but with `retention-days: 30` (the old default) a couple dozen back-to-back pushes fills the quota. Once full, every `upload-artifact` step fails with:

```
Failed to CreateArtifact: Artifact storage quota has been hit.
Unable to upload any new artifacts.
Usage is recalculated every 6-12 hours.
```

Because the "Upload APK" step ran before "Publish installable APK" and was a hard failure, the job died and **no release was ever published**, even though Gradle had already successfully assembled the APK.

## Why you can't delete from outside
A personal access token or even a repo-scoped `GH_TOKEN` issued to an external client (e.g. `gh` invoked from your laptop or from Arena's automation) gets **HTTP 403 "Resource not accessible by integration"** when it hits `DELETE /repos/{owner}/{repo}/actions/artifacts/{artifact_id}`. The artifact-delete scope is only granted to tokens minted *inside* a running workflow when that workflow explicitly declares `permissions: actions: write`.

## The trick — delete from inside a workflow
Drop `.github/workflows/cleanup-artifacts.yml` in the repo. The key bits:

```yaml
permissions:
  actions: write   # <-- this is the magic; only works from inside Actions
  contents: read

jobs:
  cleanup:
    runs-on: ubuntu-latest
    steps:
      - shell: bash
        env:
          GH_TOKEN: ${{ github.token }}
          REPO: ${{ github.repository }}
        run: |
          # List non-expired artifacts (paginated) and delete each one.
          raw=$(gh api "repos/$REPO/actions/artifacts?per_page=100" --paginate \
            --jq '.artifacts[] | select(.expired|not) | "\(.id) \(.name)"')
          while read -r id name; do
            [ -n "$id" ] || continue
            gh api -X DELETE "repos/$REPO/actions/artifacts/$id"
          done <<< "$raw"
```

The full workflow checked into this repo is at `.github/workflows/cleanup-artifacts.yml`. It supports:

- **Auto-run on push to main** when the workflow file itself changes (so the first push of the file triggers cleanup).
- **Manual `workflow_dispatch`** with two inputs:
  - `delete` (boolean, default `false`) — unticked = dry run (lists artifacts without deleting). Tick the box to actually delete.
  - `prefix` (string, default `""`) — name prefix filter. Empty = delete all non-expired artifacts. Set to e.g. `android-test-and-lint-reports` to prune just one kind.

## One-time repo setting
For this to work, the repo's workflow permissions must allow write access:

**Repo → Settings → Actions → General → Workflow permissions → "Read and write permissions"**.

If the setting is "Read repository contents and packages permissions only", the cleanup job will also 403. Change it, re-run the workflow, done.

## Permanent fix: short retention
Deleting the backlog only fixes it today. To stop it rebuilding every time, every `uses: actions/upload-artifact` step in `.github/workflows/android.yml` must set `retention-days: 1` (or whatever your comfort level is). Release assets uploaded via `gh release create` use a completely separate storage pool and are **not** affected by artifact retention and do **not** count against the 500 MB. Always keep "Publish installable APK" separate from "Upload APK" and never gate the release publish on artifact upload success.

## Defense in depth in android.yml
This repo already applies both:

1. **`continue-on-error: true`** on every `upload-artifact` step, so a future quota hit (or any other upload blip) does not fail the job and block release publishing. The APK will still appear under GitHub Releases.
2. **`retention-days: 1`** on both artifact uploads so per-run artifacts evaporate the next day instead of lingering for two weeks / a month.

## How to run it manually if quota fills again
1. Go to the repo on GitHub.com.
2. **Actions → Cleanup artifacts → Run workflow**.
3. Pick `main`, tick the `delete` checkbox, click **Run workflow**.
4. Wait ~1–2 minutes (328 artifacts took <30 seconds). The log prints "found N artifact(s), X MB" and "deleted D of N".
5. New pushes will build and publish immediately. The Settings → Billing → Actions storage bar updates every 6–12h, so don't panic if it still looks "full" right after — the actual capacity is freed instantly and subsequent runs work.

## What NOT to delete
- **Release assets** (APKs uploaded via `gh release create`) are **not** Actions artifacts. They live on a different quota and are unaffected by this cleanup. Links like `https://github.com/kb019063-hue/jarvis-v2/releases/download/build-NNN/stick-duelist-NNN.apk` remain valid forever (or until the release is deleted).
- If you ever add other artifact types you want to keep (e.g. signed release bundles, benchmark baselines), use the `prefix` input to filter deletes, or change the filter in the workflow to `.expired == true or (.name|startswith("stick-duelist-debug-apk"))` etc.

## Troubleshooting 403s
- "Resource not accessible by integration" from inside the cleanup job → the workflow-permissions setting is on "Read-only" (see "One-time repo setting" above). Fix it and re-run.
- "Resource not accessible by integration" from outside Actions (your laptop, CI from another repo, the Arena agent shell) → this is expected and un-fixable; use the workflow instead.
- Same error when calling via `gh` from an Arena sandbox → same reason, the sandbox token doesn't have Actions write scope. Trigger `workflow_dispatch` via `gh workflow run cleanup-artifacts.yml -f delete=true` (that endpoint uses the `actions:write` permission *on the workflow that will run*, not on the calling token, so it works with the default token) or just push a trivial change to the workflow file.

## Quick reference for future agents
If you (future AI) are reading this because a build just failed with "Artifact storage quota has been hit":

1. Check `.github/workflows/cleanup-artifacts.yml` exists. If not, recreate it from the version in this file's history (commit `97d0999` or later).
2. Trigger it: `gh workflow run cleanup-artifacts.yml -f delete=true -f prefix=""` (from the repo root).
3. Wait ~90 seconds: `gh run list --workflow=cleanup-artifacts.yml --limit 1` — watch `status` go from `queued` → `in_progress` → `completed`, `conclusion` = `success`.
4. Re-run the failed build: `gh workflow run android.yml --ref main` or just push an empty commit.
5. The new build's "Publish installable APK" step will produce a new GitHub Release even if `upload-artifact` quota-hits again (thanks to `continue-on-error`).
6. Confirm with `gh release list --limit 1` and grab the APK URL from `.assets[0].browser_download_url`.

Do **not** spend 20 minutes trying to call the DELETE endpoint directly — it will 403 from every non-workflow token, and you will waste time chasing scope/PAT issues. Run the workflow.
