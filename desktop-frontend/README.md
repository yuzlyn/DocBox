# DocBox 桌面前端

Electron、React、TypeScript 和 Fluent UI 圖示。`components/ui/` 透過 shadcn 安裝 [Cult UI](https://www.cult-ui.com/docs/components) 的 Halo Card（含按鈕）、Input、Select、Base Select 和 Switch，使用 Tailwind CSS v4 和 Motion。設定 → 外觀與偏好可跟隨 Windows 深淺色及強調色，或選 Catppuccin Latte、Frappé、Macchiato、Mocha 及 14 種強調色。僅保留短暫淡入與色彩過渡，尊重系統減少動態效果偏好。

## Windows x64 安裝版

在筆記正文按右鍵或 Shift + F10 可快捷插入表格、連結、圖片、程式碼區塊、公式、分隔線、摺疊區塊及日期時間。先選取文字再套用格式；標題與清單依整行處理。Esc 先收起選單。橫排與直排都有平滑文字游標，使用輸入法組字或系統偏好減少動態效果時改用原生游標。

作文格使用 20px 方格、28px 行距。`public/docbox-grid.woff2` 為 Noto Sans TC Regular 的子集，將 ASCII 對應到全形字形，並依英數字形的外框調整橫排與直排的置中位置。僅用於顯示，不會轉換儲存或複製的文字。授權見 `public/docbox-grid-OFL.txt`。

編輯器頂欄可修改標題。底欄的直排按鈕切換單篇方向，旁邊的「本篇排版」可切換稿紙、底色和字體，選「跟隨設定」恢復預設。「設定 → 寫作預設」套用到沒有個別設定的筆記。右下角的「專注寫作」進入全螢幕，隱藏頂欄及 Windows 任務欄，保留底欄工具。再按一次或按 Esc 退出。Markdown 預覽支援腳註、定義列表、螢光筆、上下標、程式碼高亮及 KaTeX 公式。PDF 和 PNG 沿用書寫方向。

點選側欄底部的「本機使用者」或目前暱稱開啟個人資料頁。編輯頭像、暱稱、電子郵件或 GitHub 後按「儲存資料」。清空暱稱後側欄恢復顯示「本機使用者」。

閱讀設定提供分頁與連續捲動。分頁時可用 Page Up / Page Down、方向鍵、滑鼠滾輪或點頁面兩側翻頁；直排向左是下一頁。選取文字後按查詢圖示，可用內建詞典離線查詞。

安裝版將 DocBox 加到 Windows 的「開啟方式」候選項目，不取代原有預設。電子書會複製到書庫，其他支援格式會匯入為筆記；有筆記正在編輯時，返回筆記列表後才處理。書庫可多選後匯出原始檔案。

Windows 打包會從本機 Git 物件 `1b4912e9bda27579422474bd0c9f921cc5d7bfa2` 取得手機版的六本詞典、繁簡對照與授權文件。淺層複製若缺少該版，先執行 `git fetch origin 1b4912e9bda27579422474bd0c9f921cc5d7bfa2`。使用者安裝或查詞不需 Git 或網路。

從 [GitHub Releases](https://github.com/yuzlyn/DocBox/releases) 下載 `DocBox-Setup-0.1.1-x64.exe`。執行一次安裝程式即可在開始功能表搜尋 `DocBox` 或 `文書匣子`。僅下載不會註冊捷徑。此測試版使用自簽憑證，Windows 仍可能提示發行者不明。可用 `Get-FileHash .\DocBox-Setup-0.1.1-x64.exe` 與發布頁的 SHA-256 核對。

設定頁最下方的「關於」顯示 Windows 版本，點選專案連結會在預設瀏覽器開啟 [DocBox](https://github.com/yuzlyn/DocBox)。

安裝包包含 Electron、Kotlin 後端、Temurin 21 JRE 和 H2。程式會啟動專用的本機服務並在退出時關閉，不需使用者另裝 Java 或 MySQL。資料庫位於 `%LOCALAPPDATA%\DocBox\docbox.mv.db`，筆記預設在 `%USERPROFILE%\Documents\DocBox`。舊版示例空間及 MySQL 的資料不會自動遷移。已有 MySQL 設定時仍會沿用明確指定的 `DOCBOX_DB_URL` 或 `db.url`。

建置需要 Node.js 24 及 JDK 21。在本目錄執行 `npm ci`、`npm run package:win`。首次需連網下載 Gradle、相依套件、經 SHA-256 驗證的 Windows JRE、Electron 和 NSIS。建議在 Windows 建置；Linux 交叉打包需要 Wine。Windows 打包後可用 `npm run test:win` 在隔離目錄驗證自動啟動、寫入、退出與重開。

## 在 Windows 啟動開發版

建議使用 Node.js 24 和 Windows PowerShell。在 Windows 本機磁碟上的專案根目錄執行以下命令。Windows 和 WSL 的原生相依套件不同，請各自執行 `npm ci`，避免共用 `node_modules`。

```powershell
cd desktop-frontend
npm ci
npm start
```

第一次啟動需連網下載 Electron 執行檔。之後可直接執行 `npm start`。前端啟動時先檢查 `http://127.0.0.1:8765/api/health`。

- **離線示例**　連不上服務時會載入獨立的示例筆記。可以建立、搜尋、編輯、收藏、刪除和匯出 Markdown、PDF、PNG。變更保留在目前 Electron 使用者的本機儲存空間，不會同步到 MySQL。
- **本機服務**　依照 [後端說明](../desktop-backend/README.md) 準備 MySQL 和 JDK，啟動後端。在左下角「離線示例」選「重新連線」。筆記和書籍的檔案路徑由後端處理，前後端應在同一台 Windows 電腦、同一個檔案系統執行。收藏狀態依筆記根目錄保存在本機。
- **瀏覽器開發**　執行 `npm run dev`。瀏覽器預覽需手動輸入後端可讀的完整匯入路徑。系統檔案選擇器、本機圖片和自訂字體請在 Electron 中驗證。

## 快捷鍵

| 按鍵 | 功能 |
| --- | --- |
| Ctrl + K | 搜尋筆記 |
| Ctrl + N | 在筆記頁新增筆記 |
| Ctrl + B / Ctrl + I | 在 Markdown 本文切換粗體或斜體標記 |
| Ctrl + S | 立即儲存 |
| Esc | 清除搜尋、關閉對話框或儲存後返回筆記列表 |

## 聯調驗收

1. 確認左下角顯示「已連線」，檢查服務版本和筆記目錄。
2. 新增帶中文、空格及特殊字元的筆記，輸入自訂筆記本。編輯後等待「已儲存」，返回並重開。切換分欄預覽、插入圖片、搜尋正文和切換排序。僅用測試筆記驗證刪除與重新掃描。
3. 匯入 DOCX、PDF、Markdown、TXT 或 HTML。Markdown、TXT、DOCX 由後端匯出，PDF、PNG 由桌面程式渲染並選擇儲存位置。設定頁可控制匯出名片的文字欄位。
4. 匯入電子書，切換章節並捲動，返回書庫再開啟，核對閱讀位置。匯入詞庫前先選擇語言方向，StarDict 需要一併選取同組檔案。
5. 在統計頁核對閱讀時間和筆記開啟、儲存次數。在設定頁更改主題、字體、背景，另從側欄開啟個人資料頁修改暱稱，重開確認。

筆記在停止輸入約 650 毫秒後排隊寫入草稿與正式內容。儲存失敗時會保留編輯畫面，可恢復連線後按 Ctrl + S 重試。

## 自動化測試

```powershell
npm run build
npx playwright install chromium
npm test
npm run test:electron
```

Playwright 測試使用隔離的示例資料和模擬 REST 回應，涵蓋窄視窗、主題、縮放比例、搜尋、筆記儲存失敗重試、草稿恢復、閱讀進度、查詞和統計。Electron 測試使用暫存資料夾，驗證 PDF 和 PNG 檔案格式。

## 桌面圖示

標題列使用 [docbox.svg](public/docbox.svg)。篆書「匣」沿用移動端 `main` 分支的 `app/src/main/res/drawable/ic_launcher_foreground.xml` 原始向量輪廓。Windows 視窗和瀏覽器分頁使用多尺寸 [docbox.ico](public/docbox.ico)，其他平台的 Electron 視窗使用 [docbox.png](public/docbox.png)。

修改 SVG 後，在前端目錄執行 `npx playwright install chromium` 和 `npm run icons`，重新產生 PNG 及 ICO，然後重新啟動桌面程式。
