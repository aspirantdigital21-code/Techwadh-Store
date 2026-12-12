# Test report
2026-12-12 baseline.
| Item | Result |
|---|---|
| Repo main a02c303, initial 2 files | Verified via GitHub |
| Repository public, push/admin metadata | Verified; actual workflow permission pending |
| Initial Actions runs | 0 |
| Workflow ZIP and device handoff read | Verified source review |
| Reference video sampled frames | 16/16, five frames each; audio not reviewed |
| Core unit tests | Written, execution pending |
| Android compile/lint | Pending |
| Permanent signer and independent pin | Not provisioned |
| Physical launch, renderer, encoder, thermal | Pending |
| Release APK / Termux installer | Not available |
Prior AutoJs6 tests are evidence only for automation environment, not this application. No device FPS or export results invented. Next run exact commit CI and record jobs/results, then device capability checks and representative scene.

## CI validation milestone — 2026-12-12
- Workflow .github/workflows/foundation-ci.yml added at 1b17f1afd1ebf3ed5dd8687eb3cc280aab66f2e6; active and actual push trigger verified.
- First run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/48998699811 failed in SDK setup: sdkmanager not on PATH (exit 127); JDK and pinned Gradle checksum passed; compile/tests skipped.
- Fix 875794cfd97285612edfb7ac74139cf20e304707 resolves SDK root, checks installed SDK/build tools, and locates sdkmanager explicitly when installation needed.
- Second run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/48998792854 completed SUCCESS, job 150710266695; actual log BUILD SUCCESSFUL, 28 actionable tasks executed. :engine-core:test, :app:compileReleaseKotlin, :app:lintRelease executed successfully. Three written clock tests; no device instrumentation or APK assembly performed. Checkout action Node20 deprecation warning observed on initial run; update verified pin before release.
- This is internal foundation CI, not Build-1. Permanent signing, signed release workflow, version allocation, Termux delivery helper, first playable renderer, actual GPU/encoder and install test remain pending. No APK published. Termux apksigner official package exists (https://github.com/termux/termux-packages/blob/master/packages/apksigner/build.sh); actual device install of verifier pending. Only provision signing once with user-controlled backup and pin; never share secrets in chat. Next: representative original geometry scene + EGL surface and lifecycle, secure signing provisioning, fail-closed release CI and delivery helper, then signed Build-1.

## Build-1 preparation validation
Scene source commit 4864196a; release infrastructure a822d613. Foundation run 48999810913 cancelled by newer push; latest run 49000004015 for a822d613 is in progress at time of recording. Recheck via Actions. Four RecursiveSquares tests added to three existing clock tests. GPU shader execution, visual quality, lifecycle, encoder, voice/export and actual installation not verified. Signed workflow active but not dispatched; private key/pin absent per current workflow setup. No APK delivered. User must provision key locally, then dispatch release workflow and verify exact run and assets.
