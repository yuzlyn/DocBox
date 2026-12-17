# DocBox 桌面前端

Electron、React、TypeScript 和 Fluent UI 圖示。視窗支援 Windows 11 Mica、系統標題列按鈕、淺色與深色模式。控制項、狀態和頁面轉場分別使用 83、167 和 250 毫秒的動效，並遵循系統的減少動態效果偏好。

## 在 Windows 啟動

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
5. 在統計頁核對閱讀時間和筆記開啟、儲存次數。設定頁更改主題、字體、背景、個人資料後重開確認。

筆記在停止輸入約 650 毫秒後排隊寫入草稿與正式內容。儲存失敗時會保留編輯畫面，可恢復連線後按 Ctrl + S 重試。後端對空白字串採用原值，因此清空既有個人資料欄位目前受限。

## 自動化測試

```powershell
npm run build
npx playwright install chromium
npm test
npm run test:electron
```

Playwright 測試使用隔離的示例資料和模擬 REST 回應，涵蓋窄視窗、搜尋、筆記儲存失敗重試、草稿恢復、閱讀進度、查詞和統計。Electron 測試使用暫存資料夾，驗證 PDF 和 PNG 檔案格式。真實資料庫及 Windows 材質效果仍須在目標環境驗收。

## 桌面圖示

標題列使用 [docbox.svg](public/docbox.svg)。篆書「匣」沿用移動端 `main` 分支的 `app/src/main/res/drawable/ic_launcher_foreground.xml` 原始向量輪廓。Windows 視窗和瀏覽器分頁使用多尺寸 [docbox.ico](public/docbox.ico)，其他平台的 Electron 視窗使用 [docbox.png](public/docbox.png)。

修改 SVG 後，在前端目錄執行 `npx playwright install chromium` 和 `npm run icons`，重新產生 PNG 及 ICO，然後重新啟動桌面程式。
