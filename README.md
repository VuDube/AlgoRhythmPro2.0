# AlgoRhythm Pro

A native Android music identification app. Point your phone at any playing music, tap once, and
AlgoRhythm tells you what song it is — with artwork, album, genre, a short listening insight, and
a 30-second preview you can play or save.

Built with Kotlin, Jetpack Compose (Material 3), and a native C++ audio fingerprinting engine.

## Features

- **Real song identification** — audio is fingerprinted on-device with the open-source
  [Chromaprint](https://acoustid.org/chromaprint) library and matched against the free
  [AcoustID](https://acoustid.org/) service, then enriched with
  [MusicBrainz](https://musicbrainz.org/) metadata and iTunes previews/artwork.
- **Clean, jargon-free interface** — four tabs (Listen, Library, Discover, You), Material 3
  light/dark/dynamic theming, animated waveform, and a match sheet with the real match strength.
- **Personal library** — every find is stored per listening profile with search powered by the
  local database, preview playback through a Media3 media session, and optional saving of
  previews to your device's music folder.
- **Discover** — request similar-song suggestions based on what you just heard, or look up any
  song and play previews instantly.
- **Five listening profiles** — each profile keeps a fully separate history.
- **App lock** — optional biometric/screen-lock gate on launch.
- **Backup & restore** — one-tap encrypted-at-rest library backup to your own private Telegram
  chat, and full restore on any device.
- **Everywhere access** — home-screen widget, Quick Settings tile, and an app shortcut to start
  listening instantly. Background recognition also works from the notification (screen-off).
- **Low-resource friendly** — capture length and waveform density adapt to the device's memory.

## Zero-cost stack

| Concern | Solution | Cost |
| --- | --- | --- |
| Audio fingerprinting | Chromaprint (C++, vendored) | Free, open source |
| Fingerprint matching | AcoustID public API (free key) | Free |
| Metadata | MusicBrainz ws/2 API | Free |
| Previews & artwork | iTunes Search API | Free |
| Listening insights | Gemini API free tier (optional, your key) | Free |
| Backups | Telegram Bot API (your own bot) | Free |
| CI & releases | GitHub Actions + GitHub Releases | Free |

## Getting an identification key

1. Create a free AcoustID application key at <https://acoustid.org/new-application>.
2. In the app, open **You → Connections**, paste your **Song recognition key**, and save.

Optional: add a **Song insights key** (Google AI Studio) for listening insights, and a Telegram
bot token + chat id for backup/restore.

## Building

Requirements: JDK 17, Android SDK 36, NDK + CMake.

```bash
./gradlew assembleDebug        # debug build
./gradlew testDebugUnitTest    # unit tests
./gradlew lintDebug            # lint
```

Release builds are signed in CI from repository secrets (`KEYSTORE_BASE64`, `STORE_PASSWORD`,
`KEY_ALIAS`, `KEY_PASSWORD`) and attached to GitHub Releases on tagged commits.

## Configuration

Copy `.env.example` to `.env` for local builds. Values from `.env` are injected as build config
fields; users can also set their keys at runtime in **You → Connections** — those are stored
encrypted with the Android Keystore and take priority. Never commit `.env`.

## Contributing

Open an issue describing the change, then submit a PR against `main`. Keep code Kotlin + Compose,
keep user-facing strings in `res/values/strings.xml`, and keep the UI free of implementation
jargon.

## License

[MIT](LICENSE) — Chromaprint is vendored under
[LGPL-2.1](app/src/main/cpp/chromaprint/src/LICENSE.md).
