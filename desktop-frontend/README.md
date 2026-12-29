# DocBox 桌面前端

Electron、React、TypeScript 和 Fluent UI 圖示。`components/ui/` 透過 shadcn 安裝 [Cult UI](https://www.cult-ui.com/docs/components) 的 Halo Card（含按鈕）、Input、Select、Base Select、Switch 和 Progress，使用 Tailwind CSS v4 和 Motion。在「設定 → 外觀」可跟隨 Windows 深淺色及強調色，或選 Catppuccin Latte、Frappé、Macchiato、Mocha 及 14 種強調色。動畫尊重系統減少動態效果偏好。

## 0.1.15 更新內容

- **大型資料夾。** 從書庫新增資料夾時，有持續讀取權限的 MOBI 和 AZW3 會直接連結原檔。先列出各卷，再載入封面。請保留原檔和讀取權限，加入新卷後重新掃描。
- **漫畫閱讀。** 修正含有傳統 MOBI 和 KF8 兩種內容的漫畫無法開啟的問題。單張圖片會依畫面等比例縮放，點左右兩側即可翻頁。
- **載入提示。** 匯入資料夾和開書時會顯示載入動畫，並遵循系統的減少動態效果設定。已匯入的副本可以直接開啟，不必重新匯入。

Windows 後端與 Android 共用 MOBI、KF8 解析程式。也可在檔案總管選擇「開啟方式」直接開書。 解除資料夾連結會移除該資料夾的 MOBI 和 AZW3 連結，原檔與已匯入的副本都會保留。

在「設定 → 閱讀設定」分別設定 PDF 和電子書。要看日漫，請在「PDF 漫畫」開啟「由右向左翻頁」，並按需要將留白設為 0。閱讀時在排版面板按「跟隨閱讀預設」可清除單本調整。

PDF 閱讀使用 [Mozilla PDF.js](https://github.com/mozilla/pdf.js) 6.5.438（Apache-2.0）。兩個網頁前端的 `src/pdf` 共用同一份翻頁、載入、進度和單本偏好程式碼。修改後請比對兩個分支的目錄，並執行 `npm test`。

## 書源與離線閱讀

Windows 需使用包含本機後端的安裝版，書籍檔案會匯入原本的書庫。DocBox 不內建書源。從「書庫 → 新增書源」貼上 HTTPS 規則網址、OPDS 目錄或 JSON，也可直接選檔。可在[獨立書源倉庫](https://github.com/yuzlyn/book-source)選擇規則，或貼上 `https://raw.githubusercontent.com/yuzlyn/book-source/main/all.json`。支援 CSS、簡單 JSON 路徑和 RE2 取代，含 JS 的規則會略過，不支援 XPath。

在「設定 → 管理書源」選擇書源，開啟「優先搜尋」。每次預設查詢先選取已啟用的優先書源，再從其他已啟用的書源補足 32 個。最多可標記 32 個優先書源。停用後會保留標記並停止查詢，更新訂閱也會保留這兩項設定。搜尋時仍可在「選擇書源」手動調整本次範圍。

輸入文字時只在本機比對。提交線上搜尋才會向所選的書源傳送關鍵字。可下載支援的電子書檔案，或將小說章節和漫畫圖片儲存至本機離線閱讀。管理頁的「檢查書源」可測試實際搜尋。登入前請核對站點，登入狀態僅存於記憶體。更新規則、停用或重新啟動後需重新登入。若出現「網站要求瀏覽器驗證」，代表站方仍在要求驗證，登入成功也可能無法取得搜尋結果。

執行 `npm run build` 後，以 `node source-test.mjs` 在 Playwright Chromium 驗證 40 個模擬來源的優先順序、停用、更新、手動選取及離線閱讀。

## Windows 0.1.15 x64 安裝版

下載 [DocBox-Setup-0.1.15-x64.exe](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-Setup-0.1.15-x64.exe)，執行後可在開始功能表搜尋 `DocBox` 或 `文書匣子`。安裝程式使用自簽測試憑證，Windows 可能提示發行者不明。安裝前請用 `Get-FileHash .\DocBox-Setup-0.1.15-x64.exe` 與 [SHA256SUMS.txt](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/SHA256SUMS.txt) 核對。

在「設定 → 遊標」選擇細線、底線、實心方塊或空心方塊。可單獨開關閃爍，並將平滑移動設為即時、60、90 或 150 毫秒。開啟系統的減少動態效果選項後，遊標會即時移動並停止閃爍。

書庫清單每本書只顯示一次書名。搜尋和目錄用底色區分區塊。從「設定 → 支持作者」可選擇微信支付或支付寶，點選付款碼即可放大。

設定首頁分為「外觀」、「編輯」、「閱讀」和「一般」。點選項目進入獨立頁，選取後自動儲存。點左上角的返回鍵、按 Esc 或 Alt + ← 可回到上一層。

「設定 → 管理書源」與「設定 → 詞庫管理」沿用書庫和詞典的管理頁。從閱讀器的查詞結果進入詞庫管理時，返回會接續原有的查詞結果。

在筆記正文按右鍵或 Shift + F10 可快捷插入表格、連結、圖片、程式碼區塊、公式、分隔線、摺疊區塊及日期時間。先選取文字再套用格式；標題與清單依整行處理。Esc 先收起選單。橫排與直排都支援自訂遊標，輸入法組字期間改用原生遊標。

作文格使用 20px 方格、28px 行距。`public/docbox-grid.woff2` 為 Noto Sans TC Regular 的子集，將 ASCII 對應到全形字形，並依英數字形的外框調整橫排與直排的置中位置。僅用於顯示，不會轉換儲存或複製的文字。授權見 `public/docbox-grid-OFL.txt`。

在頂欄修改標題，在底欄開啟「本篇排版」切換橫排、直排、稿紙、底色和字體。面板覆蓋在正文上方，不改變編輯區大小。點正文或按 Esc 收起面板。選「跟隨設定」會沿用「設定 → 寫作預設」。右下角的「專注寫作」進入全螢幕，隱藏頂欄及 Windows 工作列，保留底欄工具。再按一次或按 Esc 退出。

Markdown 預覽支援腳註、定義列表、螢光筆、上下標、程式碼高亮及 KaTeX 公式。PDF 和 PNG 適合保留固定版面；DOCX 可保留書寫方向、作文格與分隔線並繼續編輯，間距可能因文書軟體而異。

點選側欄底部的「本機使用者」或目前暱稱開啟個人資料頁。編輯頭像、暱稱、電子郵件或 GitHub 後按「儲存資料」。清空暱稱後側欄恢復顯示「本機使用者」。

在「閱讀設定」切換方向、字級、分頁或連續捲動。分頁時可用 Page Up / Page Down、方向鍵、滑鼠滾輪或點頁面兩側翻頁；直排向左是下一頁。按 F11 切換全螢幕，滑鼠移到畫面上下邊緣可叫出工具列。選取文字後按查詢圖示，可用內建詞典離線查詞。

底欄顯示章節、本章頁碼、章內百分比與全書估算進度。細進度條在翻頁或捲動時出現，表示章內位置。頁碼依視窗大小及排版計算，並非紙本頁碼。重新開書會先定位再顯示正文；分頁數或捲動範圍改變時，會依章內相對位置還原。

安裝版將 DocBox 加到 Windows 的「開啟方式」候選項目，不取代原有預設。電子書會複製到書庫，其他支援格式會匯入為筆記；有筆記正在編輯時，返回筆記列表後才處理。書庫可多選後匯出原始檔案。

Windows 打包會從本機 Git 物件 `1b4912e9bda27579422474bd0c9f921cc5d7bfa2` 取得手機版的六本詞典、繁簡對照與授權文件。淺層複製若缺少該版，先執行 `git fetch origin 1b4912e9bda27579422474bd0c9f921cc5d7bfa2`。使用者安裝或查詞不需 Git 或網路。

「設定 → 關於」顯示 Windows 版的版本號，點選專案連結會在預設瀏覽器開啟 [DocBox](https://github.com/yuzlyn/DocBox)。

安裝包包含 Electron、Kotlin 後端、Temurin 21 JRE 和 H2。程式會啟動專用的本機服務並在退出時關閉，不需使用者另裝 Java 或 MySQL。資料庫位於 `%LOCALAPPDATA%\DocBox\docbox.mv.db`，筆記預設在 `%USERPROFILE%\Documents\DocBox`。舊版示例空間及 MySQL 的資料不會自動遷移。已有 MySQL 設定時仍會沿用明確指定的 `DOCBOX_DB_URL` 或 `db.url`。

建置需要 Node.js 24 及 JDK 21。在本目錄執行 `npm ci`、`npm run package:win`。首次需連網下載 Gradle、相依套件、經 SHA-256 驗證的 Windows JRE、Electron 和 NSIS。建議在 Windows 建置；Linux 交叉打包需要 Wine。Windows 打包後可用 `npm run test:win -- <DocBox.exe 路徑> <Electron 顯示器 ID>` 在隔離目錄驗證自動啟動、寫入、退出與重開。顯示器 ID 取自 Electron 的 `screen.getAllDisplays()`，請依實際位置核對。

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

執行 `npm run lint` 檢查排版、TypeScript 與 CSS。`npm run format:fix` 可自動排版。`npm test` 會先執行檢查和建置，再跑瀏覽器測試。

```powershell
npm ci
npx playwright install chromium
npm test
npm run test:electron
```

Playwright 測試使用隔離的示例資料和模擬 REST 回應，涵蓋窄視窗、主題、縮放比例、搜尋、筆記儲存失敗重試、草稿恢復、閱讀進度、查詞和統計。Electron 測試使用暫存資料夾，驗證 PDF 和 PNG 檔案格式。

## 桌面圖示

標題列使用 [docbox.svg](public/docbox.svg)。篆書「匣」沿用移動端 `main` 分支的 `app/src/main/res/drawable/ic_launcher_foreground.xml` 原始向量輪廓。Windows 視窗和瀏覽器分頁使用多尺寸 [docbox.ico](public/docbox.ico)，其他平台的 Electron 視窗使用 [docbox.png](public/docbox.png)。

修改 SVG 後，在前端目錄執行 `npx playwright install chromium` 和 `npm run icons`，重新產生 PNG 及 ICO，然後重新啟動桌面程式。
