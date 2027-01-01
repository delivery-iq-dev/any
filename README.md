# Vybe — Premium Monochrome Music Player & Audio Studioering Studio (Android)

Vybe is a modern, production-oriented Android music ecosystem built with **Kotlin**, **Jetpack Compose**, **Media3 ExoPlayer**, **Room**, **DataStore**, **Hilt**, **WorkManager**, and a real-time **PCM Audio DSP Studio**.

## Key Implemented Subsystems

1. **Design System & 6-Theme Studio** (`core/designsystem/`)
   - Obsidian (`#050505`), Graphite, Titanium, Midnight, Dynamic Artwork (`androidx.palette`), and Custom themes.
   - Smooth animated theme transitions persisted in Jetpack DataStore.
   - Reusable monochrome components: `VybeSurfaceCard`, `VybePillButton`, `VybePrecisionSlider`, `VybeWaveformScrubber`, `VybePeakMeter`, `VybeStatusBadge`.

2. **Real-Time Sound Lab DSP Pipeline** (`core/dsp/`)
   - `VybeDspAudioProcessor` plugs directly into ExoPlayer's `DefaultAudioSink` (no fake sliders).
   - 10-band RBJ Biquad Graphic EQ (31 Hz–16 kHz) with 13 built-in presets + custom preset CRUD in Room.
   - Bass Studioering (low-shelf, sub-bass peaking, clarity, saturation, soft limiter).
   - Spatial Audio & 8D (stereo panning orbit LFO, M/S stereo width, headphone crossfeed, channel balance).
   - Schroeder/Freeverb-style Stereo Reverb, Stereo/Ping-Pong/Tape/Slapback Delay, Vocal Studio (clarity/presence/warmth/brightness/compression/de-esser), Dynamics (compressor, limiter, noise gate), Filters (HP/LP/Notch/Exciter), Modulation (tremolo/chorus/flanger/auto-pan), and Lo-Fi Texture (saturation/soft clip/bit crusher).
   - Reorderable processing chain, per-module bypass, master bypass, live peak metering, and A/B comparison.

3. **Playback Studio** (`core/playback/`)
   - Media3 `ExoPlayer` + `MediaSessionService` (`VybePlaybackService`) with background playback, lock-screen/Bluetooth controls, audio focus, shuffle/repeat, speed control, and sleep timer.

4. **Local Media Library & Persistence** (`data/`)
   - Room database (`tracks`, `playlists`, `playlist_tracks`, `excluded_folders`, `eq_presets`, `lyrics_cache`, `managed_files`).
   - Incremental `MediaStore` scanner with metadata/bitrate/sample-rate extraction, duplicate detection, and `WorkManager` background worker.

5. **Video-to-Audio Extraction & Audio Editor** (`core/media/`)
   - Device-native `MediaExtractor` + `MediaMuxer` stream extraction with trim range, progress Flow, cancellation, and overwrite protection.
   - Non-destructive `AudioEditorStudio` for waveform peak extraction and WAV export (trim, fade-in/out, gain, peak normalization).

6. **Lyrics System** (`core/media/LyricsParser.kt`)
   - Synchronized LRC and plain lyrics parser, offline Room cache, and manual editor.

## Build & Run Instructions

1. Open the `Vybe` folder in **Android Studio Ladybug (2024.2+)** or newer.
2. Ensure **JDK 17** and **Android SDK Platform 35** are installed.
3. Let Gradle sync using `gradle/libs.versions.toml`.
4. Run unit tests: `./gradlew testDebugUnitTest`
5. Build APK: `./gradlew assembleDebug` (output at `app/build/outputs/apk/debug/`).

## Technical Notes

- **Native Codec Transcoding**: `VideoToAudioExtractor` currently extracts native container audio streams via `MediaExtractor`/`MediaMuxer` into `.m4a` with zero external proprietary binaries. To transcode between arbitrary codecs (e.g., FLAC/MP3/OPUS), add an appropriately licensed FFmpeg Kit or Media3 `Transformer` encoder adapter behind the same interface.
- **Audio Output Path**: DSP runs on 16-bit PCM frames before `AudioTrack`. Actual end-to-end resolution depends on the Android device DAC and Bluetooth codec.
