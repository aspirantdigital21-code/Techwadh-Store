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

## Build-1 internal validation result
Run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/49000004015 (source a822d6134e20a6f78a3a700b411cbaac7191a7f5) completed SUCCESS. Actual logs show :engine-core:test, :app:compileReleaseKotlin, :app:assembleRelease, :app:lintRelease and BUILD SUCCESSFUL in 1m 47s; 53 actionable tasks executed. This verifies unsigned internal packaging, not the signed release or physical behavior. Seven tests are present (three clock, four scene); execution task passed. Documentation-only changes follow; signing, Termux provisioning/verification, shader runtime, device launch remain pending. Next action: owner uses pinned provision script locally, makes secure backup, and dispatches signed-release.yml build_number=1. Do not regenerate key on retry.

## Automatic password regression
Added real-keytool/mock-GitHub test for first generation, backup gate, idempotent retry, no password in logs, pin mismatch and missing-key rejection. CI result to be checked against exact commit; production GitHub secret writes and actual APK signing not tested until user authorizes Termux.

### Automatic password validation
Run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/49001057023 at 00ba8a5762b59a268b0939d394d4736d362671b2: Signing regression step completed successfully (real keytool, simulated GitHub). Full internal compilation/assembly is still in progress at recording time.
Pinned provisioner blob 73692906bfe379261f00dc29198778b8fccd9969. Production credentials and actual signed APK still pending owner authorization and local provisioning. The previous manual-password command is superseded.

## Build-1 signed release milestone — 2026-12-12
- Owner Termux screenshot confirms automatic password and permanent RSA key generation, four Actions secrets configured, and first release dispatched. Public certificate pin committed and independently checked in GitHub; never regenerate this identity. BACKED-UP was typed, but actual separate encrypted backup is not verified; owner should secure key, password and pin outside Termux. Never record private credentials in repository or chat.
- Automatic password regression run 49001057023 completed SUCCESS (53 tasks, 1m 27s); real keytool with simulated GitHub.
- Signed release run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/49001654303 for b9c510b3b6fc2906a60d050584ef85a9a54f48cd completed SUCCESS; tests, lint, assembly (53 tasks, 1m 43s), sign/verify and publish all passed. Release https://github.com/aspirantdigital21-code/Techwadh-Store/releases/tag/build-1 is published, with APK, checksum, signing report, build-info and idsig assets. Application ID com.techwadh.store, versionCode 1. Physical installation, local verifier, GPU behavior and actual separate backup remain unverified.

## Build-1 device delivery incident — 2026-12-12
Owner screenshot: exact signed run 49001654303 succeeded; original Termux installer reached `APK signer mismatch` and stopped before installation. Since the old script had already completed checksum, release metadata and apksigner exit-status checks, the leading hypothesis is CLI output format incompatibility, not proven wrong signing key. SDK 35 reports `Signer #1 certificate SHA-256 digest:`; newer SDK 37 can use `V2 Signer:` / `V3.0 Signer:` (Termux package currently based on 37; exact owner version/output pending). Updated self-contained installer recognizes these forms, requires all recognized certificate digests to match the existing independent local pin, rejects unknown/duplicate/multiple/rotation reports, retains actual cryptographic verification and all other gates, prints raw public report on rejection. No signing key, pin, APK or build number changed. Same Build-1 release can be retried with the updated helper pinned separately from the release source commit. Added parser regression fixtures. Actual device retry pending. References: https://github.com/termux/termux-packages/blob/master/packages/apksigner/build.sh and https://h5.2113.net/guides/verify-apk-signature.html .

## Build-1 physical device feedback — 2026-12-12
Owner supplied diagnostic screenshot and 53.42-second screen recording (480x800 HEVC, approximately 30 fps recording; not a render benchmark). Sampled frames show running Recursive Squares UI, levels 0–4 and counts 1/9/81/729/6561, all three palettes, changes to depth, play/pause state and speed 2x, with actual rendered grids. No crash visible in sampled footage. Runtime GPU line: Mali-G57 MC2 / OpenGL ES 3.2 v1.r38p1. Diagnostic screenshot: Xiaomi 23128PC33I, SDK35, arm64-v8a/armeabi-v7a/armeabi, total reported RAM 5593 MiB, thermal status 0 at capture, declared GLES3.2. This is evidence of successful physical launch and first scene rendering; exact local installer stdout, package version on device, backup, sustained FPS, long-run stability and full control/lifecycle regression still not independently verified. Signer compatibility CI 49002176580 completed success. No new APK dispatched in this feedback milestone.
Advertised portrait encoder capabilities: c2.mtk.avc.encoder, OMX.MTK.VIDEO.ENCODER.AVC, c2.mtk.hevc.encoder and OMX.MTK.VIDEO.ENCODER.HEVC all report 720x1280@30 true; 1080x1920@30 and @60 false. c2.android.avc.encoder, OMX.google.h264.encoder and c2.android.hevc.encoder report false for all three queried configurations. These are capability declarations, not actual encode tests. Screen recording HEVC is not evidence of our app's export implementation.
Visual quality: functional foundation, not finished premium design. Some transitions flatten into nearly solid grid, level label may lag frame (250ms UI update); native controls and preview layout need refinement. Next proposed Build-2: measured frame pacing, improved subdivision transition/label synchrony and studio shell; extend codec probe with actual short EGL surface AVC encoding at 720x1280, query landscape 1920x1080 and test rotation metadata as optional compatibility route; no 1080p claim until verified. Preserve current signing identity and previous builds.
