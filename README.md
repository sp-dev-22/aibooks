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
- Delete any single message with the bin icon, or clear the whole chat from
  the overflow menu.

**Opening a book**
- Long-press any book for **Open book**, **Open chat** and **Delete book**.
  Open chat goes straight to the full chat interface for that book, where you
  can keep writing.

**Reader**
- E-Books with adjustable font size, chapter navigation and paged layout.
- **Read aloud** hands the engine a small piece at a time — never the whole
  chapter. The piece being spoken is highlighted, the highlight walks down
  the page on its own, and the next page opens automatically. Tap any piece
  to start reading from there.
- It runs in a foreground service holding a wake lock, so it keeps going with
  the app in the background and the screen locked. The notification shows the
  page and a Stop button.
- **Backgrounds**: five plain colours *or* any of the twelve book-cover
  designs, reused as a page background.

**Covers**
- Cover pages are **drawn in code** (no image files). Twelve designs with
  gradients, waves, aurora ribbons, neon grids and more; only the title comes
  from AI. Pick a style when creating a book or later from the Studio header.

**Presets**
- Save the API key, model name, system prompt, language and region as a named
  preset, and switch between them at any time. The edit button opens every
  field of the preset, not just its name.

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
- Narration uses the device's own text-to-speech engine. There is no AI voice
  and no audio files.
- Two columns left over from the removed Audio-Book feature (`books.type` and
  `chapters.audioPath`) are kept unused so existing installs do not need a
  table rebuild.
- The debug APK is self-signed with the Android debug key — fine for personal
  sideloading; add your own signing config for a release build.
