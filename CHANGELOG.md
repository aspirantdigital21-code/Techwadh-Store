# Changelog
## Foundation / 2026-12-12 (pre-Build-1)
- Audited main a02c303 and all project source materials, sampled all 16 reference videos.
- Established architecture, concept registry, test gates and application ID.
- Added initial native Android and pure Kotlin engine source; not a production UI or renderer.
- No APK release or permanent signing provisioned. No CI/device success claimed.

## CI validation milestone — 2026-12-12
- Workflow .github/workflows/foundation-ci.yml added at 1b17f1afd1ebf3ed5dd8687eb3cc280aab66f2e6; active and actual push trigger verified.
- First run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/48998699811 failed in SDK setup: sdkmanager not on PATH (exit 127); JDK and pinned Gradle checksum passed; compile/tests skipped.
- Fix 875794cfd97285612edfb7ac74139cf20e304707 resolves SDK root, checks installed SDK/build tools, and locates sdkmanager explicitly when installation needed.
- Second run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/48998792854 completed SUCCESS, job 150710266695; actual log BUILD SUCCESSFUL, 28 actionable tasks executed. :engine-core:test, :app:compileReleaseKotlin, :app:lintRelease executed successfully. Three written clock tests; no device instrumentation or APK assembly performed. Checkout action Node20 deprecation warning observed on initial run; update verified pin before release.
- This is internal foundation CI, not Build-1. Permanent signing, signed release workflow, version allocation, Termux delivery helper, first playable renderer, actual GPU/encoder and install test remain pending. No APK published. Termux apksigner official package exists (https://github.com/termux/termux-packages/blob/master/packages/apksigner/build.sh); actual device install of verifier pending. Only provision signing once with user-controlled backup and pin; never share secrets in chat. Next: representative original geometry scene + EGL surface and lifecycle, secure signing provisioning, fail-closed release CI and delivery helper, then signed Build-1.

## Build-1 preparation / 2026-12-12
- Native GLES3 instanced Recursive Squares preview, control panel, preserved diagnostics and four new deterministic/geometry scene unit tests.
- Internal unsigned packaging task; manual signed release workflow and private Termux provisioning/installer helpers.
- No release or signer provisioned; actual device and release pipeline validation remain pending.
