# AiBooks

A personal, offline-first Android studio for creating and reading **AI E-Books**
with Google **Gemini** (free tier). Think of it as a personal Google Play Books
alternative that also *writes* the books with you.

Built with Kotlin, Jetpack Compose, Room and the Gemini REST API.

**Version 1.8.1.1** — see [What's New](#whats-new-in-1811) below.

## License & distribution

AiBooks is licensed under the **PolyForm Noncommercial License 1.0.0** —
see [LICENSE](LICENSE). Copyright 2026 Somdatt Prajapat.

- **Personal use only.** Use it for yourself, for study, for hobby projects.
- **Distribution is GitHub only.** Releases are published here, on this
  repository's Releases page. There is no Play Store listing and no other
  store or mirror.
- Noncommercial use by charities, schools, public research bodies and
  similar organisations is permitted under the licence.

## Features

**Tabs**
- **Studio** – every book you create with Gemini is saved here. A book
  moves to the **Library** when you save it there — Studio is where a book
  is written, Library is where finished books live.
- **Library** – the books you choose to keep. Search and sort your books by
  title or date.
- **Settings** – API key, model name, system prompt, language, region, app
  language, reader defaults, and reusable presets.

**Studio chat**
- Write a book or the next chapter with Gemini. The reply **streams in**
  as it is generated, so you watch the chapter appear instead of waiting
  for the whole thing.
- Attach an already-saved book to the chat and keep writing it.
- **Save flow:** when a generated chapter is ready, **Save** opens a
  read-only **Reader preview** of exactly what will be saved — check it,
  then tap **Confirm Save** to add it to the book, or go back and
  **Regenerate** with a new prompt. Nothing is saved without that confirm.
- Every chat message has inline **Edit**, **Regenerate** and **Copy**
  buttons under it.
- Nothing is thrown away on its own. A **failed API call** stays as a bubble
  you can regenerate, and the prompt you typed but never sent is kept as a
  draft. Both remain until you clear them yourself.
- Delete any single message with the bin icon, or clear the whole chat from
  the overflow menu.

**Import books (EPUB / PDF / TXT)**
- Import a book file from your device: **.epub**, **.pdf** or **.txt**.
- The text is split into chapters on headings (Chapter / अध्याय / Part /
  Section) or, without headings, every ~4000 characters. Imported books go
  straight into the Library.
- PDF text extraction is best-effort: it reads the text already stored in
  the file. A scanned or image-only PDF has no text to read and will fail
  with a message instead of importing nothing.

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
- **Speed & pitch:** set the reading speed and pitch globally in Settings,
  or per book while reading — each book can have its own speed, pitch and
  voice. Pick a **Male or Female voice** for a book when you build it, and
  the Reader uses that voice.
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
- **Reading progress & stats:** see how far through a book you are and your
  reading stats in the Library.
- **Chapter editing**: a chapter sent from the chat opens in an edit screen
  where the title and the text can be changed before saving, and chapters can
  be deleted from the chapter list. Deleting a chapter renumbers the ones
  that remain, so chapter order never has gaps.

**Covers**
- Cover pages are **drawn in code** (no image files). Twelve designs with
  gradients, waves, aurora ribbons, neon grids and more. Pick a style when
  creating a book, or edit it later from the Studio header or a book's
  long-press menu.
- **Cover details** put real text on that cover: subtitle, author,
  publication, series and edition. The same lines are drawn on the cover page
  of the exported PDF, so a book keeps one face. Cover details are editable
  per book.

**Locking**
- Any book can be protected with a **PIN**, asked for whenever it is opened.
- The whole app can be locked behind your **fingerprint, PIN, password or
  pattern** (Settings → App lock). It re-arms whenever the app leaves the
  foreground.

**Errors**
- A failed Gemini call explains itself in plain words — what went wrong, what
  to check, and the server's own message — instead of a bare status code.
- The API key is yours to enter: if no key is set, the app tells you so with
  a popup / toast / notification instead of failing silently.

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

**What's New & Check for update**
- After an update, a **What's New** popup shows what changed in this version
  (also in Settings).
- **Settings → Check for update** opens the GitHub Releases page, where the
  latest APK is published.

**Languages**
- The app UI ships in **English and हिंदी** and can be switched in Settings.
- Book content language and region are separate settings fed to the model.

## What's New in 1.8.1.1

- Fixed a crash when opening a book.
- **Edit book title** — long-press a book, or use Edit details.
- Chat messages now have inline **Edit**, **Regenerate** and **Copy**
  buttons.
- Draw pictures removed completely (they did not work reliably). Any draw
  block left in an old chapter is hidden from the Reader and PDF.

## What's New in 1.8.1.0

- Import EPUB / PDF / TXT books into the Library.
- Search & sort in the Library.
- Reading speed & pitch, globally and per book; per-book Male/Female voice.
- Studio chat streams replies as they are generated.
- Studio Save shows a read-only Reader preview — Confirm Save to keep it.
- Reading progress & stats.
- What's New popup on update, and Check for update in Settings.
- Proper database migration (v2 → v3) — no more destructive fallback, your
  library survives the update. The two leftover Audio-Book columns
  (`books.type`, `chapters.audioPath`) are removed for good.
- Deleting a chapter renumbers the rest, so chapter order stays clean.
- Pushing a `v*` tag now publishes a GitHub Release with the signed APK.

## Setup

1. Get a free Gemini API key from Google AI Studio.
2. Open **Settings** in the app and paste it.
3. (Optional) change the model name, system prompt, language and region, then
   save the whole bundle as a preset.

The key is stored only on your device (DataStore). The app never sends it
anywhere except to Google's Gemini API when you generate text.

Default model: `gemini-3.8-flash`. It is editable in Settings.

## Build

The APK is built automatically by GitHub Actions on every push to `main`
(workflow: *Build APK*). Download the artifact named **AiBooks-apk**, which
contains a signed release build and a debug build.

Pushing a version tag (for example `v1.8.1.0`) also publishes a **GitHub
Release** with the signed release APK attached.

### Signing

Every build is signed with one key, kept in the repository's Actions secrets
(`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`,
`SIGNING_KEY_PASSWORD`) and restored by the workflow. That is what lets a new
APK install over the previous one. Without it, each run would generate a
throwaway debug key and Android would refuse the update.

The key is deliberately **not** committed to the repository (`.gitignore`
excludes `*.p12`). GitHub secrets cannot be read back once written, so keep
your own copy somewhere safe — if the secret is ever lost, a new key means
one more uninstall-and-reinstall.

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
- The book PIN is a convenience lock, not encryption: it is stored as a
  salted hash, but the book files themselves are not encrypted.
- The debug APK is self-signed with the Android debug key — fine for personal
  sideloading; add your own signing config for a release build.
- No account, no server, no cloud sync: everything lives on your device
  except the Gemini API calls you make while writing.
