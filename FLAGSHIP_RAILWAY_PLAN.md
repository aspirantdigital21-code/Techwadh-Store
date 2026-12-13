# Flagship Railway: cinematic realism architecture

## Owner requirement
Railway is the flagship, not a set of recolored loops. Build authored connected journeys with convincing station/platform operations, city, villages, fountain parks, ocean bridge, underwater passage, clouds, scenic cameras, horn, warning sounds and clear spatial audio. Preserve native/offline and original asset identity. Do not represent reference images as actual builds.

## Verified technical references (2026-12-13)
- https://github.com/google/filament — native PBR, Android dependencies and backend options.
- https://github.com/google/filament/tree/v1.56.0/android — exact tagged Engine, Camera, LightManager, Skybox, UiHelper and gltfio APIs used in pilot; 1.56.0 pinned for inspected integration, not claimed latest or best-performing.
- https://central.sonatype.com/artifact/com.google.android.filament/filament-android/1.56.0 — Maven artifact.
- https://google.github.io/filament/main/filament.html — physical lighting, materials and mobile trade-offs.
- https://registry.khronos.org/glTF/specs/2.0/glTF-2.0.html — GLB and metallic-roughness model.
- https://polyhaven.com/license — CC0 HDRI/texture asset candidate. No such assets bundled yet; record provenance and hashes before use.
- https://developer.android.com/reference/android/media/MediaCodec — surface encoding. Existing GLES export kept; separately validate Filament render-to-encoder timestamps, frame pacing, overlays and audio before migration.
- https://developer.android.com/reference/android/media/AudioTrack — future low-latency mixing; pilot uses SoundPool with original generated samples and focus.

## Staged acceptance criteria
1. Build-26: actual native Filament lab, original GLB, finite representative journey, shadows, materials, movement, cameras, audio, device FPS and lifecycle. Check Mali on POCO, no black screen, asset loading, play/restart, audio focus, underwater transparency, compare actual rendering. Verify native ABI/page-size compatibility before wider deployment. Existing concepts and export remain intact.
2. Asset pipeline: professional original Blender-authored or programmatically authored detailed meshes, validated GLB, legally sourced CC0 HDRI/texture maps with per-file license manifest; optimize LOD, atlas, compression and instancing. Test modern supported Filament versions and Vulkan separately. No claim of real-world photorealism before actual renders.
3. Integrated scene adapter: deterministic railway snapshot -> Filament transforms, reusable world streaming, render-to-MediaCodec surface, exact timestamps and audio/overlay parity. Preserve old journal decoding and GLES fallback. Do not switch production renderer until tests pass.
4. Hero experiences: Mountain Expedition, Metro City, Underwater Express. Physically authored routes, station departures/stops/doors, signals, city roads/village/fountain transitions, ocean depth/tunnel, credible vehicles and vegetation. Original design; underwater transparent railway is fictional.
5. Cinematic and audio: shot planning based on route landmarks and train geometry, camera collision avoidance, free camera, headlight and time/weather lighting, moving clouds, spray, rain/snow, engine-specific motor/rail/brake/horn/bell/siren samples (original/clearly licensed), distance/panning and tunnel acoustics, deterministic export mix.
6. Expand operations: independent trains, block signals, junctions, traffic and construction editor only after flagship visual/performance acceptance.

## Device QA targets (not measured)
Stable 30 FPS target at adaptive preview resolution, no lifecycle crash or GPU allocation growth, verify actual frame times and thermal behavior over 10 min, visual inspection of train silhouette, station, terrain, glass and audio. Export test 720p/30 then 1080p/30 subject to codec and device capability. Realistic graphics are an asset, lighting, camera and simulation problem, not guaranteed by renderer selection.
