# DocBox · 文書匣子

[![API](https://img.shields.io/badge/API-26%2B-brightgreen.svg)](https://android-arsenal.com/api?level=26)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-blue.svg)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-2026.02.01-blueviolet.svg)](https://developer.android.com/develop/ui/compose)
[![Mochi Compose](https://img.shields.io/badge/Mochi%20Compose-0.6.6-147A82.svg)](https://github.com/feice11/mochi-compose)
[![License](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

DocBox（文書匣子）是適用於 Android、Windows、ChromeOS 和 Linux 的本機 Markdown 筆記本和電子書閱讀器。支援橫排、直排、Markdown 預覽和本機檔案匯出。

[简体中文](README.zh-CN.md) · [English](README.md) · [Français](README.fr-FR.md)

## 已發布版本與安裝方式

| 平臺 | 下載 | 安裝方式 |
| --- | --- | --- |
| Android 8.0 及以上 | [DocBox 2.4.12 APK](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-2.4.12.apk) | 開啟 APK，按提示選擇「更新」。從 2.4.11 或 2.4.12 測試版升級無需解除安裝。 |
| Windows x64 | [DocBox 桌面版 0.1.15 安裝程式](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-Setup-0.1.15-x64.exe) | 執行一次安裝程式，即可在開始選單搜尋 **DocBox** 或 **文書匣子**。安裝檔已包含本機後端、Java 執行時和 H2 資料庫。 |
| ChromeOS / Linux | [DocBox PWA 2.4.12 (.tar.gz)](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz) | 需要 Bash 和 Node.js 20 及以上版本。安裝命令見下方。 |

[更新說明](https://github.com/yuzlyn/DocBox/releases/tag/v2.4.12) · [SHA-256 檢查碼](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/SHA256SUMS.txt)

Android 建置編號為 272，沿用 2.4.11 的專案偵錯憑證。Windows 使用自簽測試憑證，系統仍可能提示發行者未知。安裝前可用 PowerShell 執行 `Get-FileHash .\DocBox-Setup-0.1.15-x64.exe`，與發行頁的 `SHA256SUMS.txt` 核對。

## 2.4.12 更新內容

- **大型資料夾。** 從書庫新增資料夾時，有持續讀取權限的 MOBI 和 AZW3 會直接連結原檔。先列出各卷，再載入封面。請保留原檔和讀取權限，加入新卷後重新掃描。
- **漫畫閱讀。** 修正含有傳統 MOBI 和 KF8 兩種內容的漫畫無法開啟的問題。單張圖片會依畫面等比例縮放，點左右兩側即可翻頁。
- **載入提示。** 匯入資料夾和開書時會顯示載入動畫，並遵循系統的減少動態效果設定。已匯入的副本可以直接開啟，不必重新匯入。

<p align="center">
  <img src="docs/screenshots/android-online-search.png" width="21%" alt="Android 線上搜尋與下一頁按鈕">
  <img src="docs/screenshots/windows-library.png" width="70%" alt="Windows 書庫的封面檢視">
</p>

## ChromeOS 和 Linux

在 ChromeOS 上先啟用 Linux 開發環境，並將壓縮包複製到「Linux 檔案」。安裝 Node.js LTS 後，在壓縮包所在目錄執行以下命令。

```sh
tar -xzf DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz
./DocBox-PWA-2.4.12-ChromeOS-Linux/install.sh
~/.local/bin/docbox
```

已安裝舊版的使用者可重新執行安裝程式，再重新整理原本的分頁。請透過 `docbox` 啟動本機服務，才能使用線上書源。

若 `PATH` 已包含 `~/.local/bin`，日後輸入 `docbox` 即可啟動。ChromeOS 會開啟 Chrome，Linux 桌面會開啟預設瀏覽器。本機服務使用 `127.0.0.1:4477`。筆記和書籍保存在瀏覽器的網站資料中，請使用相同的瀏覽器設定檔和網址開啟。清除網站資料前請先匯出重要筆記。

編輯區會使用整個可用寬度，直排行號隨折行和捲動對齊。支援下載 Markdown、TXT、DOCX 和 PNG，也可透過列印另存為 PDF。

[使用說明](https://github.com/yuzlyn/DocBox/blob/chromeos-port/chromeos/README.md) · [設定截圖](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-tablet.png) · [格式面板](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-format.png)

## Windows 與平板編輯

在編輯器按滑鼠右鍵或按下 `Shift+F10`，即可插入連結、表格、程式碼區塊、公式和時間戳記，或為選取的文字套用格式。橫排和直排均支援平滑移動的游標，文字會在稿紙格內置中。在 Windows 按 `F11` 可全螢幕閱讀。重新開啟書籍時會回到上次的閱讀位置。「設定 → 關於」會顯示桌面版版本號，點選專案連結可在預設瀏覽器開啟 GitHub。

在 Windows 版開啟「設定 → 支持作者」，選擇微信支付或支付寶即可放大收款碼。

[Windows 前端與建置說明](https://github.com/yuzlyn/DocBox/tree/desktop-port/desktop-frontend)和[本機後端](https://github.com/yuzlyn/DocBox/tree/desktop-port/desktop-backend)位於 `desktop-port` 分支。以下內容介紹 `main` 分支上的 Android 版。

## Android 功能

筆記是放在你自己資料夾裡的 `.md` 檔案，資料夾透過系統的資料夾授權選一次就行。本機資料庫會儲存筆記內容、草稿、標題、標籤和排版設定，無需帳號，不做同步。檢查更新和線上書源均可自行選用。單本匯入的書留在 App 自己的目錄裡，用內建閱讀器開啟，排版與編輯器共用一套，包含直排。它同時註冊了「開啟方式」，別的 App 裡的檔案可以直接送過來。

### 寫作

- **Markdown 編輯與即時預覽。** 支援表格、工作清單、註腳、`==螢光筆==`、`~下標~`、`^上標^`、定義清單與屬性區塊。內建的 WebView 透過 markdown-it 顯示內容，支援程式碼語法上色與 MathJax 公式。
- **內聯 HTML。** `<br>`、`<span style="…">`、`<u>`、`<kbd>`、`<details>` 這類標籤會生效，效果和 VS Code 的 Markdown 預覽一致。script、iframe、事件屬性與 `javascript:` 會被清掉，原始碼檢視始終顯示原始文字。
- **自動儲存。** 停手約 400 毫秒後草稿寫進 Room，約一秒後寫回 `.md` 檔案，切到背景時再儲存一次。編輯中途程式意外關閉，下次開啟會把草稿寫回去。
- **橫排／直排。** 直排是從上到下、從右到左的直書，字距 1.2em、欄距 1.72em 分別設定，並做避頭尾處理，收尾標點不會落在欄頂。一行太長折到下一欄時仍算同一行，不會重複編號。
- **稿紙格子。** 文字下面可以鋪方格或橫線，鋪滿整個書寫區——不會寫到最後一個字就斷掉；格距與匯出圖片用的是同一套，編輯頁和分享出去的圖是同一張紙。直排時每一欄（有字的和空白的）使用相同格距，一欄一欄橫向對得齊。
- **兩種排版。** 可選瀑布流或單欄清單。清單會顯示摘要和日期。兩種排版都會在標題末尾標示原始檔案格式。
- **三種排序方式。** 預設依標題排序，也可依建立或修改日期排列。標題不分大小寫。相同的項目依筆記 ID 排序，順序保持一致。建立日期採用 DocBox 首次找到檔案的時間，重新掃描或儲存檔案時不會改變。
- **撤銷與重做**，游標會跟著滾回可見位置。
- **全螢幕寫作。** 點底欄右側的全螢幕按鈕即可隱藏頂欄。再點一次或按系統返回鍵恢復頂欄。

### 開啟與匯入檔案

- **TXT 與電子書。** 從書庫匯入，或在其他 App 選擇 DocBox 開啟。TXT 支援 UTF-8、GB18030 和帶 BOM 的 UTF-16，可直接分段閱讀，無需轉成 Markdown。
- **PDF。** 使用 Android 內建的 PDF 閱讀功能查看原始版面。舊版從 PDF 匯入的筆記仍可透過有效的原檔連結開啟 PDF。
- **Word。** 直接開啟 `.docx`，修改段落和表格儲存格中的文字，再另存為 `.docx`。目前不支援舊版 `.doc` 或整頁排版編輯。
- **Markdown 與 HTML。** `.md`、`.markdown` 和 HTML 會匯入為筆記。HTML 轉換時會保留標題、清單、連結和程式碼區塊。

### 書庫與閱讀器

- DocBox 不內建書源。在「書庫 → ＋ → 新增書源」貼上 HTTPS 訂閱網址、OPDS 目錄網址或 JSON，也可以從檔案匯入。提交後自動匯入所有可識別的書源，可在「設定 → 書庫 → 管理書源」中管理。開啟「優先搜尋」後，預設選擇的最多 32 個已啟用書源會優先包含該來源。支援多源搜尋、線上閱讀、整本或分冊下載，以及章節和漫畫離線閱讀。參見[書源說明與範例](docs/sources/README.md)。在「管理書源 → 選擇書源 → 登入」核對站點，再點「瀏覽器驗證」。搜尋結果中的「在瀏覽器搜尋」會帶入關鍵字，「開啟首頁」只會開啟網站首頁。瀏覽器與 DocBox 各自登入。
- 首頁書架可存放 TXT、EPUB、MOBI、AZW3 和 FB2 書籍，每本書都會分別記錄閱讀進度。
- **PDF 漫畫。** 在「書庫 → ＋ → 新增資料夾」選取一個系列。書庫取得長期授權後會直接讀取資料夾裡的 PDF，請保留原檔和授權。點開卡片即可按卷號瀏覽，點上方的重新掃描按鈕可補入新卷。閱讀時點畫面中央，從「排版」切換翻頁、上下捲動或左右捲動，也能設定由右往左翻頁。每卷會分別記住頁碼與設定。在「設定 → 書庫 → 閱讀預設」可分別設定 PDF 和電子書的翻頁方式與頁邊留白。看日漫可選「翻頁」、開啟「由右往左翻頁」，再將留白調到 0。單卷調過的項目會保留。
- **返回書庫。** 從閱讀器回到清單或封面檢視時，書庫會保留原本的捲動位置。
- 內建閱讀器支援橫排／直排、翻頁或捲動，字號、行距、留白都可調，紙色跟著 Monet 走。
- 匯入的字型和筆記背景在閱讀器裡同樣可用。
- **每本書的排版設定。** 橫排和直排各自記住字型、字號、行距、留白、配色與翻頁方式。調整一本書不會改動其他書。
- **離線查詞。** 長按選取英文單字，點「查詞」並切到「英漢」。首次查詢時會自動載入新版詞庫，保留自行匯入的辭書。部分詞條附有中文解釋或例句。
- **離線英漢詞典。** 內建 405,538 個詞條。查 `bank` 可看到「銀行」和「河岸」的中文解釋與雙語例句。部分詞條還會列出原形，例如 `ran` 對應 `run`。
- **長按多選。** 按住一本書進入選擇，頂欄變成「已選 N 項」，可分享或刪除。分享直接送原檔，不轉檔、不留暫存副本，一次可以送多本。刪除一律走多選，所以按下卡片時高度不會跳。
- 書庫支援瀑布流與清單兩種排版。隱藏封面後，重新開啟會恢復上次選擇的封面樣式。

### 分享與匯出

- 可匯出 Markdown 和純文字。要繼續編輯並保留書寫方向、作文格或分隔線，可選擇 Word（`.docx`）。不同辦公軟體顯示的間距可能有差異。
- PDF 與 PNG 跟著筆記的方向走：直排筆記匯出就是直排，有輔助線時格子與編輯器同一套。
- PNG 可以帶一張個人名片。橫排是左邊圓形頭像、右邊暱稱、電子郵件、GitHub 三行，兩邊共用同一條水平中線；直排是頭像在上、三欄資料在下。名片放正文前面還是後面、要不要頭像、哪幾項要印，都在分享面板裡逐項開關，選過一次就記住。直排長文會一直往左延伸，不會被截斷。
- Markdown 與純文字匯出時名片是三行文字，PDF 只印文字、不帶頭像。

### 閱讀統計

- 閱讀時長、讀過的書、編輯過的檔案，全部在本機算。
- 一整年的格子熱力圖，下面是書與檔案的排行榜。
- 統計頁頂部用你的暱稱和頭像打招呼。每一項都能在設定裡單獨關掉，整個關掉之後不再寫入任何記錄。

### 外觀

- Mochi Compose：可用 Monet 從桌布取色、指定種子色，或選擇 Catppuccin（Latte、Frappé、Macchiato、Mocha），另可設定深色模式和卡片形狀。
- 可以匯入自己的 `.ttf` / `.otf`，編輯器和閱讀器分別指定預設字型。匯入的字型可以刪掉。
- 筆記背景：走 Monet、純色，或自己的圖片（可以匯入多張）。圖片上的字可指定深色或淺色。
- 四種語言：繁體中文、简体中文、English、Français。可隨時手動切換，也可以選「跟隨系統語言」讓介面跟著裝置走。所有頁面都已翻譯，包括錯誤提示。
- 「說明」會依照應用程式的語言顯示離線版 README。點選文章頂端的語言連結可切換譯文，不會更改介面語言。
- 橫向視窗寬度達 840 dp 時，左側會顯示 256 dp 的固定側欄，右側用於切換頁面。側欄提供筆記、書庫、統計、搜尋、排序和個人名片等入口。手機或直向視窗使用頂部工具列和側邊選單。瀑布流會依寬度調整欄數，清單在空間足夠時會分成兩欄。
- 開啟筆記時，側欄和網格會留在原位。手機上會從點選的卡片展開，平板上則從右側滑入編輯器。
- 筆記和書庫的首屏卡片同時淡入，捲動時直接顯示新內容。更改排序後回到第一行。
- 開啟系統的減少動態效果選項後，按下設定項時行的位置和大小保持不變，游標即時移動並停止閃爍。
- 桌面圖示屬於主題的一部分：六個字形配目前配色，可在設定裡換。開屏用的是同一顆圖示，底色跟隨亮暗與目前配色，不會閃錯色。

## 建置

需要 JDK 17 以上，以及裝有 platform 37 和對應 build tools 的 Android SDK。

```bash
git clone https://github.com/yuzlyn/DocBox.git
cd DocBox
./gradlew assembleDebug
```

執行 `./gradlew check --continue` 檢查格式、Android Lint 和單元測試。`./gradlew spotlessApply` 可自動排版 Kotlin 和 Java。修改預覽引擎時，在 `preview-engine` 執行 `npm ci` 和 `npm test`。Windows 前端及 ChromeOS 也可在各自目錄執行 `npm run lint` 檢查程式碼，用 `npm run format:fix` 自動排版。

`./gradlew connectedDebugAndroidTest` 跑儀器測試，其中一組會把 PNG／PDF 匯出樣張寫進 App 的外部檔案目錄，方便逐張看。

`./gradlew assembleRelease` 產生的 APK 會使用 `app/build.gradle.kts` 指定的偵錯金鑰簽署。自行發布前請改用自己的金鑰。

## 使用技術

| 分類 | 使用 |
|---|---|
| 語言 | [Kotlin](https://kotlinlang.org) 2.2.10 |
| 介面 | [Jetpack Compose](https://developer.android.com/develop/ui/compose)（BOM 2026.02.01）+ [Mochi Compose](https://github.com/feice11/mochi-compose) 0.6.6 |
| 導航 | MochiNavigator + MochiNavHost |
| 架構 | MVVM，`ViewModel` + `StateFlow` |
| Markdown 渲染 | [markdown-it](https://github.com/markdown-it/markdown-it) 14 + [highlight.js](https://highlightjs.org) + [MathJax](https://www.mathjax.org)，打包進 WebView 預覽引擎 |
| 檔案訪問 | [Storage Access Framework](https://developer.android.com/guide/topics/providers/document-provider)（DocumentFile）1.0.1 |
| 本機資料 | [Room](https://developer.android.com/training/data-storage/room) 2.8.5、[DataStore](https://developer.android.com/topic/libraries/architecture/datastore) 1.1.7 |
| PDF 取文 | [PDFBox-Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0 |
| PDF 檢視 | [Android PdfRenderer](https://developer.android.com/reference/android/graphics/pdf/PdfRenderer) |
| Word 編輯 | [Apache POI for Android](https://github.com/centic9/poi-on-android/releases/tag/5.2.5-4) 5.2.5-4 |
| 配色 | [material-kolor](https://github.com/jordond/materialkolor) 4.1.1 |
| 建置 | Gradle 9.4.1、AGP 9.2.1、KSP 2.3.16、version catalog |

## 目錄結構

```
app/src/main/java/com/yuzlyn/mdeditor/
├── MainActivity.kt              # 入口、MochiNavigator 返回堆疊、轉場
├── data/
│   ├── local/                   # Room 資料庫、DAO、實體、遷移
│   ├── repository/              # 筆記倉庫與合併規則
│   ├── settings/                # DataStore 支撐的 AppSettings
│   ├── preview/                 # 預覽調色與顯示設定
│   ├── profile/                 # 匯出名片用的作者資料
│   ├── book/                    # EPUB／MOBI／FB2 解析與閱讀狀態
│   ├── importer/                # DOCX、PDF、HTML 讀取
│   ├── export/                  # DOCX 寫入、PDF／PNG 渲染、名片
│   ├── fonts/                   # 使用者字型匯入
│   ├── backgrounds/             # 筆記背景
│   └── stats/                   # 閱讀與編輯統計
├── ui/
│   ├── component/               # 直排正文編輯器、字格、稿紙
│   ├── i18n/                    # 四語字串與說明頁內容
│   ├── navigation/              # 導覽目的地
│   ├── screen/                  # 編輯頁、書房、設定、作者、說明
│   ├── reader/                  # 書籍閱讀器
│   ├── stats/                   # 統計頁與統計設定
│   ├── theme/                   # 色彩、字型、間距、啟動圖示
│   └── viewmodel/               # 各頁面狀態

app/src/test/                    # JVM 測試（解析、排版、匯出、統計）
app/src/androidTest/             # 儀器測試與匯出渲染
preview-engine/                  # WebView 預覽引擎原始碼
icon-samples/                    # 啟動圖示生成指令碼與樣例
tools/                           # 輔助指令碼（生成測試書籍）
```

## 資料與隱私

- 筆記正文是你選的那個資料夾裡的 `.md` 檔案，解除安裝 App 不會刪掉它們。
- 標題、標籤、排版、草稿、統計和單本匯入的書存在 App 私有目錄。
- 手動檢查更新時向 GitHub 請求最新版本號。選用線上書源後，網址匯入、更新訂閱、搜尋、封面、閱讀與下載會聯網。使用書源登入前請核對顯示的 HTTPS 站點，登入狀態僅保留在記憶體中。輸入時只查本機，提交線上搜尋或檢查書源時可能向選定站點傳送關鍵詞。

## 授權

DocBox 是自由軟體：你可以依據自由軟體基金會發布的 GNU 通用公共授權條款第 3 版，或（由你選擇）任何更新版本，重新分發和/或修改它。

DocBox 分發時希望它有用，但不提供任何擔保；甚至不提供適銷性或特定用途適用性的默示擔保。詳情見 [GNU 通用公共授權條款](LICENSE)。

Copyright (C) 2025 Yuzlyn。

第三方字型、詞典、打包的 JavaScript 與範例檔案仍適用各自的授權條款，見 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。完整條文在 [licenses/](licenses/)。

---

<p align="center">
  <sub>作者 <a href="https://github.com/yuzlyn">Yuzlyn</a></sub>
</p>
