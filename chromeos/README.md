# DocBox for ChromeOS and Linux

在 Chromebook 的 Linux 終端執行 `docbox`，透過 Garcon 開啟 [文書匣子](http://127.0.0.1:4477/)。一般 Linux 桌面會開啟預設瀏覽器，建議使用 Chrome 或 Chromium。如果 Chrome 已開啟舊版，請重新整理。可由 Chrome 網址列安裝為應用程式。

## 2.4.12 更新內容

- **大型資料夾。** 從書庫新增資料夾時，有持續讀取權限的 MOBI 和 AZW3 會直接連結原檔。先列出各卷，再載入封面。請保留原檔和讀取權限，加入新卷後重新掃描。
- **漫畫閱讀。** 修正含有傳統 MOBI 和 KF8 兩種內容的漫畫無法開啟的問題。單張圖片會依畫面等比例縮放，點左右兩側即可翻頁。
- **載入提示。** 匯入資料夾和開書時會顯示載入動畫，並遵循系統的減少動態效果設定。已匯入的副本可以直接開啟，不必重新匯入。

MOBI 和 KF8 由 foliate-js 讀取，使用 fflate 解壓縮。請保留瀏覽器的網站資料，重開後如有提示，請再次允許讀取資料夾。瀏覽器無法保留資料夾權限時，匯入會儲存副本。 解除資料夾連結會移除該資料夾的 MOBI 和 AZW3 連結，原檔與已匯入的副本都會保留。

在「設定 → 書庫 → 閱讀預設」分別設定 PDF 和電子書。要看日漫，請在「PDF 漫畫」開啟「由右向左翻頁」，並按需要將留白設為 0。閱讀時在排版面板按「跟隨閱讀預設」可清除單本調整。

PDF 閱讀使用 [Mozilla PDF.js](https://github.com/mozilla/pdf.js) 6.5.438（Apache-2.0）。兩個網頁前端的 `src/pdf` 共用同一份翻頁、載入、進度和單本偏好程式碼。修改後請比對兩個分支的目錄，並執行 `npm test`。

## 書源與離線閱讀

ChromeOS 和 Linux 需透過 `docbox` 本機服務開啟，使用啟動時顯示的網址。純靜態網站與 Vite 預覽無法連線書源。DocBox 不內建書源。從「書庫 → 新增書源」貼上 HTTPS 規則網址、OPDS 目錄或 JSON，也可直接選檔。可在[獨立書源倉庫](https://github.com/yuzlyn/book-source)選擇規則，或貼上 `https://raw.githubusercontent.com/yuzlyn/book-source/main/all.json`。支援 CSS、簡單 JSON 路徑和 RE2 取代，含 JS 的規則會略過，不支援 XPath。

在「設定 → 管理書源」選擇書源，開啟「優先搜尋」。每次預設查詢先選取已啟用的優先書源，再從其他已啟用的書源補足 32 個。最多可標記 32 個優先書源。停用後會保留標記並停止查詢，更新訂閱也會保留這兩項設定。搜尋時仍可在「選擇書源」手動調整本次範圍。

輸入文字時只在本機比對。提交線上搜尋才會向所選的書源傳送關鍵字。可下載支援的電子書檔案，或將小說章節和漫畫圖片儲存至本機離線閱讀。管理頁的「檢查書源」可測試實際搜尋。登入前請核對站點，登入狀態僅存於記憶體。更新規則、停用或重新啟動後需重新登入。若出現「網站要求瀏覽器驗證」，代表站方仍在要求驗證，登入成功也可能無法取得搜尋結果。

執行 `npm run build` 後，以 `node source-test.mjs` 在 Playwright Chromium 驗證 40 個模擬來源的優先順序、停用、更新、手動選取及離線閱讀。

## 安裝發布版

下載 [DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz)。執行 `sha256sum DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz`，與 [SHA256SUMS.txt](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/SHA256SUMS.txt) 核對。需要 Bash 和 Node.js 20 以上，建議使用 Node.js LTS。ChromeOS 請先啟用 Linux 開發環境，將壓縮檔複製到「Linux 檔案」。在檔案所在目錄執行下列指令。

```sh
tar -xzf DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz
./DocBox-PWA-2.4.12-ChromeOS-Linux/install.sh
~/.local/bin/docbox
```

若 `~/.local/bin` 在 PATH 中，之後直接輸入 `docbox` 即可。發布版已建置完成，不需要 npm 或 Android SDK。更新時解壓新版並再次執行安裝程式，重新整理原本的分頁。

## 從原始碼安裝

在 `chromeos-port` 分支的專案根目錄執行下列指令。建置需要 Node.js 22.13 以上和 npm，本次建置使用 Node.js 24。

```sh
./chromeos/install.sh
docbox
```

安裝程式將網頁、CLI 和 Android 詞典複製到 `~/.local/share/docbox-chromeos/release.*`，保留舊啟動器及服務檔為 `*.previous`。更新時重跑安裝程式即可。已安裝版可獨立於 Git 分支運作。系統支援 systemd 時，會安裝或重啟使用者服務 `docbox-pwa.service`。可執行 `docbox status` 檢查。

## 本機資料

- 筆記和書籍存在 Chrome 目前使用者的 IndexedDB，偏好設定存在 localStorage。沿用舊 PWA 的網址和資料結構。換 Chrome 使用者、換埠或改用 localhost 都會看到另一份資料。清除網站資料前請先匯出。
- 編輯器右下角的「⋮」可下載 Markdown、TXT、DOCX、PNG。PDF 使用 Chrome 列印對話框的「另存為 PDF」。DOCX 輸出以段落和標題為主。設定中的資料夾選項可批次匯出 Markdown。資料夾需要 Chrome 授權，編輯時自動存入瀏覽器。
- 用首頁「＋」匯入 Markdown、文字、HTML、DOCX 或 PDF。PDF 讀取文字層並保留原檔，不做 OCR。用書庫「＋」匯入 PDF 漫畫、EPUB、FB2、MOBI、AZW3 和文字書籍。只支援無加密書籍。
- 首次載入後服務工作者會快取網頁。詞典按查詢語言從 Linux 服務取得並快取。輸入法組字期間及正文超過十萬個 UTF-16 單位時會使用原生游標。
- Chrome 版使用瀏覽器動畫與檔案選擇器。系統桌布取色、Android「開啟方式」及原生選字放大鏡不適用。

## 測試

```sh
cd chromeos
npm ci
npx playwright install chromium
npm test
```

`npm test` 包含格式、TypeScript、CSS、建置、資料解析與瀏覽器測試。單獨執行 `npm run lint` 可查看靜態檢查結果，`npm run format:fix` 可自動排版。

測試會建立隔離瀏覽器和臨時本機連接埠，使用專案內的 Android 測試書籍，不會載入日常使用的 Chrome 設定檔。

## Android 版面與互動驗證

視窗寬度至少 840 像素且高度至少 480 像素時，顯示 256 像素的側欄。縮小視窗後，點選筆記會從原卡片展開，返回時會復原清單位置。開啟系統「減少動態效果」後，設定列只變色，卡片直接切換頁面。

共用元件位於 `src/ui/components.tsx`，版面與動效位於 `src/styles/mochi.css` 和 `src/ui/navigation.ts`。圖示使用 Ionicons，Roboto 字型隨應用程式安裝。ChromeOS 的鍵盤、輸入法和下載視窗沿用系統介面。

在 `chromeos` 目錄完成建置後，執行 `DOCBOX_SCREENSHOTS=/tmp/docbox-ui npm test` 可重建測試截圖。下列截圖由 Chromium 使用測試資料產生。

[寬窗設定](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-tablet.png) · [按住設定列](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-press.png) · [深色與減少動效](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-dark-reduced.png) · [格式面板](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-format.png)

## 編輯器

編輯區會用滿可用寬度。工具列的全螢幕按鈕會要求 Chrome 隱藏瀏覽器介面，按 Esc 或再按一次按鈕即可退出。若瀏覽器拒絕要求，仍會收起側欄和頂欄。

直排行號移植自 [desktop-port 的 Editor](https://github.com/yuzlyn/DocBox/blob/desktop-port/desktop-frontend/src/Editor.tsx) 和[排版樣式](https://github.com/yuzlyn/DocBox/blob/desktop-port/desktop-frontend/src/layout.css)。每個段落只在第一欄編號，換行時保留續欄空位。全螢幕沿用 [useWindowFullScreen](https://github.com/yuzlyn/DocBox/blob/desktop-port/desktop-frontend/src/useWindowFullScreen.ts) 的瀏覽器處理方式。底部面板參考 [Vaul 的位移曲線](https://github.com/emilkowalski/vaul/blob/main/src/style.css)，外層禁止捲動以免開啟時焦點造成反向位移。
