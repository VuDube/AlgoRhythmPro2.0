# Privacy Policy — AlgoRhythm Pro

Last updated: 2026

## What the app does

AlgoRhythm Pro identifies music playing around you. It works entirely with free public services
and stores your data on your device.

## Data that leaves your device

| Data | When | Where |
| --- | --- | --- |
| Short audio fingerprint (not audio itself) | Only when you tap Listen | AcoustID (acoustid.org) |
| Recording identifier | To enrich a match | MusicBrainz (musicbrainz.org) |
| Song title / artist query | To fetch previews and artwork | iTunes Search API (Apple) |
| Optional listening-insight request (song title, artist, genre) | Only if you add an insights key | Google Gemini API |
| Compressed copy of your library (backup file) | Only when you tap Back up now | Your own private Telegram chat |

Audio is never uploaded. Only a mathematical fingerprint derived from it is sent to AcoustID, and
only during an identification you triggered.

## Data stored on your device

- Identified songs (title, artist, album, genre, artwork and preview links, match strength) in the
  app's local database, kept separately per listening profile.
- Your connection keys, encrypted with the Android Keystore (AES-GCM). Keys are never included in
  backups and never leave the device except as required to call the matching services.
- Saved audio previews, if you choose to save them, in your device's music folder.

## Data collection

The app contains no analytics, no advertising, no trackers, and no crash-reporting SDKs.

## Backups

Backups are uploaded by the app directly to a Telegram chat you control using your own bot token.
Delete the message in Telegram to delete the backup. Restore replaces the current profile's
library after validating the backup file.

## Your control

- Clear a profile's entire history at any time in **You → Danger zone → Clear history**.
- Remove individual songs from the Library.
- Uninstalling the app removes all local data.

## Contact

Open an issue at <https://github.com/VuDube/AlgoRhythmPro2.0/issues>.
