# Techwadh-Store — Master Project Handoff
Version: 1.1 | 2026-12-12 | Status: planning / repository initialized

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
