# Architecture

AlgoRhythm Pro is a single-module Android app (`app`) with a native C++ fingerprinting library.

```
app/src/main/
├── cpp/                     Native layer
│   ├── algorhythm_jni.cpp   JNI bridge: PCM → Chromaprint fingerprint
│   └── chromaprint/         Vendored Chromaprint 1.5.1 (LGPL-2.1) + KissFFT
└── java/com/algorhythm/pro/
    ├── AlgoApplication      App entry; per-profile Room databases
    ├── MainActivity         Compose host, biometric gate, listen-from-shortcut intents
    ├── recognition/         AudioCaptureEngine (mic PCM) · RecognitionService (screen-off)
    ├── fingerprint/         AudioFpJni (JNI wrapper)
    ├── identification/      AcoustID lookup + MusicBrainz enrichment + models
    ├── network/             iTunes search client (previews & artwork)
    ├── data/                Room v2 database, DAO, migrations, ConfigVault, Gemini client
    ├── telegram/            Backup & restore via Telegram Bot API, periodic BackupWorker
    ├── download/            Preview saving to MediaStore (Music/AlgoRhythm)
    ├── player/              Media3 PlaybackService + MediaController connection
    ├── biometric/           Profile definitions + biometric availability
    ├── lowram/              MemoryInfo-driven resource strategy
    ├── widget/              Glance home-screen widget + Quick Settings tile
    └── ui/                  Compose UI: 4-tab scaffold, screens, theme
```

## Identification pipeline

1. **Capture** — `AudioCaptureEngine` records 8–12 s of 44.1 kHz mono 16-bit PCM from the
   microphone (duration adapts to device memory via `LowRamOptimizer`). Amplitude callbacks drive
   the live waveform. The same engine runs inside `RecognitionService` (foreground service with
   `microphone` type) for screen-off use.
2. **Fingerprint** — `AudioFpJni.computeFingerprint` feeds the PCM to the native Chromaprint
   context and returns the compressed base64 fingerprint. Clips shorter than one second return
   null and are reported honestly.
3. **Match** — `IdentificationRepository` calls the AcoustID `v2/lookup` endpoint with the
   fingerprint and duration, selects the highest-scoring result that carries recordings, and
   joins artist names with their joinphrases.
4. **Enrichment** — MusicBrainz `ws/2/recording/{mbid}` adds album, genre tag, and canonical
   duration; the iTunes Search API adds artwork and a 30-second preview URL. Every network call
   degrades gracefully: missing pieces stay blank instead of being fabricated.
5. **Insight** — if the user configured an insights key, `synthesizeRhythmFlow` asks Gemini for a
   short listening note. Without a key this step is skipped silently.
6. **Persist** — the discovery is inserted into the active profile's Room database (schema v2,
   exported JSON schemas, explicit `MIGRATION_1_2`) and surfaced through `ListenPhase.Matched`.

## Data layer

- Room v2 with `exportSchema = true`; schemas are committed under `app/schemas/`.
- `MIGRATION_1_2` adds `album`, `streamUrl`, `artworkUrl`, `mbid`, `acoustid`, and `identifiedAt`
  columns; destructive migration is disabled.
- Each of the five profiles uses its own database file; the ViewModel re-collects flows through
  `flatMapLatest` on the active profile id so switching profiles always refreshes the UI.

## Secrets

`ConfigVault` encrypts user keys with an Android Keystore AES-GCM key (`enc1:` prefix) and keeps
placeholder values from `.env.example` from ever being reported as configured. Runtime keys always
take priority over build-time defaults. Biometric lock cannot be bypassed: authentication errors
keep the app locked.

## UI conventions

- Material 3, `AlgoRhythmTheme` with light/dark schemes and dynamic color on Android 12+.
- All user-facing text lives in `res/values/strings.xml`; the UI never exposes backend
  implementation details (storage engines, libraries, services). Third-party attribution appears
  once, in **You → About**.
- The UI never renders invented data: match strength comes from the AcoustID score; missing
  artwork, previews, or insights are simply hidden.

## Background & playback

- `RecognitionService`: foreground service (`FOREGROUND_SERVICE_TYPE_MICROPHONE`, declared in the
  manifest, requested via `POST_NOTIFICATIONS`) running one identification cycle per start.
- `PlaybackService`: Media3 `MediaSessionService` wrapping ExoPlayer with audio focus and
  becoming-noisy handling; `PlayerConnection` connects the UI through `MediaController`.

## CI

`.github/workflows/build.yml` builds debug + release on every push/PR, runs unit tests and lint,
and publishes signed releases to GitHub Releases on tags.
