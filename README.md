# DocBox

[![API](https://img.shields.io/badge/API-26%2B-brightgreen.svg)](https://android-arsenal.com/api?level=26)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-blue.svg)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-2026.02.01-blueviolet.svg)](https://developer.android.com/develop/ui/compose)
[![Mochi Compose](https://img.shields.io/badge/Mochi%20Compose-0.6.6-147A82.svg)](https://github.com/feice11/mochi-compose)
[![License](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

DocBox is a local Markdown notebook and ebook reader for Android, Windows, ChromeOS and Linux. Write horizontally or vertically, preview Markdown and export notes to local files.

[繁體中文](README.zh-TW.md) · [简体中文](README.zh-CN.md) · [Français](README.fr-FR.md)

## Install a published release

| Platform | Download | Installation |
| --- | --- | --- |
| Android 8.0+ | [DocBox 2.4.12 APK](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-2.4.12.apk) | Open the APK and choose **Update** to upgrade from 2.4.11 or any 2.4.12 test build. Keep the existing app installed. |
| Windows x64 | [DocBox Desktop 0.1.15 Setup](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-Setup-0.1.15-x64.exe) | Run Setup once, then search for **DocBox** in Start. The installer includes the local backend, Java runtime and H2 database. |
| ChromeOS / Linux | [DocBox PWA 2.4.12 (.tar.gz)](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz) | Requires Bash and Node.js 20+. Follow the steps below. |

[Release notes](https://github.com/yuzlyn/DocBox/releases/tag/v2.4.12) · [SHA-256 checksums](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/SHA256SUMS.txt)

Android build 272 uses the same project debug certificate as 2.4.11. Windows uses a self-signed test certificate, so you may see an unknown publisher warning. Before installing, compare `Get-FileHash .\DocBox-Setup-0.1.15-x64.exe` with `SHA256SUMS.txt` on the release page.

## What’s new in 2.4.12

- **Large folders.** When you add a folder with persistent read access, DocBox links to the original MOBI and AZW3 files and lists the volumes before loading covers. Keep the files in place, retain read access and rescan after adding volumes.
- **Comic pages.** Fixed opening comics that contain both legacy MOBI and KF8 editions. Single-image pages fit the screen without stretching. Tap either side to turn the page.
- **Loading feedback.** Folder imports and book opening now show a loading indicator that respects reduced motion. You can open previously imported copies directly.

<p align="center">
  <img src="docs/screenshots/android-online-search.png" width="21%" alt="Android online search with the Next page button">
  <img src="docs/screenshots/windows-library.png" width="70%" alt="Windows library in cover view">
</p>

## ChromeOS and Linux

On ChromeOS, enable the Linux development environment and copy the archive to **Linux files**. Install Node.js LTS, then run these commands in the directory containing the archive.

```sh
tar -xzf DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz
./DocBox-PWA-2.4.12-ChromeOS-Linux/install.sh
~/.local/bin/docbox
```

To upgrade, run the new installer and refresh the original tab. Start DocBox with `docbox` to use online sources through the local service.

Run `docbox` when `~/.local/bin` is on your PATH. ChromeOS opens Chrome and Linux opens the default browser. The local service listens on `127.0.0.1:4477`. Use the same browser profile and address to keep your notes and books available. Export important notes before clearing site data.

The editor supports full-width writing, vertical line numbers that follow wrapped text and local Markdown, TXT, DOCX and PNG downloads. Use Print to save a PDF.

[Guide](https://github.com/yuzlyn/DocBox/blob/chromeos-port/chromeos/README.md) · [Settings](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-tablet.png) · [Format panel](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-format.png)

## Windows and tablet editing

Right-click in the editor or press `Shift+F10` to insert a link, table, code block, formula or timestamp. Select text first to format it. Both writing directions support a smooth caret and centred manuscript cells. On Windows, press `F11` for fullscreen reading. When you reopen a book, DocBox restores your reading position. **Settings → About** shows the desktop version and opens the project in your default browser.

On Windows, open **Settings → Support the author** and select WeChat Pay or Alipay to enlarge the QR code.

The [Windows source and build instructions](https://github.com/yuzlyn/DocBox/tree/desktop-port/desktop-frontend) and [local backend](https://github.com/yuzlyn/DocBox/tree/desktop-port/desktop-backend) live on `desktop-port`. The rest of this README describes the Android app on `main`.

## Android features

Choose a notes folder with the system picker. Room stores note content, metadata and recovery drafts locally. No account or sync is required. Update checks and online book sources are optional. Books imported individually stay in the app's own directory.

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

### Opening and importing files

- **TXT and ebooks.** Import from the library or choose DocBox in another app’s **Open with** menu. DocBox reads TXT in sections, without converting it to Markdown. Supported encodings include UTF-8, GB18030 and UTF-16 with a byte order mark (BOM).
- **PDF.** Android’s built-in PDF renderer displays the original layout. Older notes imported from PDFs can still open the original file if the link is valid.
- **Word.** Open a `.docx` file, edit text in paragraphs and table cells, then save a new `.docx` copy. Legacy `.doc` files and full-page layout editing are unsupported.
- **Markdown and HTML.** DocBox imports `.md`, `.markdown` and HTML files as notes. HTML conversion keeps headings, lists, links and code blocks.

### Library and reader

- **Online sources.** No sources are bundled. In **Library → + → Add source**, paste an HTTPS subscription URL, an OPDS catalog URL or JSON, or import a JSON file. Submit once to import all supported entries. Manage them in **Settings → Library → Manage sources**. Turn on **Search first** to reserve a place in the default selection of up to 32 enabled sources. Search selected sources, read online and download ebooks, individual volumes, chapters or comics. See the [source guide and examples](docs/sources/README.md). Under **Manage sources**, select a source, tap **Sign in**, check the site address and tap **Verify in browser**. **Search in browser** carries over your search term. **Open homepage** opens the site without it. The browser and DocBox have separate sign-ins.
- TXT, EPUB, MOBI, AZW3 and FB2 books on a home shelf, with reading progress kept per book.
- **PDF comics.** In Library, tap **＋ → Add folder** to select a series. With persistent folder access, DocBox reads PDFs in place. Keep the originals and the folder permission. Open the folder card to browse by volume number and tap refresh to add new volumes. Tap the center of a page and choose **Layout** for single pages, vertical or horizontal scrolling, or right-to-left reading. Each volume remembers its page and preferences. Set separate page modes and margins for PDFs and e-books in **Settings → Library → Reading defaults**. For manga, select **Pages**, enable **Right to left**, and set the margin to 0. Each volume keeps any options you changed while reading.
- **Back to the library.** Both list and cover views keep your scroll position when you return from the reader.
- Native reader with horizontal or vertical layout, paged or scrolled, adjustable font size, line height and margins, and a Monet-derived paper tint.
- Imported fonts and note backgrounds apply to the reader as well.
- **Reading preferences for each book.** Horizontal and vertical layouts remember their own font, text size, line spacing, margins, theme and page turning mode. Changing one book leaves the others untouched.
- **Offline lookup.** Long-press an English word, tap **Look up** and select **EN–ZH**. The first lookup loads the updated dictionary automatically and keeps your imported dictionaries. Some entries include Chinese explanations or example sentences.
- **Offline English–Chinese dictionary.** The built-in dictionary contains 405,538 entries. Look up `bank` to see Chinese explanations and bilingual examples for both 銀行 (a financial institution) and 河岸 (a riverbank). Some entries also show the base form, such as `run` for `ran`.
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
- **Help** opens an offline copy of this README in the app language. The links at the top switch the language of the article without changing the rest of the app.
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

Run `./gradlew check --continue` for formatting checks, Android Lint and unit tests. Use `./gradlew spotlessApply` to format Kotlin and Java. For preview changes, run `npm ci` and `npm test` in `preview-engine`. In the Windows frontend and ChromeOS directories, use `npm run lint` to check the code and `npm run format:fix` to format it.

`./gradlew connectedDebugAndroidTest` runs the instrumentation tests, which include a rendering suite that writes sample PNG and PDF exports to the app's external files directory for visual inspection.

A release build (`./gradlew assembleRelease`) is signed with the debug keystore named in `app/build.gradle.kts`. Point it at your own keystore before publishing anywhere else.

## Tech stack

| Category | Technology |
|---|---|
| Language | [Kotlin](https://kotlinlang.org) 2.2.10 |
| UI | [Jetpack Compose](https://developer.android.com/develop/ui/compose) (BOM 2026.02.01) + [Mochi Compose](https://github.com/feice11/mochi-compose) 0.6.6 |
| Navigation | MochiNavigator + MochiNavHost |
| Architecture | MVVM, `ViewModel` + `StateFlow` |
| Markdown rendering | [markdown-it](https://github.com/markdown-it/markdown-it) 14 + [highlight.js](https://highlightjs.org) + [MathJax](https://www.mathjax.org), bundled into a WebView preview engine |
| File access | [Storage Access Framework](https://developer.android.com/guide/topics/providers/document-provider) (DocumentFile) 1.0.1 |
| Local data | [Room](https://developer.android.com/training/data-storage/room) 2.8.5, [DataStore](https://developer.android.com/topic/libraries/architecture/datastore) 1.1.7 |
| PDF text extraction | [PDFBox-Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0 |
| PDF viewing | [Android PdfRenderer](https://developer.android.com/reference/android/graphics/pdf/PdfRenderer) |
| Word editing | [Apache POI for Android](https://github.com/centic9/poi-on-android/releases/tag/5.2.5-4) 5.2.5-4 |
| Colour | [material-kolor](https://github.com/jordond/materialkolor) 4.1.1 |
| Build | Gradle 9.4.1, AGP 9.2.1, KSP 2.3.16, version catalog |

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
- Titles, tags, layout, drafts, statistics and books imported individually live in the app's private directory.
- Manual update checks request the latest release tag from GitHub. Optional book sources use the network for URL imports, refreshes, searches, covers, reading and downloads. Source sign-in is optional. Check the displayed HTTPS origin before entering credentials. Each source keeps its session in memory only. Typing stays local. Submitting an online search or testing a source may send the query to the selected sites.

## License

DocBox is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

DocBox is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the [GNU General Public License](LICENSE) for more details.

Copyright (C) 2025 Yuzlyn.

Third-party fonts, dictionaries, bundled JavaScript and sample files remain under their own licenses; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Full license texts are in [licenses/](licenses/).

---

<p align="center">
  <sub>Built by <a href="https://github.com/yuzlyn">Yuzlyn</a></sub>
</p>
