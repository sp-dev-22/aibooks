# AiBooks

A personal, offline-first Android studio for creating and reading **AI E-Books** and
**Audio-Books** with Google **Gemini** (free tier). Think of it as a personal
Google Play Books alternative that also *writes* the books with you.

Built with Kotlin, Jetpack Compose, Room, Media3 (ExoPlayer) and the Gemini REST API.

## Features

**Tabs**
- **Studio** – every E-Book / Audio-Book you create with Gemini is saved here.
- **Library** – the books you choose to keep.
- **Settings** – API key, model names (text + audio), system prompt, content
  language, region, app language, reader defaults.

**Studio chat**
- Write a book or the next chapter with Gemini.
- Attach an already-saved book to the chat and keep writing it.
- **Preview** any generated chapter in the Reader *before* saving it, then
  **Save to book** or **Regenerate** with a new prompt.

**Reader**
- E-Books: adjustable font size, five background palettes, chapter navigation.
- **Read aloud** with on-device TTS that keeps running in the background
  (foreground service + notification).
- Audio-Books: generated with Gemini TTS, played through Media3 with a
  MediaSession, so playback continues in the background and from the
  lock screen. Speed control (0.75x–2x) and seek.

**Covers**
- Cover pages are **drawn in code** (no image files). Ten ready-made designs;
  only the title comes from AI. Pick a style when creating a book or later
  from the Studio header.

**Long chapters**
- TTS models accept at most 8192 input tokens, so a long chapter is narrated
  in sentence-sized pieces and the audio is joined into one WAV.

**Languages**
- The app UI ships in **English and हिंदी** and can be switched in Settings.
- Book content language and region are separate settings fed to the model.

## Setup

1. Get a free Gemini API key from Google AI Studio.
2. Open **Settings** in the app and paste it.
3. (Optional) change the text model, audio model, system prompt, language and region.

The key is stored only on your device (DataStore).

Default models:
- Text: `gemini-3.8-flash`
- Audio (TTS): `gemini-3.8-flash-tts`

Both can be changed in Settings. `gemini-3.8-flash-lite-tts` is a faster,
cheaper alternative for the audio model if you want quicker generation.

## Build

The APK is built automatically by GitHub Actions on every push to `main`
(workflow: *Build APK*). Download the artifact named **AiBooks-debug-apk**.

Locally:

```bash
./gradlew assembleDebug
# output: app/build/outputs/apk/debug/app-debug.apk
```

Requirements: JDK 17, Android SDK with platform 35.

## Notes

- `minSdk` 26, `targetSdk` 35.
- Audio chapters are written as WAV files into the app's private storage.
- The debug APK is self-signed with the Android debug key — fine for personal
  sideloading; add your own signing config for a release build.
