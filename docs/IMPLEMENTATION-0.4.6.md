# 0.4.6: polished arcade menus and fight HUD

## Scope

The player chose a **polished arcade** refresh for both menus and the fight HUD, while keeping the colorful stick fighters. This is a drawing and wording update, not a combat or difficulty change.

- The title has a darker arcade nameplate, color-coded mode cards, full names for the formerly abbreviated mode chips, and captions for Settings, Help and Rewards. Primary mode cards and the mode-chip grid are wider; their actions remain the same.
- Buttons and selectable chips share a consistent surface, outline and contrast. Tappable lobby pills have arrows; the character pill uses two lines to keep the character name legible on compact screens. Character, gear, weapon and saved speed controls keep their existing actions.
- Settings toggles display **ON/OFF** in addition to color. The grouped guide covers movement, controls, attacks and modes. It explicitly distinguishes Config B's 1P combat use from Config A in Local Duel, 2–4 human Party, two-human objective modes and Football. One-human Party combat can use Config B.
- The match HUD groups each player's health and shield, fighter name, weapon, and ammunition/reload status into distinct side panels, with the clock and score centered. Text is measured and fitted into its lane for long weapons, all game modes and square or landscape screens. Football's goal score and first-to-three rule remain visible; 4P Party keeps all four health bars. The pause icon has a more visible outline but its touch area is unchanged.

Drawing still uses reusable `TextBuf` labels and cached Canvas helpers rather than new per-frame strings. Fighter physics, attack inputs, camera, CPU decisions, hit windows, match timing, weapon statistics, profile keys and storage are unchanged. UI labels use the same virtual 540-unit canvas and touch hitboxes as their corresponding controls; only the title mode-card widths changed.

## Verification and limits

- `UiPolishTest` checks full mode labels and destinations, grouped guide text and its Config B scope, actual settings toggle persistence, and measured HUD text bounds across six landscape/square sizes, all 11 modes, and all 50 weapons (including reload/ammo labels). It checks that drawing the HUD does not advance either clock. Its native Robolectric run measures Android `Paint` text widths; the offline headless run uses the stub's approximation.
- `LayoutAudit` covers menu hitbox bounds and overlap; `MenuGraph`, `PaceAudit`, `ControlConfigAudit`, `AllocAudit` and the full headless battery exercise navigation, saved character/pace, intentional control fallback and rendering allocations. Neutral-stage gameplay traces can be compared against the previous shipping commit with `tools/headless/parity-baseline`.
- CI assembles the signed APK, tests Android 9 in-place updates with saved preferences on an emulator, and touches Help, Settings, a rule toggle, character/pace and the match pause icon. Native screenshots include square title, guide and HUD frames. These checks are not a physical-phone FPS, battery or responsiveness benchmark.
- This stays offline and compatible with Android 9. The stable public test key allows updates from other compatible stable-key builds; an older differently signed build still requires an uninstall, which erases its local data. This key is public and is not for production release.
