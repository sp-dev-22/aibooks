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
- Pages turn with a **swipe left or right**. Chapter switching is in the
  header; the footer only shows where you are and the Read aloud control.
- E-Books with adjustable font size, chapter navigation and paged layout.
- **Read aloud** hands the engine one paragraph at a time — never the whole
  chapter. The paragraph being spoken is highlighted, the highlight walks
  down the page on its own, and the next page opens automatically. Tap any
  paragraph to start reading from there.
- It runs in a foreground service holding a wake lock, so it keeps going with
  the app in the background and the screen locked. The notification shows the
  page and a Stop button.
- The speech engine is **kept warm** rather than built on the tap. Creating a
  `TextToSpeech` instance queries the installed engines and binds across
  processes to the engine service, which is the real cost of starting to
  read. The app warms it once the first frame is up and again when a book is
  opened, and it caches the language and voice (both are cross-process calls)
  instead of re-applying them for every paragraph. An on-device voice is
  preferred over a network one.
- `AndroidManifest.xml` declares the `TTS_SERVICE` intent in `<queries>`,
  which apps targeting Android 11+ need in order to see text-to-speech
  engines at all.
- **Backgrounds**: five plain colours *or* any of the twelve book-cover
  designs, reused as a page background.
- **Continue marks**: mark the page you are on and the book opens there next
  time. Marked books show a Continue badge.
- **Chapter editing**: a chapter sent from the chat opens in an edit screen
  where the title and the text can be changed before saving, and chapters can
  be deleted from the chapter list.

**Covers**
- Cover pages are **drawn in code** (no image files). Twelve designs with
  gradients, waves, aurora ribbons, neon grids and more. Pick a style when
  creating a book, or edit it later from the Studio header or a book's
  long-press menu.
- **Cover details** put real text on that cover: subtitle, author,
  publication, series and edition. The same lines are drawn on the cover page
  of the exported PDF, so a book keeps one face.

**Locking**
- Any book can be protected with a **PIN**, asked for whenever it is opened.
- The whole app can be locked behind your **fingerprint, PIN, password or
  pattern** (Settings → App lock). It re-arms whenever the app leaves the
  foreground.

**Errors**
- A failed Gemini call explains itself in plain words — what went wrong, what
  to check, and the server's own message — instead of a bare status code.

**Backup & restore**
- **Settings → Backup & restore** writes every book, chapter, chat history,
  preset and setting to one JSON file, and restores it again. Restored books
  are always added as new copies, so nothing existing is overwritten.
- Any single book can be backed up on its own from its long-press menu.

**PDF export**
- Long-press a book and choose **Export as PDF**. The PDF gets a drawn cover
  page in that book's cover colours, then every chapter, paginated, as real
  selectable text.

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
(workflow: *Build APK*). Download the artifact named **AiBooks-apk**, which
contains a signed release build and a debug build.

### Signing

Every build is signed with one key, kept in the repository's Actions secrets
(`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`,
`SIGNING_KEY_PASSWORD`) and restored by the workflow. That is what lets a new
APK install over the previous one. Without it, each run would generate a
throwaway debug key and Android would refuse the update.

The key is deliberately **not** committed to the repository. GitHub secrets
cannot be read back once written, so keep your own copy somewhere safe — if
the secret is ever lost, a new key means one more uninstall-and-reinstall.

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
- The book PIN is a convenience lock, not encryption: it is stored as a
  salted hash, but the book files themselves are not encrypted.
- The debug APK is self-signed with the Android debug key — fine for personal
  sideloading; add your own signing config for a release build.
