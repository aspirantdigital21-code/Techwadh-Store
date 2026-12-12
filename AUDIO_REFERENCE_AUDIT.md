# Audio reference audit — 2026-12-12
All 16 original MP4 files reopened with ffprobe and decoded to mono 8 kHz float PCM for signal analysis. Activity is percentage of 50ms blocks above RMS 0.005; not a music/speech classification or human listening review. All 16 have AAC audio and 480x854 vertical video; suitable as concept/quality inspiration, not cleared for redistribution. No source audio or video copied into app. Exact music identity, ownership, speech and license not established. Sound design below is original proposed event mapping from visual concept, not a claim about the original soundtrack.
| ID | Reference | Seconds | Active audio | Proposed original sound |
|---|---|---:|---:|---|
| 01 | Different drop height | 25.6 | 93% | impact, fountain cascade |
| 02 | The ball builds the wall | 32.0 | 96% | bounce, block placement |
| 03 | It took 174 bounces | 67.1 | 95% | pitched bounce, completion |
| 04 | How Many Folds | 35.0 | 97% | paper fold, scale transition |
| 05 | Six Nations | 43.0 | 69% | collision, elimination cue |
| 06 | Which song is the bouncing balls playing | 21.8 | 94% | original note sequence; no copied melody |
| 07 | Every ball touches gear | 70.6 | 87% | short metallic impact, multiplication cue (Build-4 synth) |
| 08 | Cargo train spiral | 37.5 | 100% | rail rhythm, motor/rolling sound |
| 09 | 1 to 6561 | 21.8 | 88% | subdivision chime (Build-4 synth) |
| 10 | Monogon to circle | 24.8 | 41% | geometric snap, morph tone |
| 11 | Cutting the Moon | 58.5 | 100% | scale/cut cue, ambient texture |
| 12 | _instalike | 14.5 | 74% | grid pulses, soft clicks |
| 13 | GOIN SpringEnv30 | 59.5 | 55% | rolling, impact, checkpoints |
| 14 | Each marble brings a new sound | 40.0 | 87% | original tuned percussion |
| 15 | Shape center | 77.8 | 98% | barrier impact, success |
| 16 | Cube roll and fit | 12.1 | 59% | pivot thud, precise fit |
## Asset policy
Build-4 uses only original mathematical synthesis, no third-party assets, no copied composition. Kenney Interface Sounds official page https://kenney.nl/assets/interface-sounds states CC0; approved candidate for future assets, not yet bundled. For each future asset record exact URL, author, file name, license, date, hash and redistribution/export rights; prefer CC0/public domain, otherwise explicit commercial video/app redistribution permission. No guarantees about platform automated copyright claims. Live audio is rate-limited; export needs separate sample-clock deterministic mixer, not recording live SoundPool output. Human auditory and timing review pending on phone.

## Build-5 creator feedback / 2026-12-12
Owner reports Build-4 generally working; asks louder audio, no visible collapsed-panel label in recordings, swipe-up from bottom to restore settings, higher adjustable particle caps, multiple draggable text layers (including Spanish/other languages), 4–5 designs per existing and future concept. Build-5 implements original SFX waveform gain 12000→22000 with default SoundPool gain 0.90 vs 0.45, single concurrent stream to bound overlap, saved 0–100% volume slider (phone media volume unchanged); 12 independent per-scene Unicode layers with drag, edit/select/delete/color/size, normalized placement and migration from Build-4 text. Clean preview removes all app chrome/handle; invisible bottom 64dp upward gesture restores settings (Android system gesture conflicts pending test). Particle cap steps 64–4096; default 512 unchanged; upper levels experimental on POCO, no inter-particle collision. Five reactor designs use shared CPU/GPU radial boundary parameters and approximate radial collision, five square designs use geometry layout/growth shader variants; these are variants not ten independent concepts. Persist per-scene design. Build-4 signed release run 49005997917 verified success; owner feedback is not a full independent test report. Build-5 requested; CI and device tests pending. Text/audio still live preview only, not full MP4 export. Preserve previous builds and signer. Future concepts should have 4–5 meaningful configurable variants where suitable, without counting as independent concepts.
