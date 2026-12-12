# Techwadh-Store — Master Project Handoff
Version: 1.3 | 2026-12-12 | Status: signed Build-1 published; physical test pending

## 1. Source of truth and continuity
Repository: aspirantdigital21-code/Techwadh-Store
Default branch: main. Repository is currently public.
Read this handoff before any development in a new conversation. Maintain it in Git as decisions, tests, requirements and milestones change. Do not assume cross-chat memory. Maintain CHANGELOG.md, ARCHITECTURE.md, CONCEPT_REGISTRY.md and TEST_REPORT.md as development begins. Preserve verified behavior and document pending work. Never claim untested behavior is verified. No unrelated repository modifications.

## 2. Product mission
Build an independent, premium, native Android playable simulation and content creation studio. The 16 reference video concepts establish an initial visual benchmark, not exact copies. Grow to 100+ genuinely distinct concepts with modular scene-specific logic and shared infrastructure. Support 2D/3D physics, geometry, mathematics, procedural patterns, particles, scientific visualization, mechanical experiments, challenges and loops. Original artistic direction, cinematic camera, configurable scenes, deterministic replay where appropriate, high-quality vertical video export and the user's own voice commentary. No WebView-based simulation. No dependence on BeatBall movement logic; BeatBall is proof of the PC-free development model only. Existing standard libraries may be used when justified. Avoid superficial color swaps as substitutes for distinct concepts. Initial 16 concept targets: marble jump, self-building ball wall, growing ball, paper folding scale, flag battle, block breaking, particle multiplication, spiral train, square multiplication, polygon nesting, moon-to-Planck-scale visualization, hex particle grid, obstacle course, mechanical chain reaction, shape penetration challenge, cube loop. Scientific claims must be checked; simulations need not imply literal physical accuracy.

## 3. Development roles and constraints
User has no PC/laptop. ChatGPT handles architecture, source, implementation, CI configuration, build diagnostics, fixes, tests and documentation using available tools and repository permissions. GitHub Actions compiles/tests/packages APKs. User uses Termux to download, verify, install and test on physical Android device, and shares logs/feedback. Current test target: POCO M6 5G, Android 15 / SDK 35, HyperOS, 720x1600 screen. Termux, AutoJs6 6.8.0 and authorized Shizuku are available per prior handoff; app should not require root or these helpers for normal runtime. Actual GPU/encoder/thermal capabilities require device testing. Existing BeatBall export example is not proof of this app's performance. GitHub connector metadata confirmed read/push/admin access; actual workflow-file and Actions permissions still require verification. Do not imply work continues asynchronously between messages.

## 4. Mandatory first-build permanent signing
Before distributing Build-1, provision ONE dedicated persistent signing identity for this app. Generate a secure signing keystore once; never regenerate in ordinary CI runs. Keep private key/passwords out of this public repository, commits, artifacts, logs and chat. Use GitHub Actions encrypted secrets (e.g. base64 keystore plus passwords and alias), configured through a trusted local Termux/GitHub flow or repository settings; retain a secure offline backup under user's control. Base64 is transport encoding, not encryption. User may need to perform one-time secret provisioning; never ask user to paste secrets into chat. Pin only public signer certificate SHA-256 and stable applicationId after they are established; fail closed if missing/mismatched. Build every distributable APK with same signing key and applicationId, verify via Android SDK apksigner, use monotonic versionCode tied to stable build numbering (same run reruns do not advance number), and publish checksum and build metadata. No temporary debug signing for distributed Build-1 or subsequent updates. Never silently rotate keys; losing key can break updates. CI must not publish on signing/test failure. Signing has not yet been provisioned.

## 5. Build and delivery contract
Automate GitHub Actions on appropriate pushes and manual trigger. Use reproducible pinned toolchain and dependencies, least-privilege permissions, timeouts and tested CI; keep untrusted PR code away from signing secrets. Prefer versioned GitHub Releases for durable APK delivery, with unique build-number tags and immutable or protected assets where practical. A public repository/release means source and published APK may be publicly accessible; do not publish proprietary or confidential assets inadvertently. No expiring artifact-only distribution if durable releases are practical. Proposed release assets: APK, SHA256SUMS, signing.txt, build-info.txt (build number, commit, version, signer and checksum). Actual naming and toolchain to be finalized before first build. Build status must be checked against the exact intended commit/run; never present an old successful APK as the latest intended build. Check CI/test outcomes and inspect failures before proceeding.

For EVERY APK build, provide user one copy-paste Termux command covering all of:
1. Report exact build number and status; if incomplete/failed, report and stop rather than install stale build.
2. Download correct APK and verification metadata into a temporary location.
3. Verify SHA-256, pinned signer certificate via a trusted available APK signature verifier, package ID/version as practical, and fail closed on mismatch. Do not label checksum-only verification as signature verification. If verifier unavailable, explain blocker and provide setup path before installing.
4. Create the per-build folder and move verified files there.
5. Open Android package installer for user confirmation; do not promise silent install or bypass Android security.
6. Print clear result and path; preserve older APKs and builds, clean temporary files; no destructive deletion.

Exact user-provided storage base:
`/storage/emulated/0/Download/TechWadh Store/apk/`
Subfolder format selected for consistency: `Build-<number>/`
Example: `/storage/emulated/0/Download/TechWadh Store/apk/Build-1/`
Quote all paths containing spaces. Termux storage permission and tooling (gh/curl, coreutils, trusted signature verifier) must be verified/setup once. Prefer a maintained, versioned helper with one-line invocation for every build; explicit build number supported. Never pipe an unverified remote script straight into shell. No personal tokens in commands or public files.

## 6. Tool and engineering standards
Choose best-fit mature, maintainable, licensed tools for actual needs, not novelty or gratuitous complexity. Evaluate native Kotlin UI, GPU renderer (e.g. Filament/OpenGL ES), appropriate physics libraries/custom math, offscreen frame-by-frame export, MediaCodec/MediaMuxer, AudioRecord and hardware profiling; final selections require benchmark and compatibility results. No promise of 60 FPS live or 4K export without evidence. Use modular architecture, shared rendering/media interfaces, scene lifecycle/resource cleanup, one active scene, deterministic seeds when useful, robust logging, offline-first, quality presets and adaptive performance. Use current official documentation for changing APIs and dependency choices. Prefer secure/reproducible builds, pinned dependencies, automated unit/integration tests, small reviewable commits, regression checks, and accessible polished UI. Avoid unrelated edits or overengineering. Record tool choices, rationale and tradeoffs.

## 7. Current status and next gates
- Repository creation and access metadata verified on 2026-12-12. Initial documentation committed; handoff updated to v1.1.
- No app source, CI build, signing key, release, APK or device benchmark has been verified for this project yet.
- Next: agree/record architecture, set up CI and secure permanent signing, implement capability probe and minimal representative simulation; test first build on device; then expand engine and concepts with verified quality gates.
- Before each new chat: fetch this handoff, latest commit, changelog and test status. After each meaningful decision/build: update relevant docs with facts, pending items and exact next step.

## 8. File delivery and communication contract
- Large files, lengthy scripts/documents, multi-file code bundles and substantial handoffs: provide a downloadable ZIP with clearly named original-format files (Markdown remains .md, source retains its extension). Verify archive contents and integrity before delivery.
- Small scripts, commands, snippets and short file contents: provide directly in a copy-paste fenced code box, complete and ready to use. Always keep the per-build all-in-one Termux command directly copyable, even when larger supporting files are zipped.
- No fixed size threshold was specified: decide by practical copy/paste length, mobile usability and number of files; honor an explicit delivery preference for a particular task.
- Use clear versioned filenames, concise change summaries, exact setup/test steps and explicit verified vs pending status. Do not include secrets, private signing keys, tokens, or unnecessary build output in ZIPs.
- Provide a repository-backed master handoff as the durable source of truth and downloadable snapshots when requested; do not rely on permanent chat memory.

## 9. Foundation decision record (2026-12-12)
Baseline main a02c303a1e27a26e9a0b26da4765210a1a19fc29 contained only README and handoff; zero Actions runs; branch unprotected; public, connector push metadata true. Read workflow v1.1 ZIP and device handoff v2.0; inspected five sampled frames from each of all 16 uploaded videos. See CONCEPT_REGISTRY.md for visual observations and original design targets. No video/audio assets copied. Audio tracks not audited. Android 15/SDK35 and 720x1600 from device handoff; published Dimensity 6100+ / Mali-G57 MC2, actual RAM, GL limits and encoders pending.
Architecture and roadmap in ARCHITECTURE.md. Permanent application ID selected com.techwadh.store (new project; no existing package to preserve). No APK has been delivered. Initial Kotlin fixed-step engine module and native diagnostic Activity are foundation code, not a finished studio or verified build. No BeatBall code used. Build-1 requires user-controlled signing provisioning, pinned certificate, CI and Termux verifier. Do not regenerate existing key. Next: verify CI permissions, compile/test exact revision, build native EGL representative scene and probe, provision signing and release path. See TEST_REPORT.md for evidence. This section supersedes historical planning status above.

## CI validation milestone — 2026-12-12
- Workflow .github/workflows/foundation-ci.yml added at 1b17f1afd1ebf3ed5dd8687eb3cc280aab66f2e6; active and actual push trigger verified.
- First run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/48998699811 failed in SDK setup: sdkmanager not on PATH (exit 127); JDK and pinned Gradle checksum passed; compile/tests skipped.
- Fix 875794cfd97285612edfb7ac74139cf20e304707 resolves SDK root, checks installed SDK/build tools, and locates sdkmanager explicitly when installation needed.
- Second run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/48998792854 completed SUCCESS, job 150710266695; actual log BUILD SUCCESSFUL, 28 actionable tasks executed. :engine-core:test, :app:compileReleaseKotlin, :app:lintRelease executed successfully. Three written clock tests; no device instrumentation or APK assembly performed. Checkout action Node20 deprecation warning observed on initial run; update verified pin before release.
- This is internal foundation CI, not Build-1. Permanent signing, signed release workflow, version allocation, Termux delivery helper, first playable renderer, actual GPU/encoder and install test remain pending. No APK published. Termux apksigner official package exists (https://github.com/termux/termux-packages/blob/master/packages/apksigner/build.sh); actual device install of verifier pending. Only provision signing once with user-controlled backup and pin; never share secrets in chat. Next: representative original geometry scene + EGL surface and lifecycle, secure signing provisioning, fail-closed release CI and delivery helper, then signed Build-1.

## Build-1 preparation (2026-12-12)
- Source commit 4864196a49f4f612873f7a3224f87428a1d3941e implements original Recursive Squares (#09), native GLES3 instanced preview, play/pause/restart/palette/depth/speed controls, GPU name and previous diagnostics Activity. Scene state lives on GL thread; lifecycle via GLSurfaceView and context recreation. Pure Kotlin scene tests added. No BeatBall logic.
- Commit a822d6134e20a6f78a3a700b411cbaac7191a7f5 adds unsigned internal APK assembly CI, manual signed-release workflow, permanent key provisioning and exact-run local verifier scripts. VersionCode from explicit build number. Signing certificate not yet provisioned; no signed release. Workflow active. User must generate/backup key privately in Termux and authorize gh; never paste secrets into chat. Provision script pinned blob 3613f750f5e71fd907f3505f84cd07450527845f. After successful provisioning dispatch signed-release.yml from main, build_number=1. Then fetch actual run ID/commit/conclusion, release and assets before delivering exact Termux install command.
- Latest internal validation run 49000004015 for a822d613: check current result before claiming pass. Prior scene-only run 48999810913 cancelled by newer push (expected concurrency). No physical test, shader runtime test, MP4 export or voice-over yet. Main still unprotected; protect release refs and signing pin after user setup. No signing secrets accessible via connector.

## Build-1 internal validation result
Run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/49000004015 (source a822d6134e20a6f78a3a700b411cbaac7191a7f5) completed SUCCESS. Actual logs show :engine-core:test, :app:compileReleaseKotlin, :app:assembleRelease, :app:lintRelease and BUILD SUCCESSFUL in 1m 47s; 53 actionable tasks executed. This verifies unsigned internal packaging, not the signed release or physical behavior. Seven tests are present (three clock, four scene); execution task passed. Documentation-only changes follow; signing, Termux provisioning/verification, shader runtime, device launch remain pending. Next action: owner uses pinned provision script locally, makes secure backup, and dispatches signed-release.yml build_number=1. Do not regenerate key on retry.

## Automatic permanent password management (2026-12-12)
Supersedes the manual password entry described above. The one-time Termux provisioner now generates a 256-bit random signing password (64 hex characters), saves it in private mode-600 storage and reuses it with the same PKCS12 key. Never prints credentials. Requires separate encrypted backup of key, password and certificate pin, with confirmation once per identity. Local/remote identity mismatch, missing original key or password stops setup rather than regenerating. GitHub CLI securely provisions the same four encrypted Actions secrets; existing release workflow signs automatically. The connector cannot set repository secrets or dispatch workflows directly; the user's authorized one-time Termux command provisions and dispatches Build-1. Real signing and physical install remain pending.

### Automatic password validation
Run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/49001057023 at 00ba8a5762b59a268b0939d394d4736d362671b2: Signing regression step completed successfully (real keytool, simulated GitHub). Full internal compilation/assembly is still in progress at recording time.
Pinned provisioner blob 73692906bfe379261f00dc29198778b8fccd9969. Production credentials and actual signed APK still pending owner authorization and local provisioning. The previous manual-password command is superseded.

## Build-1 signed release milestone — 2026-12-12
- Owner Termux screenshot confirms automatic password and permanent RSA key generation, four Actions secrets configured, and first release dispatched. Public certificate pin committed and independently checked in GitHub; never regenerate this identity. BACKED-UP was typed, but actual separate encrypted backup is not verified; owner should secure key, password and pin outside Termux. Never record private credentials in repository or chat.
- Automatic password regression run 49001057023 completed SUCCESS (53 tasks, 1m 27s); real keytool with simulated GitHub.
- Signed release run https://github.com/aspirantdigital21-code/Techwadh-Store/actions/runs/49001654303 for b9c510b3b6fc2906a60d050584ef85a9a54f48cd completed SUCCESS; tests, lint, assembly (53 tasks, 1m 43s), sign/verify and publish all passed. Release https://github.com/aspirantdigital21-code/Techwadh-Store/releases/tag/build-1 is published, with APK, checksum, signing report, build-info and idsig assets. Application ID com.techwadh.store, versionCode 1. Physical installation, local verifier, GPU behavior and actual separate backup remain unverified.

## Mandatory proactive delivery and documentation rule (owner reaffirmed 2026-12-12)
For EVERY dispatched APK build, include a complete, single copy-paste Termux command in the same user-facing build update, without waiting for the owner to ask. If a run is still active, use gh run watch --exit-status (or equivalent) for that exact run, then proceed only on success. Bind exact build number, full source commit, run ID and immutable installer-helper blob hash. Check release tag/metadata, SHA-256, actual APK signature and independent permanent signer pin, package ID/version; create /storage/emulated/0/Download/TechWadh Store/apk/Build-N/ and preserve all previous builds, save verified files, then open Android installer for user confirmation. Any failure must stop installation. Never provide a stale APK or a separate download-only command as a substitute. If no run was dispatched, clearly report the blocker rather than fabricate identifiers. No repeated signing setup or password prompts after provisioning.
Maintain all relevant project discussions, requirements, technical decisions, changes, errors, fixes, CI evidence, device feedback, blockers and next steps in the appropriate GitHub Markdown documents as each meaningful milestone occurs. Read latest PROJECT_HANDOFF.md and relevant docs before continuing. Never store secret values or unrelated private information. Preserve historical evidence and label superseded status; newest milestone governs. Owner should not need to repeat this instruction.

## Build-1 exact delivery command (already supplied to owner; device execution pending)
```bash
(
set -Eeuo pipefail
trap 'echo "Build or verification failed. Installation stopped."' ERR
REPO="aspirantdigital21-code/Techwadh-Store"
BUILD=1
RUN=49001654303
REF="b9c510b3b6fc2906a60d050584ef85a9a54f48cd"
gh run watch "$RUN" --repo "$REPO" --exit-status
TMP="$(mktemp)"
trap 'rm -f "$TMP"' EXIT
gh api "repos/$REPO/contents/tools/termux/install-build.sh?ref=$REF" --jq .content | base64 -d > "$TMP"
test "$(git hash-object "$TMP")" = "6ca0695f13ee7dd1c576237eb146ad5ac999e7b3"
bash -n "$TMP"
bash "$TMP" "$BUILD" "$RUN" "$REF"
)
```

## Build-1 device delivery incident — 2026-12-12
Owner screenshot: exact signed run 49001654303 succeeded; original Termux installer reached `APK signer mismatch` and stopped before installation. Since the old script had already completed checksum, release metadata and apksigner exit-status checks, the leading hypothesis is CLI output format incompatibility, not proven wrong signing key. SDK 35 reports `Signer #1 certificate SHA-256 digest:`; newer SDK 37 can use `V2 Signer:` / `V3.0 Signer:` (Termux package currently based on 37; exact owner version/output pending). Updated self-contained installer recognizes these forms, requires all recognized certificate digests to match the existing independent local pin, rejects unknown/duplicate/multiple/rotation reports, retains actual cryptographic verification and all other gates, prints raw public report on rejection. No signing key, pin, APK or build number changed. Same Build-1 release can be retried with the updated helper pinned separately from the release source commit. Added parser regression fixtures. Actual device retry pending. References: https://github.com/termux/termux-packages/blob/master/packages/apksigner/build.sh and https://h5.2113.net/guides/verify-apk-signature.html .

### Build-1 corrected delivery command (supersedes previous helper)
Keep release REF b9c510b3b6fc2906a60d050584ef85a9a54f48cd and run 49001654303. Helper revision dc269d14d188e1efab1839fdfce6e0aa4d19c3a8, blob eae5b82bddee08222cae4d9707a9c04c623bd5a6. Fetch the helper using its own immutable revision, not the release REF. No new APK, no key rotation. Retry command:
```bash
(
set -Eeuo pipefail
trap 'echo "Verification failed. Installation stopped."' ERR
REPO="aspirantdigital21-code/Techwadh-Store"
BUILD=1
RUN=49001654303
REF="b9c510b3b6fc2906a60d050584ef85a9a54f48cd"
HELPER="dc269d14d188e1efab1839fdfce6e0aa4d19c3a8"
gh run watch "$RUN" --repo "$REPO" --exit-status
TMP="$(mktemp)"
trap 'rm -f "$TMP"' EXIT
gh api "repos/$REPO/contents/tools/termux/install-build.sh?ref=$HELPER" --jq .content | base64 -d > "$TMP"
test "$(git hash-object "$TMP")" = "eae5b82bddee08222cae4d9707a9c04c623bd5a6"
bash -n "$TMP"
bash "$TMP" "$BUILD" "$RUN" "$REF"
)
```
Compatibility regression CI run 49002176580; check actual status. If rejected again, owner shares printed public signer report and tool version, not key or password.

## Build-1 physical device feedback — 2026-12-12
Owner supplied diagnostic screenshot and 53.42-second screen recording (480x800 HEVC, approximately 30 fps recording; not a render benchmark). Sampled frames show running Recursive Squares UI, levels 0–4 and counts 1/9/81/729/6561, all three palettes, changes to depth, play/pause state and speed 2x, with actual rendered grids. No crash visible in sampled footage. Runtime GPU line: Mali-G57 MC2 / OpenGL ES 3.2 v1.r38p1. Diagnostic screenshot: Xiaomi 23128PC33I, SDK35, arm64-v8a/armeabi-v7a/armeabi, total reported RAM 5593 MiB, thermal status 0 at capture, declared GLES3.2. This is evidence of successful physical launch and first scene rendering; exact local installer stdout, package version on device, backup, sustained FPS, long-run stability and full control/lifecycle regression still not independently verified. Signer compatibility CI 49002176580 completed success. No new APK dispatched in this feedback milestone.
Advertised portrait encoder capabilities: c2.mtk.avc.encoder, OMX.MTK.VIDEO.ENCODER.AVC, c2.mtk.hevc.encoder and OMX.MTK.VIDEO.ENCODER.HEVC all report 720x1280@30 true; 1080x1920@30 and @60 false. c2.android.avc.encoder, OMX.google.h264.encoder and c2.android.hevc.encoder report false for all three queried configurations. These are capability declarations, not actual encode tests. Screen recording HEVC is not evidence of our app's export implementation.
Visual quality: functional foundation, not finished premium design. Some transitions flatten into nearly solid grid, level label may lag frame (250ms UI update); native controls and preview layout need refinement. Next proposed Build-2: measured frame pacing, improved subdivision transition/label synchrony and studio shell; extend codec probe with actual short EGL surface AVC encoding at 720x1280, query landscape 1920x1080 and test rotation metadata as optional compatibility route; no 1080p claim until verified. Preserve current signing identity and previous builds.

## Build-2 studio upgrade / 2026-12-12
Owner requested premium UI, background changer, custom color choices, multiple visual styles, premium 3D-look app icon. Implemented dark native studio shell, separate scrollable control panel, six backgrounds, four backdrop modes, six palettes, independent RGB color pickers for background and both tile colors, five shader materials, persisted look settings, adaptive vector launcher icon with shaded cube geometry, and render callback FPS/max interval display. This is 2D shader styling, not a full 3D physics scene or final UI. Kept Build-1 mechanics and diagnostics. Added landscape codec capability query and isolated 30-frame 720x1280 AVC EGL surface/mux/extractor probe; actual phone test pending, no scene export or playback verification yet. Release workflow may now be triggered by explicit build-number request file push, in addition to manual dispatch, to avoid user build management. Installer accepts exact signed workflow push or dispatch; signature and pin gates unchanged. Build-1 release preserved. No signing regeneration. Full CI and device tests pending.

## Build-2 release and physical evidence — 2026-12-12
- Initial release attempt 49003331731 passed compilation/signing but stale-head gate prevented publication after shader precision correction. Final commit 2558f3441bdb5b6f2654a70d3489971426e7543f, foundation CI 49003398264 success (53 tasks), signed release 49003398196 success; build-2 published with APK, checksum, signing report, metadata and idsig. Permanent signer unchanged. Delivery helper blob 28f5d0f18275d50ee2a4e7d8835f7b0ea5168751. Build-1 remains published.
- Owner supplied two diagnostics screenshots and 46.06-second (480x800 HEVC approximately 30fps screen recording, not a render benchmark). Eleven sampled frames show B02 native UI, rendered grids through 6561 tiles, ivory/dark appearance, background mode dialog and different tile treatments including outline-like and glass-like visuals; no crash visible in samples. Full palette/color picker, persistence, launcher icon on home screen, sustained performance and installer log not independently verified.
- Actual device AVC surface probe PASS: 720x1280, 30 frames, 22427-byte MP4, c2.mtk.avc.encoder, reported 694 ms elapsed (simple changing clear-color frames, not complex scene throughput). Mux and extractor validated sample count/dimensions; no playback, scene export or voice-over verified. Thermal status 0 at diagnostics capture. All queried encoders report false for 1920x1080@30 in addition to 1080x1920@30/60. Thus 720p30 is verified for the short probe; 1080p rotation workaround unsupported by current declarations and not an established option.
- Reference mapping reaffirmed to owner: #09 Recursive Squares is inspired by exact source filename `1 → 9 → 81 → 729 → 6561 🤯(480P).mp4`. Re-inspected original frames (21.77 s): multicolor squares with apparent depth/shadow, separated smaller squares grow/fill their cells at each stage, prominent centered count and composition. Current app has uniform regular grids, two-color gradient, reversible cycle and stylistic effects; exact motion and cinematic quality of reference not yet achieved. Proposed next milestone: original per-cell animated growth/settling, multicolor palette and more intentional timing, then scene-based 720p30 export with actual playback validation. No new build dispatched in this feedback turn.

## Build-3 core-engine expansion / 2026-12-12
Owner directed continuing per original Development Workflow v1.1 section 10, not completing one concept before another. Reopened ZIP and device handoff. Phase 2 scene lifecycle and phase 3 representative prototypes take priority; phases may overlap without skipping quality gates. Build-3 adds independent #07 Multiplication Reactor inspired by Every ball that touches the gear multiplies, alongside #09 Recursive Squares. Shared pure Kotlin StudioSession owns registry, active scene, clock, reset, pause and speed; switching closes prior scene, resets new scene, keeps UI look and one GL context. New original bounded rotating-gear collision/spawn rules, 6 starting particles, configurable 64–1024 cap, deterministic seed, no inter-particle collisions in this prototype, instanced GLES buffer rendering with shared styles/background. Library selector exposes two implemented scenes; preserves colors, styles, icon, diagnostics and Build-2 assets. Tests cover deterministic growth, bounds, cap, switch/reset/pause and unknown ID rejection. Snapshot allocation is bounded but profiling pending. No full concept quality gate claimed; 3D representative scene, full MP4 export and audio still pending. Owner device test needed for repeated switching, all controls, lifecycle and sustained performance. Permanent signer unchanged. Build-3 requested via release/build-number.txt.
