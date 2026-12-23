# DocBox 桌面版

[下載 Windows x64 安裝程式 0.1.14](https://github.com/yuzlyn/DocBox/releases/download/v2.4.11/DocBox-Setup-0.1.14-x64.exe) · [版本說明與檢查碼](https://github.com/yuzlyn/DocBox/releases/tag/v2.4.11) · [其他平台](https://github.com/yuzlyn/DocBox/blob/main/README.zh-TW.md)

儲存工作並關閉舊版，再執行安裝程式。安裝檔包含 Java 21、本機服務和 H2 資料庫。安裝程式使用自簽測試憑證，Windows 可能提示發行者不明。請先用 `Get-FileHash` 核對下載頁提供的 SHA-256。

## 按系列閱讀 PDF 漫畫

1. 在書庫選取一個系列的資料夾。點開首頁的資料夾卡片，就能按卷號瀏覽。加入新卷後可重新掃描。
2. 到「設定 → 閱讀設定 → PDF 漫畫」選擇翻頁方向和留白。看日漫可開啟「由右向左翻頁」，將留白調到 0。
3. 按 `←` 或 `→` 翻頁，按 `F11` 切換全螢幕。書內的閱讀設定只調整這一冊，按「跟隨閱讀預設」即可恢復。

在「閱讀設定」選擇一次書籍封面樣式，首頁和資料夾內的書籍都會套用。

## 開發

[前端與安裝包建置](desktop-frontend/README.md) · [後端與資料庫設定](desktop-backend/README.md)
