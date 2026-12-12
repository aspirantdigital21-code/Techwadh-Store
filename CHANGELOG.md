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

## Build-1 internal validation result
Run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/49000004015 (source a822d6134e20a6f78a3a700b411cbaac7191a7f5) completed SUCCESS. Actual logs show :engine-core:test, :app:compileReleaseKotlin, :app:assembleRelease, :app:lintRelease and BUILD SUCCESSFUL in 1m 47s; 53 actionable tasks executed. This verifies unsigned internal packaging, not the signed release or physical behavior. Seven tests are present (three clock, four scene); execution task passed. Documentation-only changes follow; signing, Termux provisioning/verification, shader runtime, device launch remain pending. Next action: owner uses pinned provision script locally, makes secure backup, and dispatches signed-release.yml build_number=1. Do not regenerate key on retry.

## Automatic permanent signing password
- Replaced manual signing password prompts with generated persistent 256-bit password and retry-safe identity reuse.
- Added isolated real-keytool/mock-GitHub integration regression test and CI step. Actual production provisioning still pending.

## Build-1 signed release milestone — 2026-12-12
- Owner Termux screenshot confirms automatic password and permanent RSA key generation, four Actions secrets configured, and first release dispatched. Public certificate pin committed and independently checked in GitHub; never regenerate this identity. BACKED-UP was typed, but actual separate encrypted backup is not verified; owner should secure key, password and pin outside Termux. Never record private credentials in repository or chat.
- Automatic password regression run 49001057023 completed SUCCESS (53 tasks, 1m 27s); real keytool with simulated GitHub.
- Signed release run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/49001654303 for b9c510b3b6fc2906a60d050584ef85a9a54f48cd completed SUCCESS; tests, lint, assembly (53 tasks, 1m 43s), sign/verify and publish all passed. Release https://github.com/aspirantdigital21-code/Techwadh-Store/releases/tag/build-1 is published, with APK, checksum, signing report, build-info and idsig assets. Application ID com.techwadh.store, versionCode 1. Physical installation, local verifier, GPU behavior and actual separate backup remain unverified.

- Owner reaffirmed proactive all-in-one Termux delivery and ongoing Markdown continuity rules; recorded in handoff.

## Build-1 device delivery incident — 2026-12-12
Owner screenshot: exact signed run 49001654303 succeeded; original Termux installer reached `APK signer mismatch` and stopped before installation. Since the old script had already completed checksum, release metadata and apksigner exit-status checks, the leading hypothesis is CLI output format incompatibility, not proven wrong signing key. SDK 35 reports `Signer #1 certificate SHA-256 digest:`; newer SDK 37 can use `V2 Signer:` / `V3.0 Signer:` (Termux package currently based on 37; exact owner version/output pending). Updated self-contained installer recognizes these forms, requires all recognized certificate digests to match the existing independent local pin, rejects unknown/duplicate/multiple/rotation reports, retains actual cryptographic verification and all other gates, prints raw public report on rejection. No signing key, pin, APK or build number changed. Same Build-1 release can be retried with the updated helper pinned separately from the release source commit. Added parser regression fixtures. Actual device retry pending. References: https://github.com/termux/termux-packages/blob/master/packages/apksigner/build.sh and https://h5.2113.net/guides/verify-apk-signature.html .
