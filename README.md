# DocBox

[![API](https://img.shields.io/badge/API-26%2B-brightgreen.svg)](https://android-arsenal.com/api?level=26)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-blue.svg)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-2026.02.01-blueviolet.svg)](https://developer.android.com/develop/ui/compose)
[![Mochi Compose](https://img.shields.io/badge/Mochi%20Compose-0.5.0-147A82.svg)](https://github.com/feice11/mochi-compose)
[![License](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

DocBox is a local Markdown notebook and ebook reader for Android, Windows, ChromeOS and Linux. Write horizontally or vertically, preview Markdown and export notes to local files.

[简体中文说明](README.zh-CN.md) · [Release notes](https://github.com/yuzlyn/DocBox/releases/tag/v2.4.4%2Bpwa.1) · [SHA-256 checksums](https://github.com/yuzlyn/DocBox/releases/download/v2.4.4%2Bpwa.1/SHA256SUMS.txt)

## Install

| Platform | Download | Installation |
| --- | --- | --- |
| ChromeOS / Linux | [DocBox PWA 2.4.4 (.tar.gz)](https://github.com/yuzlyn/DocBox/releases/download/v2.4.4%2Bpwa.1/DocBox-PWA-2.4.4-ChromeOS-Linux.tar.gz) | Requires Bash and Node.js 20+. Follow the steps below. |
| Android 8.0+ | [DocBox 2.4.4 APK](https://github.com/yuzlyn/DocBox/releases/download/v2.4.4%2Bpwa.1/DocBox-2.4.4.apk) | Open the APK and choose **Update** to upgrade from 2.4.3 or 2.4.4-test.6. Keep the existing app installed. |
| Windows x64 | [DocBox Desktop 0.1.8 Setup](https://github.com/yuzlyn/DocBox/releases/download/v2.4.4%2Bpwa.1/DocBox-Setup-0.1.8-x64.exe) | Run Setup once, then search for **DocBox** in Start. The installer includes the local backend, Java runtime and H2 database. |

Android build 223 uses the same project debug certificate as 2.4.3. Windows uses a self-signed test certificate, so you may see an unknown publisher warning. Before installing, compare `Get-FileHash .\DocBox-Setup-0.1.8-x64.exe` with `SHA256SUMS.txt` on the release page.

## ChromeOS and Linux

This release adds a prebuilt PWA. The Android APK and Windows installer are unchanged from 2.4.4. On ChromeOS, enable the Linux development environment and copy the archive to **Linux files**. Install Node.js LTS, then run these commands in the directory containing the archive.

```sh
tar -xzf DocBox-PWA-2.4.4-ChromeOS-Linux.tar.gz
./DocBox-PWA-2.4.4-ChromeOS-Linux/install.sh
~/.local/bin/docbox
```

Run `docbox` when `~/.local/bin` is on your PATH. ChromeOS opens Chrome and Linux opens the default browser. The local service listens on `127.0.0.1:4477`. Use the same browser profile and address to keep your notes and books available. Export important notes before clearing site data.

The editor supports full-width writing, vertical line numbers that follow wrapped text and local Markdown, TXT, DOCX and PNG downloads. Use Print to save a PDF.

[Guide](https://github.com/yuzlyn/DocBox/blob/v2.4.4%2Bpwa.1/chromeos/README.md) · [Settings](https://github.com/yuzlyn/DocBox/blob/v2.4.4%2Bpwa.1/docs/screenshots/chromeos-tablet.png) · [Format panel](https://github.com/yuzlyn/DocBox/blob/v2.4.4%2Bpwa.1/docs/screenshots/chromeos-format.png)

## What's new in Android 2.4.4 and Windows 0.1.8

- **Format text with one tap on Android.** Select a word and tap [Format](docs/screenshots/android-format.png) in the bottom toolbar, even with the keyboard open. The panel keeps your selection so you can apply bold or another style immediately.
- **See which setting you pressed.** Only the active row or control responds. Neighbouring rows stay in place. Both apps use shorter transitions and respect the system’s reduced motion preference.
- **Customise the cursor on both platforms.** In **Settings → Cursor**, choose a bar, underscore, filled box or empty box. Toggle blinking independently and choose instant movement or a 60, 90 or 150 ms transition.
- **Choose how books look on Android.** In **Settings → Book covers**, show the full cover, enlarge it, trim its borders, add a caption or hide covers altogether.

<p align="center">
  <img src="docs/screenshots/android-settings-press.png" width="24%" alt="Android settings with only the Dark mode row pressed">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/desktop-dark.png">
    <img src="docs/screenshots/desktop-settings.png" width="69%" alt="Windows settings grouped by appearance, writing defaults and cursor">
  </picture>
</p>

## Windows and tablet editing

Right-click in the editor or press `Shift+F10` to insert a link, table, code block, formula or timestamp. Select text first to format it. Both writing directions support a smooth caret and centred manuscript cells. On Windows, press `F11` for fullscreen reading. When you reopen a book, DocBox restores your reading position. **Settings → About** shows the desktop version and opens the project in your default browser.

The [Windows source and build instructions](https://github.com/yuzlyn/DocBox/tree/desktop-port/desktop-frontend) and [local backend](https://github.com/yuzlyn/DocBox/tree/desktop-port/desktop-backend) live on `desktop-port`. The rest of this README describes the Android app on `main`.

## Android features

Choose a notes folder with the system picker. Room stores metadata and recovery drafts locally. No account or sync is required. The app contacts GitHub only when you check for updates. Imported books stay in the app's own directory.

### Writing

- **Markdown with live preview.** markdown-it with the GFM flavour: tables, task lists, footnotes, `==highlight==`, `~sub~`, `^sup^`, definition lists and attribute blocks, plus syntax highlighting and MathJax formulas in a bundled WebView.
- **Inline HTML.** Tags such as `<br>`, `<span style="…">`, `<u>`, `<kbd>` and `<details>` render as written, the way the VS Code Markdown preview does. Scripts, iframes, event-handler attributes and `javascript:` URLs are stripped; the source view always shows the raw text.
- **Auto-save that survives a crash.** A draft lands in Room about 400 ms after you stop typing, the `.md` file is written about a second later, and the app flushes again when it goes to the background. If the process is killed mid-edit, the draft is written back on the next launch.
- **Horizontal or vertical.** Vertical mode reads top-to-bottom and right-to-left. Character advance (1.2em) and column pitch (1.72em) are set separately for vertical text, and a kinsoku pass keeps closing punctuation off the top of a column. When a long line wraps into the next column it stays the same line and is not numbered twice.
- **Writing grid.** Grid or ruled paper behind the text, filling the whole writing area rather than stopping at the last line, and using the same cell pitch as the exported image, so the editor and the shared picture are the same paper. In vertical mode every column — written or still blank — shares one pitch, so the cells stay aligned straight across the page.
- **Two layouts.** A masonry grid, or a single-column list. The list keeps a one-line excerpt and the date so a row is never just a title, and the source-format badge rides at the end of the title's last line in both.
- **Three sorts that actually differ.** Title (the default), created date and modified date. Title ignores case and falls back to the note id so equal rows never swap places between rebuilds. A file system only reports a modification time, so the created date is the moment DocBox first saw the file — it is kept across rescans instead of tracking every save.
- **Undo and redo** across edits, with the caret scrolled back into view.
- **Fullscreen writing.** Tap the button on the right of the bottom toolbar to hide the top bar. Tap again or press Back to restore it.

### Import

- `.docx`, `.pdf`, `.epub`, `.mobi` / `.azw3`, `.fb2`, `.html`, `.markdown` and plain text. The format is detected from the extension first and the file header second, so a file without an extension still opens.
- Each format has its own reader: Word's OOXML, PDFBox for the PDF text layer, OPF/spine for EPUB, and an HTML to Markdown converter that keeps headings, lists, links and code fences.
- Imported notes carry a small badge with the source format. A note imported from a PDF keeps a link to the original file so the editor can reopen the real layout; older notes can be re-linked once, and a start-up check drops links whose permission is gone.
- **Open with.** Word, PDF, HTML, Markdown, plain text and ebooks are declared in the manifest, both by MIME type and by extension, so DocBox shows up in another app's *Open with* menu. Ebooks go to the reader, everything else is imported as a note; a `.docx` is recognised as a document rather than a zipped book.

### Library and reader

- EPUB, MOBI and FB2 books on a home shelf, with reading progress kept per book.
- Native reader with horizontal or vertical layout, paged or scrolled, adjustable font size, line height and margins, and a Monet-derived paper tint.
- Imported fonts and note backgrounds apply to the reader as well.
- **Long-press to select.** Hold a book to enter selection; the top bar becomes a count with share and delete. Sharing sends the original file itself — no re-encoding and no temporary copy — and works for several books at once. Deleting always goes through selection, so cards keep the same height when you press them.
- **Bookshelf layouts.** Switch between a grid and a list. Hiding covers preserves your chosen cover style for the next time you show them.

### Share and export

- Export Markdown or plain text, or choose Word (`.docx`) to keep the writing direction and manuscript guides editable. Spacing may vary between word processors.
- PDF and PNG follow the note's direction: a vertical note exports vertical, with the same grid as the editor.
- PNG export can carry a profile card. Horizontal notes get the avatar on the left with nickname, email and GitHub on three lines to its right, both centred on the same horizontal axis. Vertical notes get the avatar on top with the three data columns below it. Position (before or after the text), avatar and each field can be toggled in the share sheet and are remembered. Long vertical notes keep extending leftwards instead of being cut off.
- Markdown and plain-text exports print the card as three lines of text; PDF prints the text without the avatar.

### Reading statistics

- Reading time, books read and files edited, all computed on device.
- A year-long heat map plus rankings for books and files.
- The stats screen greets you with your nickname and avatar. Each category can be switched off in Settings, and turning statistics off stops writes entirely.

### Look and feel

- Mochi Compose: Monet wallpaper colours, custom seed colours or Catppuccin (Latte, Frappé, Macchiato and Mocha), plus dark mode and card shapes.
- Import your own `.ttf` / `.otf` fonts and set a default for the editor and for the reader separately. Imported fonts can be deleted again.
- Note background: Monet, a solid colour, or your own image (several can be imported). Text on an image can be forced dark or light.
- Four languages: 繁體中文, 简体中文, English, Français. Switch at runtime, or leave it on *Follow system* so the app matches whatever the device is set to. Every screen is covered, including error messages.
- Navigation adapts to the window: in landscape at 840dp and wider a 256dp sidebar stays put on the left while pages change on the right — destinations, search, layout and sort, plus the profile card at the bottom — and it persists on Settings, Help, Author and Stats too. Portrait and phones keep the top bar and the drawer. Grids size their own columns: masonry fills the width, the list turns into two columns once there is room.
- Opening a note never tears anything down: the grid and the sidebar stay put, so nothing re-flows behind the transition and text is never scaled. Phones grow the tapped card into the page; on tablets the editor slides in inside the detail pane, so a neighbouring card is never swept over.
- Notes and books fade in together on the first screen. Scrolling reveals items immediately. Changing the sort order returns you to the first row.
- With reduced motion enabled, setting rows stay still when pressed and the cursor moves instantly without blinking.
- The launcher icon is part of the theme: six glyphs over the active palette, chosen in Settings. The splash screen uses that same icon and follows light/dark and the colour scheme, so it never flashes the wrong colour.

## Build for Android

Requirements: JDK 17 or newer, and an Android SDK with platform 37 and its build tools.

```bash
git clone https://github.com/yuzlyn/DocBox.git
cd DocBox
./gradlew assembleDebug
```

`./gradlew test` runs the JVM test suite. `./gradlew connectedDebugAndroidTest` runs the instrumentation tests, which include a rendering suite that writes sample PNG and PDF exports to the app's external files directory for visual inspection.

A release build (`./gradlew assembleRelease`) is signed with the debug keystore named in `app/build.gradle.kts`. Point it at your own keystore before publishing anywhere else.

## Tech stack

| Category | Technology |
|---|---|
| Language | [Kotlin](https://kotlinlang.org) 2.2.10 |
| UI | [Jetpack Compose](https://developer.android.com/develop/ui/compose) (BOM 2026.02.01) + [Mochi Compose](https://github.com/feice11/mochi-compose) 0.5.0 |
| Navigation | MochiNavigator + MochiNavHost |
| Architecture | MVVM, `ViewModel` + `StateFlow` |
| Markdown rendering | [markdown-it](https://github.com/markdown-it/markdown-it) 14 + [highlight.js](https://highlightjs.org) + [MathJax](https://www.mathjax.org), bundled into a WebView preview engine |
| File access | [Storage Access Framework](https://developer.android.com/guide/topics/providers/document-provider) (DocumentFile) 1.0.1 |
| Local data | [Room](https://developer.android.com/training/data-storage/room) 2.8.5, [DataStore](https://developer.android.com/topic/libraries/architecture/datastore) 1.1.7 |
| PDF text extraction | [PDFBox-Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0 |
| Colour | [material-kolor](https://github.com/jordond/materialkolor) 4.0.5 |
| Build | Gradle 9.4.1, AGP 9.2.1, KSP 2.2.10-2.0.2, version catalog |

## Project layout

```
app/src/main/java/com/yuzlyn/mdeditor/
├── MainActivity.kt              # Entry point, MochiNavigator back stack, transitions
├── data/
│   ├── local/                   # Room database, DAOs, entities, migrations
│   ├── repository/              # Note repository and merge rules
│   ├── settings/                # DataStore-backed AppSettings
│   ├── preview/                 # Preview palette and rendering config
│   ├── profile/                 # Author profile used by the export card
│   ├── book/                    # EPUB / MOBI / FB2 parsing, reader state
│   ├── importer/                # DOCX, PDF, HTML readers
│   ├── export/                  # DOCX writer, PDF/PNG renderer, export card
│   ├── fonts/                   # User font import
│   ├── backgrounds/             # Note background store
│   └── stats/                   # Reading and editing statistics
├── ui/
│   ├── component/               # Vertical body editor, cell text, writing guide
│   ├── i18n/                    # Four-language strings and help content
│   ├── navigation/              # NavKey destinations
│   ├── screen/                  # Editor, library, settings, profile, help
│   ├── reader/                  # Book reader
│   ├── stats/                   # Stats screen and its settings
│   ├── theme/                   # Colour, type, spacing, launcher icon
│   └── viewmodel/               # Screen state holders

app/src/test/                    # JVM tests (parsers, layout, export, stats)
app/src/androidTest/             # Instrumentation and export rendering tests
preview-engine/                  # Source for the bundled WebView preview engine
icon-samples/                    # Launcher icon generators and samples
tools/                           # Helper scripts (test book generation)
```

## Data and privacy

- Note bodies are `.md` files in the folder you picked. Removing the app does not remove them.
- Titles, tags, layout, drafts, statistics and imported books live in the app's private directory.
- The app's only network request is the update check you trigger yourself: it asks GitHub for the latest release tag and sends no local data.

## License

DocBox is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

DocBox is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the [GNU General Public License](LICENSE) for more details.

Copyright (C) 2025 Yuzlyn.

Third-party fonts, dictionaries, bundled JavaScript and sample files remain under their own licenses; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Full license texts are in [licenses/](licenses/).

---

<p align="center">
  <sub>Built by <a href="https://github.com/yuzlyn">Yuzlyn</a></sub>
</p>
