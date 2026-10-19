# AiBooks

A personal, offline-first Android studio for creating and reading **AI E-Books**
with Google **Gemini** (free tier). Think of it as a personal Google Play Books
alternative that also *writes* the books with you.

Built with Kotlin, Jetpack Compose, Room and the Gemini REST API.

## Features

**Tabs**
- **Studio** – every book you create with Gemini is saved here.
- **Library** – the books you choose to keep.
- **Settings** – API key, model name, system prompt, language, region, app
  language, reader defaults, and reusable presets.

**Studio chat**
- Write a book or the next chapter with Gemini.
- Attach an already-saved book to the chat and keep writing it.
- **Preview** any generated chapter in the Reader *before* saving it, then
  **Save to book** or **Regenerate** with a new prompt.
- Nothing is thrown away on its own. A **failed API call** stays as a bubble
  you can regenerate, and the prompt you typed but never sent is kept as a
  draft. Both remain until you clear them yourself.

**Chat history**
- Long-press any book to open its actions: open it, read its whole chat
  history, or delete it.
- The history shows every message, each tagged as a **saved chapter**, an
  **unsaved** reply, or a **failed call**, plus the unsent draft. Delete
  messages one at a time, or clear the lot.

**Reader**
- E-Books with adjustable font size and chapter navigation.
- **Read aloud** using your device's own text-to-speech, running in a
  foreground service so it keeps going in the background.
- **Backgrounds**: five plain colours *or* any of the ten book-cover designs,
  reused as a page background.

**Covers**
- Cover pages are **drawn in code** (no image files). Ten ready-made designs;
  only the title comes from AI. Pick a style when creating a book or later
  from the Studio header.

**Presets**
- Save the API key, model name, system prompt, language and region as a named
  preset, and switch between them at any time. Apply a preset, update it from
  the current settings, rename it or delete it.

**Languages**
- The app UI ships in **English and हिंदी** and can be switched in Settings.
- Book content language and region are separate settings fed to the model.

## Setup

1. Get a free Gemini API key from Google AI Studio.
2. Open **Settings** in the app and paste it.
3. (Optional) change the model name, system prompt, language and region, then
   save the whole bundle as a preset.

The key is stored only on your device (DataStore).

Default model: `gemini-3.8-flash`. It is editable in Settings.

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
- Audio books were removed: narration is done live by the device's own
  text-to-speech engine, so there is no AI voice and no audio files.
- The debug APK is self-signed with the Android debug key — fine for personal
  sideloading; add your own signing config for a release build.
