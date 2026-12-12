# Initial concept registry
2026-12-12. All 16 source videos inspected via five sampled frames at approximately 5/25/50/75/95% of each clip. Visual observations only, no source physics inference or audio review. All original concept implementations pending. Preserve existing handoff IDs and meaning; names below are internal working titles. Source assets not bundled.
| ID | Working title | Visual reference observed | Original rule / acceptance target |
|---|---|---|---|
| 01 | Marble Fountain | Different drop height; marble stream, lever-like geometry, changing heights and particles | user adjusts drop height; measurable trajectory/energy and reset |
| 02 | Self-Building Wall | The ball builds the wall; irregular radial colored boundary closes inward | collision adds bounded cells, no overlap or trapped invalid state |
| 03 | Sphere Evolution | It took 174 bounces; growing luminous sphere, trail, finale | adjustable growth law, radius bounds and reproducible finale |
| 04 | Beyond the Universe | How Many Folds; scale from coin to cosmic structures | theoretical thickness t*2^n; verified scale labels, not literal fold feasibility |
| 05 | Flag Arena | Six Nations; colored flag bodies and wedge trails, elimination | configurable competitors and fair seeded elimination rules |
| 06 | Chromatic Breaker | Which song is the bouncing balls playing; colored numbered layers disappear | layered destruction with original sound mapping; no copied songs |
| 07 | Multiplication Reactor | Every ball touches gear; rotating curved barrier, increasing density | capped spawn, grid broadphase, stable particle counts |
| 08 | Helix Railway | Cargo train on helix around cylinder | spline arc-length motion, wagon spacing and camera |
| 09 | Recursive Squares | 1,9,81,729,6561 square arrangements | exact 9^n subdivision, instancing, controllable depth |
| 10 | Polygon Evolution | Monogon to circle; polygons between V barriers and nesting | side-count/fit geometry, explicitly treat degenerate monogon as conceptual |
| 11 | Beyond the Moon | Cutting Moon; successive size labels down to Planck length | logarithmic scale camera, verified sizes; theoretical visualization, no physical cutting claim |
| 12 | Hexa Particle Field | _instalike; hex grid and colored clusters appearing/disappearing | neighbor rule, bounded occupancy and repeatable loops |
| 13 | Terrain Odyssey | GOIN SpringEnv30; rolling object on track, landscapes, jumps | player input, obstacle traversal, checkpoints and camera |
| 14 | Marble Orchestra | Each marble brings a new sound; 3D colored pillars and marbles | mechanical event chain, timestamped original synthesized notes, A/V sync |
| 15 | Shape Labyrinth | Can Any Shape Reach the Center; rotating ring gaps, different shapes | shape-specific collision/gap rules, success condition, reset |
| 16 | Cube Continuum | Satisfying Cube Roll and Fit; colored tiled surfaces, rotating cube and cavities | coordinated pivot rotation and exact closed-loop transforms |
All require unique visual direction, play controls, deterministic seed where useful, parameter schema, lifecycle and export compatibility. Original handoff broad labels retained; visual references do not establish exact mechanics. Scientific and music claims must be independently checked.

## Implementation milestone
09 Recursive Squares: initial source implemented in engine-core/RecursiveSquares.kt and app/SquaresRenderer.kt. Counts 1/9/81/729/6561, reversible subdividing animation, palette and interactive control; original rules. Unit tests written, CI/device status in TEST_REPORT.md. Other 15 concepts remain planned.

## Device feedback
09 Recursive Squares: physical launch and visible GPU rendering through 6,561 tiles observed in owner recording; depth and palette changes and playback state observed. Foundation visual polish, precise transition timing, lifecycle and sustained performance still pending. Other concepts remain planned.

## Build-2 studio upgrade / 2026-12-12
Owner requested premium UI, background changer, custom color choices, multiple visual styles, premium 3D-look app icon. Implemented dark native studio shell, separate scrollable control panel, six backgrounds, four backdrop modes, six palettes, independent RGB color pickers for background and both tile colors, five shader materials, persisted look settings, adaptive vector launcher icon with shaded cube geometry, and render callback FPS/max interval display. This is 2D shader styling, not a full 3D physics scene or final UI. Kept Build-1 mechanics and diagnostics. Added landscape codec capability query and isolated 30-frame 720x1280 AVC EGL surface/mux/extractor probe; actual phone test pending, no scene export or playback verification yet. Release workflow may now be triggered by explicit build-number request file push, in addition to manual dispatch, to avoid user build management. Installer accepts exact signed workflow push or dispatch; signature and pin gates unchanged. Build-1 release preserved. No signing regeneration. Full CI and device tests pending.

## Build-2 reference comparison
#09 exact inspiration: 1 → 9 → 81 → 729 → 6561 🤯(480P).mp4. Original frames inspected again: separated multicolor small squares expand to fill grid, apparent extrusion/shadow, centered count. Build-2 visual controls and rendered grids observed on phone, but motion/visual benchmark still not met. Independent growth/settling animation and multicolor treatment proposed. No other concept added.

## Build-3 core-engine expansion / 2026-12-12
Owner directed continuing per original Development Workflow v1.1 section 10, not completing one concept before another. Reopened ZIP and device handoff. Phase 2 scene lifecycle and phase 3 representative prototypes take priority; phases may overlap without skipping quality gates. Build-3 adds independent #07 Multiplication Reactor inspired by Every ball that touches the gear multiplies, alongside #09 Recursive Squares. Shared pure Kotlin StudioSession owns registry, active scene, clock, reset, pause and speed; switching closes prior scene, resets new scene, keeps UI look and one GL context. New original bounded rotating-gear collision/spawn rules, 6 starting particles, configurable 64–1024 cap, deterministic seed, no inter-particle collisions in this prototype, instanced GLES buffer rendering with shared styles/background. Library selector exposes two implemented scenes; preserves colors, styles, icon, diagnostics and Build-2 assets. Tests cover deterministic growth, bounds, cap, switch/reset/pause and unknown ID rejection. Snapshot allocation is bounded but profiling pending. No full concept quality gate claimed; 3D representative scene, full MP4 export and audio still pending. Owner device test needed for repeated switching, all controls, lifecycle and sustained performance. Permanent signer unchanged. Build-3 requested via release/build-number.txt.
