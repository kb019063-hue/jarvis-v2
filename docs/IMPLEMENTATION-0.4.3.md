# v0.4.3 — Reliable test-APK updates and closer combat framing

## Why Android kept refusing updates

The project publishes debug APKs from fresh GitHub-hosted runners. Previously `assembleDebug` had no project-specific signing key, so the Android Gradle plugin generated/used the runner's local debug keystore. That runner-local keystore was not saved or supplied to future jobs. Android only accepts an in-place update when the package ID and signing certificate match, and a lower version code can also be rejected. This workflow made repeated signing-certificate mismatches very likely; the player's device message was not recorded, so the exact cause of each prior refusal cannot be independently confirmed.

Starting in v0.4.3, all project debug builds use one deliberately **public test-only** key in `tools/test-signing/`, the package remains `com.arena.duelist.debug`, and Actions APK version codes increase with `GITHUB_RUN_NUMBER`. CI verifies the actual APK's application ID, signing certificate fingerprint, v2 signature and version code. It then assembles a second APK with the next version code and verifies that both certificates match before publishing the original APK. The release/store signing configuration is not changed.

**One-time transition:** the earlier runner-generated private keys were not retained. A stable-key APK cannot update an old APK signed with a different key. Removing the old installation erases its local data. Once the stable-key build is installed, later APKs made with the same key and a nondecreasing version code are designed to update in place without erasing data. CI exercises this on an Android 9 emulator, not the player's physical phone.

**Security:** the debug key and its password are public, so anyone can sign a modified test build. Install only from the project's own GitHub releases; this is not a production/store signing solution. A separate private release key and migration plan are needed for production. The identity and non-replacement requirements are documented in `tools/test-signing/README.md`.

## Camera

Close fighters can now reach a `2.0` maximum zoom instead of `1.45`, making them about 38% larger at the ceiling. Reframing after a fight spreads out still holds briefly to avoid pumping, then zooms in smoothly and somewhat sooner as the fighters regroup. Existing hard-fit and control/HUD visibility constraints still limit zoom for jumps, wide separation, edges/falls and 3–4-human Party. Football retains its separate full-pitch camera. This changes only the view, not combat or CPU rules.

## Verification

- `tools/headless/battery`: camera/CPU/combat and regression probes; `SmartCameraAudit` now checks close-up framing across all 36 maps and four view shapes and tests smooth regrouping as well as edge, fall and Party framing.
- `tools/test-signing/self-test.sh`: checks the APK verification gate accepts the pinned test identity and rejects a wrong package, version, signer, multiple signers, missing v2 signature and invalid APK signature.
- Android CI runs the real Gradle assemble and Robolectric tests, checks the certificate on two separately assembled APKs, and checks their increasing version codes. Pull requests also install both APKs in succession on an Android 9 emulator and check that weapon and coin preferences remain. A physical-phone installer test is still useful.
