# v0.4.2 — Smart camera and expanded arenas

**Version:** `0.4.2`, `versionCode 40`  
**Goal:** follow the action more reliably, and make arenas bigger, more atmospheric and interactive while keeping the existing stick-fighter style, combat feel and AUTO performance approach.

The player reported that v0.4.1 feels smooth on AUTO. That is useful subjective feedback, not an FPS measurement; v0.4.2 still needs a phone playtest.

## Camera

- The frame follows **living** fighters, including a fighter passing an edge, jumping high or falling below the floor. It no longer clamps its focus to a point just above the floor or uses the arena rectangle as a minimum zoom.
- Close fights retain the previous `1.45` zoom cap. Separation widens the view quickly; a hard visibility envelope handles sudden warps/knockback, and a short hold plus slower recovery reduces zoom pumping. The camera can show some space outside the arena when needed rather than cutting a fighter off.
- Party tracks all living participants and reserves additional room for upper joysticks when three or four people are playing. Dead bodies do not pull the camera away, and the existing K.O./result freeze remains.
- There is no new camera shake or cinematic K.O. sequence. Framing and scale inevitably trade off: very wide fighter separation requires zooming out, particularly on a narrow display. Draw-only impact shake/tilt from the earlier combat-feel pass remains subject to its existing settings.

## Arena and scenery

- All **36 curated arenas** are 480 world units wider (240 per side). Their central spawn routes and existing tiers are retained. Edge hazards and certain edge portals/bumpers move outward with the new boundaries.
- Each map receives mirrored wing ledges, with several widths and heights, and one pair of interactions: jump pads, inward conveyor belts, skill pylons, moving platforms, bumpers, or updrafts. Existing interactives remain. The map picker shows the expanded platforms and markers for pads, belts, wind and other objects.
- Ten palette-based backdrop families provide parallax city, forge, sky, ice, grove, space, shrine, tech, mirage and stadium silhouettes. Custom-map themes and football get corresponding scenery, but **custom-map and football geometry and serialization are unchanged**.
- Lean quality tiers use fewer background primitives, and off-screen stage objects are culled only from drawing, not simulation. This carries forward the v0.4.1 AUTO/Surface approach, not a promise of a specific device frame rate.

This is an intentional map/gameplay change: bigger edges and interactive surfaces can change navigation, survival and the outcome or duration of a fight. Weapon damage, HP, speeds, cooldowns, attack hit windows and CPU difficulty/decision constants were not changed.

## Verification

- `tools/headless/build.sh`: game compiled against Android API 29 and stubs; all probes and test sources typechecked.
- `tools/headless/battery`: **44/44 probes green**. `SmartCameraAudit` **11/0** covers 36 maps and four view shapes, real falls, edge overscan, jumps, separation, recovery and four-player controls. `ArenaExpansionAudit` **14/0** checks all mirrored wings, six functional interactions, hazard labels, unchanged custom/football geometry and draw culling.
- `CpuClimb` **217/0**, `JUnitSuite` **154/0**, `TestMirror` **23/0**, `QualityAudit` **43/0**, `AllocAudit` **4/0**, `Fuzz` **57,600/0** and `Sweep` **1,080 matches / 0 stalls / 0 CPU self-deaths**. On the sampled city backdrop, HIGH issued 37 draw operations and PERFORMANCE 15; these are operation counts, not FPS.
- Three seeded authoritative combat traces on the **same wide, flat custom stage** match both v0.3.33 and v0.4.1 with `tools/headless/parity-baseline`. Actual Rooftop Dusk traces differ once fighters reach the old edge: the stage was deliberately widened. These sampled traces do not establish exhaustive combat parity.
- `RenderSurfaceTest` adds native-Robolectric raster checks for distinct scenery at HIGH/PERFORMANCE and for a visible wing pad. They run in Android CI, not the no-pixel headless JUnitSuite. Display-list/Pillow previews were also inspected; those previews are not screenshots from a phone.

## Known limits

`MapAudit`'s single-source jump test still flags one original upper platform each in Sky Gale, Solar Forge and Dynamo Foundry; the same three flags existed before this pass. `CpuClimb` covers actual CPU routes separately and passes, but neither probe proves every route or every fight configuration. No Android 9 device or physical FPS measurement was available for this build. A brief phone test near an edge, during a fall, and across a few map themes is useful; diagnostic recording is optional and has no minimum duration.
