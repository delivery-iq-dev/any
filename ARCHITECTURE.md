# Vybe Architecture Overview

```
com.vybe.audio
├── VybeApplication.kt         # Hilt + WorkManager configuration
├── MainActivity.kt            # Edge-to-edge host + Dynamic Artwork extraction
├── di/
│   └── VybeModule.kt          # Room database & DAO bindings
├── core/
│   ├── model/                 # Pure domain models (Track, Album, DSP, Theme, Extraction)
│   ├── designsystem/          # VybeTheme (6 modes), Palette extractor, custom UI components
│   ├── dsp/                   # Real PCM AudioProcessor, BiquadFilter, StereoReverb, StereoDelay
│   ├── playback/              # Media3 ExoPlayer + MediaSessionService + Controller
│   └── media/                 # VideoToAudioExtractor, AudioEditorEngine, LyricsParser
├── data/
│   ├── local/                 # Room Database, Entities, DAOs
│   ├── media/                 # LocalMediaScanner (MediaStore), LibraryScanWorker (WorkManager)
│   └── preferences/           # DataStore UserPreferences repository
└── ui/
    ├── VybeViewModel.kt       # Unified state orchestration across all subsystems
    ├── VybeAppShell.kt        # Adaptive monochrome sidebar + persistent mini-player
    └── screens/               # Home, Explore, Library, FullPlayerOverlay, SoundLab, Downloads, Settings
```
