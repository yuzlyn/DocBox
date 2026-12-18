package com.yuzlyn.mdeditor.ui.theme

import ui.feice.mochi.icons.MochiIonicon

/**
 * 全 App 的圖示名，一個名字對一個 Ionicons 名。
 *
 * 為什麼要集中：專案原本散用 71 個 Material 圖示（169 行 import），
 * 直接在各檔案裡寫 `"folder-open"` 這種字串，同名圖示遲早會在某頁被寫成別的字，
 * 於是「同一個動作、兩種圖示」。集中後改名只改一處，也讓換圖示集變成機械工作。
 *
 * **每一個名字都對照 `mochi-icons` 0.3.0 內建的 `ionicons-index.txt`（515 個基礎名）驗證過**，
 * 不是憑印象寫的。`MochiIonicon` 在 debug 版遇到不存在的名字會直接 `check` 失敗
 * （見 `MochiIonicons.kt`），所以寫錯名字是「一執行就崩」，不會默默畫成空白。
 *
 * 幾個刻意保留語義、而不是照字面對應的選擇：
 * - `Redo` / `Undo` → `arrow-redo` / `arrow-undo`：Ionicons 沒有裸的 `redo` / `undo`，
 *   只有帶 `-circle` 的版本，箭頭版更接近原本的 Material 圖案。
 * - `Note` / `Notes` / `Description` / `PictureAsPdf` 全部指向 `document-text`：
 *   Ionicons 沒有任何 pdf 圖示（整個 `pdf` 關鍵字零命中），四者原本在畫面上就是同一張「文件」。
 *   PDF 分頁靠旁邊的文字標籤區分，不靠圖示。
 * - `GridView` / `GridOn` / `TableChart` 都指向 `grid`：Ionicons 只有一個 grid。
 *   `BarChart` 另有真的 `bar-chart`，不受影響。
 * - `MoreVert` → `ellipsis-vertical`（Ionicons 的豎排三點）。
 */
object AppIcons {
    // ── 通用動作 ─────────────────────────────────────────────
    const val Add = "add"
    const val AddLink = "link"
    const val ArrowBack = "arrow-back"
    const val Check = "checkmark"
    const val CheckBoxOutlineBlank = "square"
    const val ChevronBack = "chevron-back"
    const val ChevronRight = "chevron-forward"
    const val Close = "close"
    const val ContentCopy = "copy"
    const val Delete = "trash"
    const val DeleteOutline = "trash"
    const val Download = "download"
    const val Edit = "pencil"
    const val EditNote = "create"
    const val Fullscreen = "expand"
    const val FullscreenExit = "contract"
    const val MoreVert = "ellipsis-vertical"
    const val Refresh = "refresh"
    const val SaveAlt = "save"
    const val Search = "search"
    const val SelectAll = "checkmark-done"
    const val Sort = "swap-vertical"
    const val SwapHoriz = "swap-horizontal"
    const val SwapVert = "swap-vertical"
    const val Undo = "arrow-undo"
    const val Redo = "arrow-redo"
    const val Visibility = "eye"

    // ── 內容與檔案 ───────────────────────────────────────────
    const val Description = "document-text"
    const val Note = "document-text"
    const val NoteAdd = "document-text"
    const val Notes = "document-text"
    const val PictureAsPdf = "document-text"
    const val FileOpen = "folder-open"
    const val Folder = "folder"
    const val FolderOpen = "folder-open"
    const val CreateNewFolder = "folder-open"
    const val BookmarkBorder = "bookmark"
    const val Favorite = "heart"
    const val Image = "image"
    const val Wallpaper = "image"
    const val Link = "link"
    const val MenuBook = "book"

    // ── 編輯器格式 ───────────────────────────────────────────
    const val Code = "code-slash"
    const val Html = "code-slash"
    const val FormatLineSpacing = "reorder-three"
    const val FormatListNumbered = "list"
    const val FormatSize = "text"
    const val HorizontalRule = "remove"
    const val TextFields = "text"
    const val TableChart = "grid"
    const val GridOn = "grid"
    const val GridView = "grid"
    const val Label = "pricetag"

    // ── 應用程式結構 ─────────────────────────────────────────
    const val BarChart = "bar-chart"
    const val Insights = "analytics"
    const val DateRange = "calendar"
    const val Schedule = "time"
    const val DarkMode = "moon"
    const val Palette = "color-palette"
    const val Person = "person"
    const val Settings = "settings"
    const val Tune = "options"
    const val Translate = "language"
    const val HelpOutline = "help-circle"
    const val Info = "information-circle"
    const val MailOutline = "mail"
    const val Menu = "menu"
    const val Share = "share-social"
    const val List = "list"
    const val ViewList = "list"
    const val SdCard = "save"
    const val SystemUpdate = "cloud-download"
}
