# DocBox for ChromeOS

在 Chromebook 的 Linux 終端執行 `docbox`，透過 Garcon 開啟 [文書匣子](http://127.0.0.1:4477/)。如果 Chrome 已開啟舊版，請重新整理。可由 Chrome 網址列安裝為應用程式。

## 安裝和更新

在 `chromeos-port` 分支的專案根目錄執行下列指令。建置需要 Node.js 22.13 以上和 npm，本機驗證使用 Node.js 26。

```sh
./chromeos/install.sh
docbox
```

安裝程式將網頁、CLI 和 Android 詞典複製到 `~/.local/share/docbox-chromeos/release.*`，保留舊啟動器及服務檔為 `*.previous`。更新時重跑安裝程式即可。已安裝版可獨立於 Git 分支運作。系統支援 systemd 時，會安裝或重啟使用者服務 `docbox-pwa.service`。可執行 `docbox status` 檢查。

## 本機資料

- 筆記和書籍存在 Chrome 目前使用者的 IndexedDB，偏好設定存在 localStorage。沿用舊 PWA 的網址和資料結構。換 Chrome 使用者、換埠或改用 localhost 都會看到另一份資料。清除網站資料前請先匯出。
- 編輯器右下角的「⋮」可下載 Markdown、TXT、DOCX、PNG。PDF 使用 Chrome 列印對話框的「另存為 PDF」。DOCX 輸出以段落和標題為主。設定中的資料夾選項可批次匯出 Markdown。資料夾需要 Chrome 授權，編輯時自動存入瀏覽器。
- 用首頁「＋」匯入 Markdown、文字、HTML、DOCX 或 PDF。PDF 讀取文字層並保留原檔，不做 OCR。用書庫「＋」匯入 EPUB、FB2、MOBI、AZW3 和文字書籍。只支援無加密書籍。
- 首次載入後服務工作者會快取網頁。詞典按查詢語言從 Linux 服務取得並快取。輸入法組字期間及正文超過十萬個 UTF-16 單位時會使用原生游標。
- Chrome 版使用瀏覽器動畫與檔案選擇器。系統桌布取色、Android「開啟方式」及原生選字放大鏡不適用。

## 測試

```sh
cd chromeos
npm ci
npm run build
npx playwright install chromium
npm test
```

測試會建立隔離瀏覽器和臨時本機連接埠，使用專案內的 Android 測試書籍，不會載入日常使用的 Chrome 設定檔。
