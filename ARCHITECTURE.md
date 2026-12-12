# TechWadh Store — Architecture v0.1
Date: 2026-12-12. Status: baseline decisions selected; renderer and physics integrations pending benchmark.
## ADR-001 Native platform
Kotlin Android app, initially native Views for diagnostic shell; Jetpack Compose + Material 3 intended for production library, studio and timeline UI. No WebView. SDK 35 compile/target, min 26 proposed, JDK 17, AGP 8.9.2, Gradle 8.11.1, Kotlin 2.1.20. Conservative compatibility baseline, not latest-version claim. App ID com.techwadh.store. Use Java 17 JVM target. Add Compose and NDK only when needed; version-lock and verify dependencies before release. Android 15 edge-to-edge insets required.
## ADR-002 Rendering
Primary prototype: custom OpenGL ES 3.0/EGL14 SurfaceView renderer, dedicated render thread, explicit context/surface lifecycle, shared offscreen FBO scene composition. GLES instanced meshes, batched 2D quads, SDF text, linear lighting, controlled bloom, pooled buffers, LOD and optional shadows. Benchmark Filament Apache-2.0 for PBR 3D (material pipeline and encoder surface integration must be tested); do not add second renderer by default. Vulkan only after measured advantage and driver testing; libGDX Apache-2.0 offers mature cross-platform APIs but not necessary for Android-only studio; Unity/Godot add engine/runtime and editor workflow overhead and are not selected for foundation. Android Canvas/Compose appropriate for UI, not primary production renderer. No need to write a general-purpose renderer for every scene.
## ADR-003 Simulation
Pure Kotlin scene rules and fixed-step clock first; 120 Hz initial candidate (not a benchmark), bounded catch-up for live, no dropped ticks in offline export, tick-quantized input and stable seed. Separate simulation state from rendering; explicit reset, step, snapshot, release interfaces. Same-version replay checksum tests; no blanket cross-device determinism claim. Custom analytical rules for geometry, scale, splines, grid growth; no general rigid-body solver when unnecessary. Box2D 3.x MIT via NDK/JNI candidate for 2D rigid bodies; Jolt MIT Android ARM64 candidate for 3D; Bullet zlib alternative; choose via collision accuracy, JNI batch cost, memory and actual benchmark. Particle simulations use spatial hashing/structure-of-arrays, bounded spawn budgets and instanced draw; avoid quadratic collision loops. C++ only where measured hot paths justify it.
## ADR-004 Module topology
Currently app and engine-core. Planned core-model (scene descriptor/versioned parameters), engine-render-api, engine-render-gles, engine-physics, engine-audio, engine-export, data-projects, feature-library, feature-studio, concepts grouped into geometry/physics/particles/science/mechanical packages. Dependency direction app -> features -> engine APIs; scene implementations register stable IDs/factories, no dependencies on other scenes. Registry metadata loaded independently, only one active scene, versioned presets, resource ownership, cancellation and state recovery. Scale to 500 without 500 Gradle modules; split by domain as complexity grows. No downloaded executable plugins initially. Offline local files + Room if indexing requires it.
## ADR-005 Media pipeline
Preview clock != simulation clock != export timestamps. Snapshot config + seed + timeline input into immutable export job. Render portrait 9:16 independently of phone screen, including creator overlays from renderer. EGL encoder input surface via MediaCodec AVC then HEVC optional, timestamps n*1e9/fps; drain and backpressure, EOS, MediaMuxer MP4; validate with MediaExtractor/playback and actual unique-frame tests. AudioRecord microphone PCM with runtime permission only when requested; timeline PCM mixer, SFX/synth events, gain, limiter, optional ducking, AAC encoder and sample-clock PTS. Own/licensed audio only. Atomic MediaStore publish with IS_PENDING, cleanup incomplete output, user cancellation, foreground export only subject to Android restrictions. Preview stop/resume independent of export. 720x1280 fallback, 1080x1920 30/60 targets subject to probe; no 4K promise.
## ADR-006 Device performance
POCO M6 5G model 23128PC33I, SDK35, 720x1600, published 90Hz display and Dimensity 6100+ 2x A76 + 6x A55, Mali-G57 MC2, LPDDR4x/UFS2.2. Actual RAM/ABI/GL extensions/texture and framebuffer limits/codec support/thermal and sustained frame time pending. Probe encoder width-height-rate/alignment, real surface encoding and playback, available memory, GL driver and thermal. Dynamic render scale and optional effects before reducing live FPS; never silently change physics timestep. Measure p50/p95/p99 frame time, dropped frames, memory, 10-minute thermal and context-loss behavior. Targets 16.7ms/33.3ms budgets, not claimed performance. No root/Shizuku/Termux at normal runtime.
## ADR-007 Signing and CI
One permanent user-controlled RSA signing key, encrypted backup; repository Actions secrets TECHWADH_KEYSTORE_B64, TECHWADH_STORE_PASSWORD, TECHWADH_KEY_ALIAS, TECHWADH_KEY_PASSWORD; public pin in signing/certificate.sha256 after local certificate verification. Never commit secrets, never generate key in CI. Validate signature and sole signer, ID and versionCode, exact source/run, SHA256. Separate PR/read-only unsigned compile from trusted main release with minimal permissions; explicit versionCode/build number allocation, no reuse/overwrite and no debug distribution. Durable build-N release plus APK, SHA256SUMS, signing.txt, build-info.txt; Termux helper checks intended commit/run/status and independently pinned cert before moving to /storage/emulated/0/Download/TechWadh Store/apk/Build-N/ and invoking installer. Missing verifier or mismatch stops. Protect main and release tags; immutable releases where possible. Secret provisioning and workflow execution pending; no APK.
## Roadmap and exit gates
F0 foundation documents/core code -> verified CI, permanent signer and verified release helper.
F1 Build-1: capability screen + one original geometry scene, actual install/launch and diagnostics.
F2 engine render lifecycle, deterministic replay, native UI library/studio, two representative 2D scenes -> timing and context-loss tests.
F3 3D marble/cube and particle stress prototypes -> quality/thermal/physics engine decisions.
F4 offscreen MP4, voice recording/mix/timeline -> duration, frame uniqueness, A/V sync, cancellation, storage tests.
F5 complete all 16 original scenes in batches, regression and quality review; F6 100–500+ with schema migration and scene isolation. Build numbers are release identifiers, not rigid phase numbers.
## Research sources (consulted 2026-12-12)
- https://www.mediatek.com/products/smartphones/mediatek-dimensity-6100plus
- https://developer.android.com/build/releases/agp-8-9-0-release-notes
- https://developer.android.com/build/kotlin-support
- https://github.com/google/filament
- https://libgdx.com/features/
- https://box2d.org/documentation/md_questions.html
- https://github.com/jrouwe/JoltPhysics
- https://developer.android.com/reference/android/media/MediaCodec
- https://developer.android.com/reference/android/media/MediaMuxer
- https://developer.android.com/media/optimize/performance/codec
- https://developer.android.com/games/optimize/adpf/thermal
- https://developer.android.com/tools/apksigner
- https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets
- https://gradle.org/release-checksums/

## ADR-008 First representative scene
Use Android GLSurfaceView as initial EGL lifecycle wrapper (GLES3 context and separate GL thread); explicit EGL14 offscreen export remains planned. Procedural gl_InstanceID and gl_VertexID geometry, one instanced draw up to 6561 squares; no per-instance CPU mesh. Pure Kotlin reversible subdivision clock, three palettes; controls queue GL-thread updates. Context recreated on activity stop/start; frame state retained while same Activity lives, rotation/process restore not yet implemented. Native Views retained for early device test; Compose production shell deferred. Runtime shader and frame pacing need actual device validation. Source: https://developer.android.com/reference/android/opengl/GLSurfaceView
## ADR-009 Release implementation
Manual main-only workflow with explicit increasing build number, serial group, pin check, fresh unit tests/lint/unsigned assembly, zipalign and apksigner, single-signer public pin check, package/version verification and SHA-256, draft asset upload then publish. Local verifier requires exact successful run ID and commit, release tag, metadata, checksum, independent local signer and package/version before install. Signing secrets provisioned only via user's local gh CLI; private PKCS12 password entered locally, separate backup required. No key generated by CI. Signing workflow not yet exercised end-to-end. See signing/README.md. Sources: https://cli.github.com/manual/gh_secret_set and https://cli.github.com/manual/gh_release_create

## ADR-010 Automatic password
Use OS cryptographic randomness (32 bytes / 256 bits, hex encoded), private Termux storage with umask 077, file permissions 0600, and a provisioning lock. Reuse key and password on retry; fail closed on missing credentials or pin mismatch. User-controlled separate encrypted backup still required. No password input, chat exposure or source commit. CI receives the same four secret names; password management is independent of build numbering.

## ADR-011 Proactive APK delivery
Every dispatched APK build is accompanied by exact-run pinned all-in-one Termux command, including status monitoring, verified download, independent signer and package checks, build-specific folder, and installer launch. See mandatory handoff rule. Permanent key provisioned; actual separate encrypted backup remains unverified.
