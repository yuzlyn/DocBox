package com.yuzlyn.mdeditor.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.yuzlyn.mdeditor.data.settings.AppLanguage

/**
 * 介面文字表。
 *
 * 為什麼不是 `data class`：欄位已經超過 350 個，而 JVM 的方法簽章上限是 255 個參數槽， 再多一個就會 `ClassFormatError: Too many
 * arguments in method signature`——編譯過得去， 類別載入時才炸，而且只在 JVM（單元測試）上炸，實機反而不一定看得出來。
 *
 * 所以改成無參數建構子 + `lateinit var`，四個語種用 `apply { }` 填值： 欄位再多也不會撞上限，忘了填哪個欄位會直接丟
 * `UninitializedPropertyAccessException`， 不會悄悄顯示空白。填完之後沒有地方會再改它（`AppStringsFillTest` 盯著這件事）。
 */
class AppStrings {
    lateinit var appName: String
    lateinit var allNotes: String
    lateinit var notebooks: String
    lateinit var changeFolder: String

    /** 設定頁的「筆記資料夾」分組標題與說明。 */
    lateinit var folderSection: String

    lateinit var settings: String
    lateinit var help: String
    lateinit var searchEverything: String
    lateinit var notesSection: String
    lateinit var searchNotes: String
    lateinit var searchNotebooks: String
    lateinit var selectedCount: (Int) -> String
    lateinit var share: String
    lateinit var export: String
    lateinit var delete: String
    lateinit var noNotes: String
    lateinit var noNotebooks: String
    lateinit var noMatchNotes: String
    lateinit var noMatchNotebooks: String
    lateinit var tryOtherKeywords: String
    lateinit var notesCount: (Int) -> String
    lateinit var resultsCount: (Int) -> String
    lateinit var welcomeTitle: String
    lateinit var welcomeBody: String
    lateinit var chooseFolder: String
    lateinit var titlePlaceholder: String
    lateinit var bodyPlaceholder: String
    lateinit var preview: String
    lateinit var backToEdit: String
    lateinit var previewSettings: String

    /** 編輯器頂欄的「全螢幕」與「離開全螢幕」。 */
    lateinit var editorEnterFullscreen: String
    lateinit var editorExitFullscreen: String
    lateinit var insert: String
    lateinit var style: String
    lateinit var format: String
    lateinit var more: String
    lateinit var image: String
    lateinit var codeBlock: String
    lateinit var editorDetails: String
    lateinit var editorTimestamp: String
    lateinit var editorHeading: String
    lateinit var editorColumn: String
    lateinit var editorText: String
    lateinit var table: String
    lateinit var link: String
    lateinit var divider: String
    lateinit var backgroundColor: String
    lateinit var backgroundImage: String
    lateinit var lastEdited: (String) -> String
    lateinit var label: String
    lateinit var send: String
    lateinit var duplicate: String
    lateinit var find: String
    lateinit var cancel: String
    /** 直排編輯器長按選取後的工具列：複製。 */
    lateinit var copySelection: String
    /** 直排編輯器長按選取後的工具列：全選。 */
    lateinit var selectAll: String
    /** 直排編輯器選取工具列：剪下、貼上（系統工具列被關掉，得自己給）。 */
    lateinit var cutSelection: String
    lateinit var pasteSelection: String
    /** 複製完成後工具列上的短暫回饋。 */
    lateinit var copied: String
    /** 直排編輯器選取工具列上的摘要：字數、行數。 */
    lateinit var selectionSummary: (Int, Int) -> String
    lateinit var done: String
    lateinit var create: String
    lateinit var newNote: String
    lateinit var noteTitle: String
    lateinit var untitled: String
    lateinit var notebookCategory: String
    lateinit var newCategoryName: String
    lateinit var newCategory: String
    lateinit var settingsTitle: String
    lateinit var language: String
    /** 語言清單第一列：跟隨系統。 */
    lateinit var languageFollowSystem: String
    /** 資料夾沒名字（舊資料或 provider 不給名）時的顯示名。 */
    lateinit var libraryFolderFallback: String
    /** 匯入的書連檔名都問不到時的預設名稱（會變成檔案名，帶副檔名）。 */
    lateinit var libraryUntitledBook: String
    /** 跟隨系統時，底下那行小字說明「系統目前是什麼」。 */
    lateinit var languageFollowSystemHint: (String) -> String
    lateinit var theme: String
    lateinit var monet: String
    lateinit var customMonet: String
    lateinit var darkMode: String
    lateinit var followSystem: String
    lateinit var dark: String
    lateinit var light: String
    lateinit var seedColors: String
    /** 「設定 → 主題」裡的圖標字形選擇。 */
    lateinit var launcherIcon: String
    lateinit var glyphXia: String
    lateinit var glyphWeibo: String
    lateinit var glyphZengzhong: String
    lateinit var glyphLusitu: String
    lateinit var glyphShuowengu: String
    lateinit var glyphShuowenzhu: String
    lateinit var about: String
    lateinit var back: String
    lateinit var clear: String
    lateinit var openFolder: String
    lateinit var account: String
    lateinit var menu: String
    lateinit var toggleLayout: String
    lateinit var sort: String
    lateinit var sortTitle: String
    /**
     * 排序選項的第一項。
     *
     * 文案必須寫出「按什麼排」：這個選項在資料層是「原樣」，而查詢本身就是 `ORDER BY lastModified DESC`，若只寫「自訂」，使用者會以為可以手動拖曳，
     * 也分不出它與「修改日期」有何不同。實際規則是 [com.yuzlyn.mdeditor.ui.component.sortNotes] 的
     * `NoteSort.CUSTOM`：按標題。改了那邊就要一起改這四個字串。
     */
    lateinit var sortCustom: String
    lateinit var sortCreated: String
    lateinit var sortModified: String
    lateinit var profileTitle: String
    lateinit var nickname: String
    lateinit var email: String
    lateinit var github: String
    lateinit var githubPreview: (String) -> String
    lateinit var avatar: String
    lateinit var uploadAvatar: String
    lateinit var searchPageTitle: String
    lateinit var cardShape: String
    lateinit var noteBackground: String
    lateinit var font: String
    lateinit var systemFont: String
    /** 字型設定頁：字型庫、匯入、兩個預設（編輯／閱讀）。 */
    lateinit var fontLibrary: String
    lateinit var fontImport: String
    lateinit var fontDefaultEdit: String
    lateinit var fontDefaultReader: String
    lateinit var fontImportFailed: String
    lateinit var fontDeleteTitle: String
    lateinit var fontDeleteMessage: (String) -> String
    /** 筆記背景設定頁：預設／純色／圖片。 */
    lateinit var noteBackgroundPage: String
    lateinit var noteBackgroundDefault: String
    lateinit var noteBackgroundColor: String
    lateinit var noteBackgroundImport: String
    lateinit var noteBackgroundDeleteTitle: String
    lateinit var noteBackgroundDeleteMessage: (String) -> String
    /** 背景圖片上的文字顏色：跟隨主題／深色字／淺色字。 */
    lateinit var noteBackgroundInk: String
    lateinit var noteBackgroundInkAuto: String
    lateinit var noteBackgroundInkDark: String
    lateinit var noteBackgroundInkLight: String
    lateinit var cardShapeDefault: String
    lateinit var cardShapeRounded: String
    lateinit var cardShapeExtraRounded: String
    lateinit var cardShapeSquare: String
    lateinit var layout: String
    lateinit var defaultLayout: String
    lateinit var horizontalLayout: String
    lateinit var verticalLayoutLabel: String
    lateinit var lineNumbersLabel: String
    lateinit var writingGuide: String
    lateinit var guideNone: String
    lateinit var guideRuled: String
    lateinit var guideGrid: String
    lateinit var guideFollowDefault: String
    /** 閱讀器：目錄按鈕與目錄面板標題。 */
    lateinit var readerContents: String
    lateinit var readerFontSize: String
    lateinit var readerOpening: String
    lateinit var readerOpenFailed: String
    /** 閱讀進度，例如「3 / 210 頁」。 */
    lateinit var readerProgress: (Int, Int) -> String
    /** 目錄裡沒有標題時退用的章號，例如「第 3 章」。 */
    lateinit var readerChapter: (Int) -> String
    /** 排版面板標題（翻頁方式／行距／留白）。 */
    lateinit var readerLayout: String
    lateinit var pdfRightToLeft: String
    lateinit var readerModePaged: String
    /** 連續滾動，往下滑。 */
    lateinit var readerModeScrollVertical: String
    /** 連續滾動，往左滑（直排就是從右往左）。 */
    lateinit var readerModeScrollHorizontal: String
    lateinit var readerLineHeight: String
    lateinit var readerMargin: String
    /** 彎引號改排直角引號的開關標題。 */
    lateinit var readerCornerQuotes: String

    // ── 詞庫與查詞 ──────────────────────────────────────────────────
    /** 閱讀器長按選取後的浮動選單：查詞。 */
    lateinit var lookUp: String
    /** 詞庫（一本一本辭書的集合）。 */
    lateinit var dictionaries: String
    lateinit var dictionaryManage: String
    lateinit var dictionaryBuiltin: String
    lateinit var dictionaryImported: String
    /** 一本辭書的條目數，例如「12,000 條」。 */
    lateinit var dictionaryEntries: (Int) -> String
    lateinit var dictionaryImport: String
    lateinit var dictionaryImportPickKind: String
    lateinit var dictionaryFormatTitle: String
    /** 格式說明；含 JSON 與分隔文字的範例。 */
    lateinit var dictionaryFormatBody: String
    lateinit var dictionaryDeleteTitle: String
    lateinit var dictionaryDeleteBody: (String) -> String
    lateinit var dictionaryEmpty: String
    /** 查不到詞時的一句，例如「未收錄「apple」」。 */
    lateinit var dictionaryNoResult: (String) -> String
    lateinit var dictionarySuggestions: String
    /** 六個分頁的名字。 */
    lateinit var dictionaryKindEnZh: String
    lateinit var dictionaryKindEnEn: String
    lateinit var dictionaryKindFrZh: String
    lateinit var dictionaryKindZhZh: String
    lateinit var dictionaryKindZhEn: String
    lateinit var dictionaryKindZhFr: String
    /** 內建辭書的完整名字（列表用）。 */
    lateinit var dictionaryBuiltinEnZh: String
    lateinit var dictionaryBuiltinEnEn: String
    lateinit var dictionaryBuiltinFrZh: String
    lateinit var dictionaryBuiltinZhZh: String
    lateinit var dictionaryBuiltinZhEn: String
    lateinit var dictionaryBuiltinZhFr: String
    /** 詞庫頁的授權與出處（CC-CEDICT／CFDICT 都是 CC BY-SA）。 */
    lateinit var dictionaryLicenseNote: String
    /** 「取得更多辭書」區塊：用瀏覽器下載第三方辭書。 */
    lateinit var dictionarySourcesTitle: String
    lateinit var dictionarySourceFreedictEnZh: String
    lateinit var dictionarySourceFreedictFrZh: String
    lateinit var dictionarySourceHandedict: String
    lateinit var dictionarySourceFreedictMore: String
    lateinit var importing: String
    /** 詞庫列表第一次讀取（展開內建辭書）時的字樣。 */
    lateinit var dictionaryLoading: String
    lateinit var dictionaryImportedDone: (String) -> String
    /** 詞庫的錯誤碼文案。 */
    lateinit var dictErrUnreadable: String
    lateinit var dictErrUnsupported: String
    lateinit var dictErrEmpty: String
    lateinit var dictErrTooLarge: String
    lateinit var dictErrBadJson: String
    lateinit var dictErrNoEntries: String
    lateinit var dictErrMissingFiles: String
    lateinit var dictErrStore: String

    /** 書庫（匯入的電子書存放處）。 */
    lateinit var library: String
    lateinit var libraryEmpty: String
    lateinit var libraryFolderEmpty: String
    /** 從檔案匯入一本書。 */
    lateinit var sourceAdd: String
    lateinit var sourceFile: String
    lateinit var sourceAddress: String
    lateinit var sourceImport: String
    lateinit var sourceSkipped: String
    lateinit var sourceUpdate: String
    lateinit var sourceCheck: String
    lateinit var sourceManage: String
    lateinit var sourceOnline: String
    lateinit var sourceScope: String
    lateinit var sourcePriority: String
    lateinit var sourcePriorityLimit: String
    lateinit var sourceEnabled: String
    lateinit var sourceDisabled: String
    lateinit var sourceLoading: String
    lateinit var sourceRead: String
    lateinit var sourceSave: String
    lateinit var sourceSaved: String
    lateinit var sourceDownloaded: String
    lateinit var sourceNext: String
    lateinit var sourceImportAll: String
    lateinit var sourceImported: String
    lateinit var sourceRetry: String
    lateinit var sourceTooMany: String
    lateinit var sourceBadAddress: String
    lateinit var sourceBadFormat: String
    lateinit var sourceLimit: String
    lateinit var sourceVerification: String
    lateinit var sourceVerifyOpen: String
    lateinit var sourceBrowserOnly: String
    lateinit var sourceEditSite: String
    lateinit var sourceNoBrowser: String
    lateinit var sourceTimeout: String
    lateinit var sourceNetwork: String
    lateinit var sourceForbidden: String
    lateinit var sourceRule: String
    lateinit var sourceScript: String
    lateinit var sourceEmpty: String
    lateinit var sourceStorage: String
    lateinit var sourceSignIn: String
    lateinit var sourceSignOut: String
    lateinit var sourceAccount: String
    lateinit var sourcePassword: String
    lateinit var sourceAuth: String
    lateinit var sourceLoginFailed: String
    lateinit var sourceLoginRedirect: String
    lateinit var sourceLoginSiteChanged: String
    lateinit var sourceBrowserSearch: String
    lateinit var sourceBrowserHome: String
    lateinit var sourceNotBook: String
    lateinit var sourceLoginRequired: String
    lateinit var sourceSignInAt: (String) -> String
    lateinit var sourceLoginOptional: String
    lateinit var sourceSignedIn: String
    lateinit var sourceSite: String
    lateinit var sourceResults: String
    lateinit var sourceDelete: String
    lateinit var sourceTestKey: String
    lateinit var sourceDetails: String
    lateinit var sourceRefresh: String
    lateinit var libraryImport: String
    /** 從整個資料夾匯入。 */
    lateinit var libraryImportFolder: String
    /** 匯入失敗又沒有具體原因時的一句話。 */
    lateinit var libraryImportFailed: String
    /** 書庫頂欄的搜尋提示（搜書名／作者）。 */
    lateinit var bookSearch: String
    /** 書庫裡「不篩資料夾」的那一檔。 */
    lateinit var libraryAllBooks: String
    /** 書庫的第二種視圖：以資料夾為單位。 */
    lateinit var libraryFolders: String
    /** 把一個資料夾加進書庫（長期追蹤，之後自動讀取）。 */
    lateinit var libraryNewFolder: String
    lateinit var libraryNoMatch: String
    /** 沒有登記任何外部資料夾時，App 自己那份目錄的稱呼。 */
    lateinit var libraryLocalShelf: String
    /** 資料夾卡片上的本數，例如「12 本」。 */
    lateinit var libraryFolderBooks: (Int) -> String

    /** 資料夾面板的說明：資料夾只是「自動收書」的來源。 */
    /** 還沒有登記任何資料夾。 */
    lateinit var libraryNoFolderYet: String
    /** 一次同步新收進來的本數。 */
    lateinit var librarySyncAdded: (Int) -> String
    lateinit var bookCovers: String
    lateinit var readerDefaults: String
    lateinit var readerDefaultsHint: String
    lateinit var pdfComics: String
    lateinit var readerEbooks: String
    lateinit var coversHidden: String
    lateinit var showBookCovers: String
    lateinit var coverStyle: String
    lateinit var coverFit: String
    lateinit var coverLarge: String
    lateinit var coverTrim: String
    lateinit var coverCaption: String
    lateinit var caretSection: String
    lateinit var caretShape: String
    lateinit var caretBlink: String
    lateinit var caretMotion: String
    lateinit var caretInstant: String
    lateinit var caretBar: String
    lateinit var caretUnderline: String
    lateinit var caretFilled: String
    lateinit var caretOutline: String
    /** 設定 → 書庫：手動掃描連結的資料夾。 */
    lateinit var libraryScan: String
    lateinit var libraryScanning: String
    /** 掃描完一本新書都沒有。 */
    lateinit var libraryScanNothing: String
    /** 掃描失敗（資料夾授權被收回、雲端讀不到）。 */
    lateinit var libraryScanFailed: String
    /** 資料夾授權失效（被系統收回、或被使用者移除）。 */
    lateinit var libraryFolderDenied: String
    /** 設定 → 啟動頁。 */
    lateinit var startPage: String
    lateinit var startPageNotes: String
    lateinit var startPageLibrary: String
    /** 抽屜裡的「資料夾」：管理登記過的書庫資料夾。 */
    lateinit var manageFolders: String
    lateinit var notesFolder: String
    lateinit var booksFolder: String
    /** 書庫排序：最近閱讀。 */
    lateinit var sortRecent: String
    /** 書庫排序：書名。 */
    lateinit var sortByTitle: String
    /** 書庫排序：加入時間。 */
    lateinit var sortByAdded: String
    /** 移除資料夾時的說明（書不會被刪）。 */
    lateinit var libraryRemoveFolderHint: String

    /** 統計頁與統計設定（見 ui/stats）。 */
    lateinit var stats: String
    lateinit var statsTitle: String
    lateinit var statsRange7: String
    lateinit var statsRange30: String
    lateinit var statsRange365: String
    lateinit var statsReadingTime: String
    lateinit var statsBooks: String
    lateinit var statsDocs: String
    lateinit var statsEdits: String
    lateinit var statsDistribution: String
    lateinit var statsMonthly: String
    lateinit var statsActivity: String
    lateinit var statsLess: String
    lateinit var statsMore: String
    lateinit var statsRanking: String
    lateinit var statsRankingBooks: String
    lateinit var statsRankingDocs: String
    lateinit var statsEmpty: String
    lateinit var statsDisabled: String
    lateinit var statsEnable: String
    lateinit var statsSettingsTitle: String
    lateinit var statsEnabledLabel: String
    lateinit var statsTrackReading: String
    lateinit var statsTrackDocuments: String
    lateinit var statsShowHeatmap: String
    lateinit var statsShowRanking: String
    lateinit var statsClearData: String
    lateinit var statsClearDataSummary: String
    lateinit var statsCleared: String
    lateinit var statsDuration: (Long) -> String
    lateinit var statsStartFrom: (String) -> String
    lateinit var statsTimesCount: (Int) -> String
    lateinit var statsBooksCount: (Int) -> String
    lateinit var statsDocsCount: (Int) -> String

    /** 統計頁頂部的個人問候（見 ui/stats/StatsScreen）。 */
    lateinit var statsGreeting: (String) -> String
    lateinit var statsGreetingGuest: String

    /** 分享面板裡的「個人名片」區塊。 */
    lateinit var cardSectionTitle: String
    lateinit var cardNotSet: String
    lateinit var cardAllOff: String
    lateinit var cardNotAttached: String
    lateinit var cardPositionLabel: String
    lateinit var cardPositionBefore: String
    lateinit var cardPositionAfter: String
    lateinit var cardAvatar: String
    lateinit var cardNickname: String
    lateinit var cardEmail: String
    lateinit var cardGithub: String

    /** 作者頁（見 ui/screen/AuthorScreen）。 */
    lateinit var authorTitle: String
    lateinit var authorRole: String
    lateinit var authorEmail: String
    lateinit var authorGithub: String
    lateinit var authorRepo: String
    lateinit var authorBio: String
    /** 作者頁下方的「支持作者」區塊：兩張收款碼。 */
    lateinit var authorSupportTitle: String
    lateinit var authorSupportWechat: String
    lateinit var authorSupportAlipay: String

    // ── 資料層丟上來的錯誤：這裡只放句子，對應關係在 LocalizedLabels.kt ──
    /** 開書失敗（EPUB／MOBI／FB2 解析、快取、授權）。 */
    lateinit var bookErrUnknownFormat: String
    lateinit var bookErrInvalidPath: String
    lateinit var bookErrFileNotFound: String
    lateinit var bookErrFileUnreadable: String
    lateinit var bookErrFileEmpty: String
    lateinit var bookErrFileTooSmall: String
    lateinit var bookErrNotEpub: String
    lateinit var bookErrNotMobi: String
    lateinit var bookErrNotFb2: String
    lateinit var bookErrEpubRootfile: String
    lateinit var bookErrEpubPackage: String
    lateinit var bookErrNoContent: String
    lateinit var bookErrChapterMissing: String
    lateinit var bookErrChapterUnreadable: String
    lateinit var bookErrDrm: String
    lateinit var bookErrCorrupt: String
    lateinit var bookErrCompression: String
    lateinit var bookErrParse: String
    lateinit var bookErrOpen: String
    /** 匯入檔案失敗。 */
    lateinit var importErrUnreadable: String
    lateinit var importErrPdfNoExtension: String
    lateinit var importErrWord: String
    lateinit var importErrEmpty: String
    lateinit var importErrHtmlEmpty: String
    lateinit var importErrEbook: String
    lateinit var importErrUnsupported: String
    lateinit var importErrPdfUnreadable: String
    lateinit var importErrPdfNoText: String
    lateinit var importErrPdfParse: String
    /** 插入圖片失敗。 */
    lateinit var imageErrNotReady: String
    lateinit var imageErrPermission: String
    lateinit var imageErrUnknown: String
    lateinit var imageErrNotWritable: String
    lateinit var imageErrFormat: String
    lateinit var imageErrDir: String
    lateinit var imageErrCreate: String
    lateinit var imageErrCopy: String

    /** 編輯頁的格式選單：插入什麼、叫什麼名字。 */
    lateinit var editorFormatH1: String
    lateinit var editorFormatH2: String
    lateinit var editorFormatH3: String
    lateinit var editorFormatBold: String
    lateinit var editorFormatItalic: String
    lateinit var editorFormatStrike: String
    lateinit var editorFormatHighlight: String
    lateinit var editorFormatInlineCode: String
    lateinit var editorFormatQuote: String
    lateinit var editorFormatBullet: String
    lateinit var editorFormatOrdered: String
    lateinit var editorFormatTask: String
    lateinit var editorFormatMath: String
    lateinit var editorFormatMathBlock: String

    /** 編輯頁工具列與選單上的動作。 */
    lateinit var editorUndo: String
    lateinit var editorRedo: String
    lateinit var wordDiscard: String
    lateinit var editorSaveCopy: String
    lateinit var editorMathSymbols: String
    /** 把筆記與原始 PDF 關聯起來、以及關聯後開啟它。 */
    lateinit var editorLinkPdf: String
    lateinit var editorOpenPdf: String

    /** 編輯頁的儲存狀態與操作結果。 */
    lateinit var editorSaveRecovered: String
    lateinit var editorSaveFailed: String
    lateinit var editorSaved: String
    lateinit var msgCannotOpenFile: String
    lateinit var msgCopySaved: String
    lateinit var msgCopySaveFailed: String
    lateinit var msgUnknownError: String
    lateinit var msgImageTruncated: String
    lateinit var msgNoShareTarget: String
    lateinit var msgSystemUnsupported: String
    lateinit var msgExportFailed: (String) -> String
    lateinit var msgShareFailed: (String) -> String
    lateinit var msgImagePickerFailed: (String) -> String

    /** 預覽設定對話框。 */
    lateinit var previewFontSize: String
    lateinit var previewSyntax: String
    lateinit var previewCodeHighlight: String
    lateinit var previewHeadingAnchors: String
    lateinit var previewMath: String
    /** 預覽把中文彎引號排成直角引號的開關。 */
    lateinit var previewCornerQuotes: String
    lateinit var previewToc: String

    /** PDF 檢視頁。 */
    lateinit var pdfOpenFailed: String
    lateinit var pdfImportAsNote: String
    lateinit var pdfPage: (Int) -> String

    /** 閱讀器的紙張主題名稱。 */
    lateinit var readerThemeDefault: String
    lateinit var readerThemePlain: String
    lateinit var readerThemeTinted: String
    lateinit var readerThemeDim: String
    lateinit var readerThemeInk: String

    /** 檔案操作失敗時給使用者看的話。 */
    lateinit var msgNoFolder: String
    lateinit var msgCannotCreateNote: String
    lateinit var msgWriteFailed: String
    lateinit var msgNoPersistablePermission: String
    lateinit var msgCannotReadFile: String
    lateinit var msgPdfLinked: String
    /** 匯入時還沒讀到檔名，先用這個當標題。 */
    lateinit var defaultImportTitle: String

    /** 首頁與分類。 */
    lateinit var importDocument: String
    lateinit var defaultNotebook: String

    /** 統計熱力圖的星期標籤，週一到週日七項。 */
    lateinit var statsWeekdays: List<String>

    /** 筆記背景的固定色名稱。 */
    lateinit var backdropDefault: String
    lateinit var backdropRice: String
    lateinit var backdropCream: String
    lateinit var backdropMint: String
    lateinit var backdropSky: String
    lateinit var backdropRose: String
    lateinit var backdropGraphite: String
    lateinit var backdropInk: String

    /** 匯出格式名稱。 */
    lateinit var formatPlainText: String
    lateinit var formatWord: String
    lateinit var formatPdf: String
    lateinit var formatImage: String

    /** 預覽字級檔位。 */
    lateinit var fontSizeSmall: String
    lateinit var fontSizeStandard: String
    lateinit var fontSizeLarge: String
    lateinit var fontSizeHuge: String

    /**
     * 設定頁的「關於」與檢查更新。
     *
     * 四個錯誤句各自對應 [com.yuzlyn.mdeditor.data.update.UpdateError] 的一檔： 使用者的下一步不同（檢查連線 / 等一會兒 /
     * 不必重試），合成一句會把 「重試沒用」和「重試就好」混在一起。
     */
    lateinit var checkUpdate: String
    lateinit var checkingUpdate: String
    lateinit var currentVersion: (String) -> String
    lateinit var updateUpToDate: String
    lateinit var updateAvailableTitle: String
    lateinit var updateAvailableBody: (String) -> String
    lateinit var downloadUpdate: String
    lateinit var later: String
    lateinit var openReleasesPage: String
    lateinit var updateErrNetwork: String
    lateinit var updateErrRateLimited: String
    lateinit var updateErrNoRelease: String
    lateinit var updateErrMalformed: String
}

val ZhTwStrings =
    AppStrings().apply {
        appName = "文書匣子"
        allNotes = "全部筆記"
        notebooks = "筆記本"
        changeFolder = "變更筆記資料夾"
        folderSection = "資料夾"
        settings = "設定"
        help = "說明"
        searchEverything = "搜尋筆記與書籍"
        notesSection = "筆記"
        searchNotes = "搜尋筆記"
        searchNotebooks = "搜尋筆記本"
        selectedCount = { "已選 $it 項" }
        share = "分享"
        export = "匯出"
        delete = "刪除"
        noNotes = "尚無筆記"
        noNotebooks = "尚無筆記本"
        noMatchNotes = "找不到符合的筆記"
        noMatchNotebooks = "找不到符合的筆記本"
        tryOtherKeywords = "試試其他關鍵字"
        notesCount = { "$it 篇筆記" }
        resultsCount = { "$it 筆結果" }
        welcomeTitle = "歡迎使用文書匣子"
        welcomeBody = "會自動讀取所選資料夾內的 .md 檔案"
        chooseFolder = "選擇資料夾"
        titlePlaceholder = "標題"
        bodyPlaceholder = "開始寫作 Markdown…"
        preview = "預覽"
        backToEdit = "返回編輯"
        previewSettings = "預覽設定"
        editorEnterFullscreen = "全螢幕"
        editorExitFullscreen = "離開全螢幕"
        insert = "插入"
        style = "樣式"
        format = "格式"
        more = "更多"
        image = "圖片"
        codeBlock = "程式碼區塊"
        editorDetails = "摺疊區塊"
        editorTimestamp = "日期與時間"
        editorHeading = "標題"
        editorColumn = "欄"
        editorText = "文字"
        table = "表格"
        link = "連結"
        divider = "分隔線"
        backgroundColor = "背景顏色"
        backgroundImage = "背景圖片"
        lastEdited = { "上次編輯 $it" }
        label = "標籤"
        send = "傳送"
        duplicate = "建立副本"
        find = "尋找"
        cancel = "取消"
        copySelection = "複製"
        selectAll = "全選"
        cutSelection = "剪下"
        pasteSelection = "貼上"
        copied = "已複製"
        selectionSummary = { chars, lines -> "已選 $chars 字 · $lines 行" }
        done = "完成"
        create = "建立"
        newNote = "新建筆記"
        noteTitle = "筆記標題"
        untitled = "未命名筆記"
        notebookCategory = "筆記本分類"
        newCategoryName = "新分類名稱"
        newCategory = "+ 新建分類"
        settingsTitle = "設定"
        language = "語言"
        languageFollowSystem = "跟隨系統語言"
        libraryFolderFallback = "資料夾"
        libraryUntitledBook = "未命名.epub"
        languageFollowSystemHint = { "系統目前為 $it" }
        theme = "主題"
        monet = "莫奈取色"
        customMonet = "自訂莫奈色"
        darkMode = "深色模式"
        followSystem = "跟隨系統"
        dark = "深色"
        light = "淺色"
        seedColors = "種子色"
        launcherIcon = "圖標字形"
        glyphXia = "匣"
        glyphWeibo = "微伯簋"
        glyphZengzhong = "曾仲游"
        glyphLusitu = "魯大司徒"
        glyphShuowengu = "說文古文"
        glyphShuowenzhu = "說文竹部"
        about = "關於"
        back = "返回"
        clear = "清除"
        openFolder = "打開資料夾"
        account = "帳戶"
        menu = "選單"
        toggleLayout = "切換排版"
        sort = "排序"
        sortTitle = "排序依據"
        sortCustom = "標題（預設）"
        sortCreated = "建立日期"
        sortModified = "修改日期"
        profileTitle = "個人名片"
        nickname = "暱稱"
        email = "電子郵件"
        github = "GitHub"
        githubPreview = { handle -> "分享名片上顯示 github.com/$handle" }
        avatar = "頭像"
        uploadAvatar = "上傳頭像"
        searchPageTitle = "搜尋"
        cardShape = "卡片形狀"
        noteBackground = "筆記背景圖片"
        font = "字體"
        systemFont = "系統字體"
        fontLibrary = "字型庫"
        fontImport = "匯入字型"
        fontDefaultEdit = "編輯預設字型"
        fontDefaultReader = "閱讀預設字型"
        fontImportFailed = "這個檔案讀不出字型"
        fontDeleteTitle = "刪除字型？"
        fontDeleteMessage = { name -> "「$name」會從字型庫移除。正在使用它的地方會退回系統字型。" }
        noteBackgroundPage = "筆記背景"
        noteBackgroundDefault = "預設（莫奈）"
        noteBackgroundColor = "純色"
        noteBackgroundImport = "匯入圖片"
        noteBackgroundDeleteTitle = "刪除圖片？"
        noteBackgroundDeleteMessage = { name -> "「$name」會從背景圖庫移除，之後可以重新匯入。" }
        noteBackgroundInk = "文字顏色"
        noteBackgroundInkAuto = "跟隨主題"
        noteBackgroundInkDark = "深色字"
        noteBackgroundInkLight = "淺色字"
        cardShapeDefault = "默認"
        cardShapeRounded = "圓潤"
        cardShapeExtraRounded = "更圓"
        cardShapeSquare = "方形"
        layout = "排版"
        defaultLayout = "預設排版"
        horizontalLayout = "橫排"
        verticalLayoutLabel = "直排"
        lineNumbersLabel = "顯示行號"
        writingGuide = "書寫輔助線"
        guideNone = "無"
        guideRuled = "分隔線"
        guideGrid = "作文格"
        guideFollowDefault = "跟隨默認"
        readerContents = "目錄"
        readerFontSize = "字號"
        readerOpening = "正在開啟…"
        readerOpenFailed = "打不開這本書"
        readerProgress = { page, pages -> "$page / $pages 頁" }
        readerChapter = { "第 $it 章" }
        readerLayout = "排版"
        pdfRightToLeft = "由右往左翻頁"
        readerModePaged = "翻頁"
        readerModeScrollVertical = "上下滑動"
        readerModeScrollHorizontal = "左右滑動"
        readerLineHeight = "行距"
        readerMargin = "頁邊留白"
        readerCornerQuotes = "直角引號"
        lookUp = "查詞"
        dictionaries = "詞庫"
        dictionaryManage = "詞庫管理"
        dictionaryBuiltin = "內建"
        dictionaryImported = "已匯入"
        dictionaryEntries = { "$it 條" }
        dictionaryImport = "匯入辭書"
        dictionaryImportPickKind = "這本辭書屬於哪一類？"
        dictionaryFormatTitle = "辭書格式"
        dictionaryFormatBody =
            """
                JSON（推薦，可帶書名與類型）：
                { "name": "我的英漢", "kind": "en-zh",
                  "entries": [ { "headword": "apple", "definition": "n. 蘋果" } ] }

                分隔文字（.tsv／.txt／.csv）：
                一行一條，詞頭與釋義之間用 TAB 分隔：
                apple [TAB] n. 蘋果
                可先用「# name: 書名」「# kind: en-zh」標明。
                類型可寫 en-zh、en-en、fr-zh、zh-zh、zh-en、zh-fr。

                StarDict 辭書：
                選檔時把 .ifo、.idx、.dict（或 .dict.dz）三個一起選；
                也可以直接選整包壓縮檔（zip／tar.xz／tar.bz2）。詞條裡的 HTML／Pango 標籤會自動去掉。
            """
                .trimIndent()
        dictionaryDeleteTitle = "刪除辭書？"
        dictionaryDeleteBody = { "「$it」會被移除，之後仍可重新匯入。" }
        dictionaryEmpty = "還沒有匯入任何辭書。"
        dictionaryNoResult = { "未收錄「$it」" }
        dictionarySuggestions = "相近詞條"
        dictionaryKindEnZh = "英漢"
        dictionaryKindEnEn = "英英"
        dictionaryKindFrZh = "法漢"
        dictionaryKindZhZh = "漢語"
        dictionaryBuiltinEnZh = "內建英漢"
        dictionaryBuiltinEnEn = "內建英英"
        dictionaryBuiltinFrZh = "內建法漢"
        dictionaryBuiltinZhZh = "內建漢語"
        dictionaryKindZhEn = "漢英"
        dictionaryKindZhFr = "漢法"
        dictionaryBuiltinZhEn = "內建漢英"
        dictionaryBuiltinZhFr = "內建漢法"
        dictionaryLicenseNote =
            "英英：WordNet 3.0（Princeton WordNet License）\nhttps://wordnet.princeton.edu/\n" +
                "漢語：新華字典＋現代漢語詞典（MIT）\nhttps://github.com/pwxcoo/chinese-xinhua · https://github.com/mapull/chinese-dictionary\n" +
                "英漢：ECDICT + 現代漢語詞典 (MIT), FreeDict+WikDict (CC BY-SA 3.0), CC-CEDICT (CC BY-SA 4.0)\nhttps://github.com/skywind3000/ECDICT\n" +
                "法漢：FreeDict+WikDict（CC BY-SA 3.0）\nhttps://freedict.org/\n" +
                "漢英：CC-CEDICT（CC BY-SA 4.0）\nhttps://www.mdbg.net/chinese/dictionary?page=cc-cedict\n" +
                "漢法：CFDICT（CC BY-SA 3.0）\nhttps://chine.in/mandarin/dictionnaire/CFDICT/\n" +
                "授權全文：https://creativecommons.org/licenses/by-sa/4.0/ · https://creativecommons.org/licenses/by-sa/3.0/\n" +
                "資料由社群維護，僅供參考。"
        importing = "匯入中…"
        dictionarySourcesTitle = "取得更多辭書"
        dictionarySourceFreedictEnZh = "FreeDict 英漢"
        dictionarySourceFreedictFrZh = "FreeDict 法漢"
        dictionarySourceHandedict = "HanDeDict 漢德"
        dictionarySourceFreedictMore = "FreeDict 其他語對"
        dictionaryLoading = "讀取中…"
        dictionaryImportedDone = { "已匯入「$it」" }
        dictErrUnreadable = "讀不到這個檔案。"
        dictErrUnsupported = "認不出這個格式，請用 JSON 或 TAB 分隔的文字檔。"
        dictErrEmpty = "檔案是空的。"
        dictErrTooLarge = "辭書太大，請拆成幾本再匯入。"
        dictErrBadJson = "JSON 格式有誤，請檢查括號與引號。"
        dictErrNoEntries = "檔案裡沒有任何詞條。"
        dictErrMissingFiles =
            "少了同名的 .idx 或 .dict。StarDict 辭書要三個檔案一起選（.ifo／.idx／.dict 或 .dict.dz），也可以先壓成一個壓縮檔（zip／tar.xz）再匯入。"
        dictErrStore = "寫入裝置失敗，請確認儲存空間。"
        library = "書庫"
        libraryEmpty = "書庫是空的"
        libraryFolderEmpty = "資料夾裡還沒有書，請輕觸上方的掃描按鈕"
        sourceAdd = "新增書源"
        sourceFile = "從檔案匯入"
        sourceAddress = "HTTPS 網址或書源 JSON"
        sourceImport = "匯入所選書源"
        sourceSkipped = "已略過重複或不支援的書源"
        sourceUpdate = "更新訂閱"
        sourceCheck = "檢查書源"
        sourceManage = "管理書源"
        sourceOnline = "搜尋線上書源"
        sourceScope = "選擇書源"
        sourcePriority = "優先搜尋"
        sourcePriorityLimit = "最多可設定 32 個優先書源"
        sourceEnabled = "已啟用"
        sourceDisabled = "已停用"
        sourceLoading = "正在載入…"
        sourceRead = "開始閱讀"
        sourceSave = "加入書庫"
        sourceSaved = "已加入書庫"
        sourceDownloaded = "下載完成"
        sourceNext = "下一頁"
        sourceImportAll = "匯入書源"
        sourceImported = "已匯入"
        sourceRetry = "重試"
        sourceTooMany = "每次線上搜尋最多選擇 32 個書源"
        sourceBadAddress = "請使用公開的 HTTPS 網址"
        sourceBadFormat = "無法辨識檔案或書源格式"
        sourceLimit = "超過大小或處理上限"
        sourceVerification = "網站要求瀏覽器驗證，請改用瀏覽器開啟"
        sourceVerifyOpen = "瀏覽器驗證"
        sourceBrowserOnly = "瀏覽器登入狀態不會同步到 DocBox"
        sourceEditSite = "站點網址"
        sourceNoBrowser = "找不到可用的瀏覽器"
        sourceTimeout = "書源連線逾時"
        sourceNetwork = "無法連線，請檢查網路或來源"
        sourceForbidden = "書源拒絕存取"
        sourceRule = "規則不支援或無法解析"
        sourceScript = "腳本執行失敗或裝置不支援隔離執行"
        sourceEmpty = "未取得章節或內容"
        sourceStorage = "無法讀寫檔案"
        sourceSignIn = "登入"
        sourceSignOut = "登出"
        sourceAccount = "帳號"
        sourcePassword = "密碼"
        sourceAuth = "請在管理書源中登入或重新登入"
        sourceLoginFailed = "DocBox 無法確認登入成功"
        sourceLoginRedirect = "轉址後仍未確認登入，可在瀏覽器搜尋"
        sourceLoginSiteChanged = "登入要求轉往其他站點，請核對網址"
        sourceBrowserSearch = "在瀏覽器搜尋"
        sourceBrowserHome = "開啟首頁"
        sourceNotBook = "未取得可讀的電子書檔案"
        sourceLoginRequired = "需登入"
        sourceSignInAt = { "請先登入 $it" }
        sourceLoginOptional = "可選擇登入"
        sourceSignedIn = "已登入"
        sourceSite = "站點首頁（HTTPS）"
        sourceResults = "線上結果"
        sourceDelete = "移除書源？已下載的章節會保留。"
        sourceTestKey = "測試用關鍵字"
        sourceDetails = "書籍詳情"
        sourceRefresh = "更新目錄"
        libraryImport = "匯入書籍"
        libraryImportFolder = "匯入資料夾"
        libraryImportFailed = "無法匯入這本書"
        bookSearch = "搜尋書籍"
        libraryAllBooks = "全部圖書"
        libraryFolders = "資料夾"
        libraryNewFolder = "新增資料夾"
        libraryNoMatch = "沒有符合的書"
        libraryLocalShelf = "本機書庫"
        libraryFolderBooks = { "$it 本" }
        librarySyncAdded = { "新收進 $it 本" }
        bookCovers = "書籍封面"
        readerDefaults = "閱讀預設"
        readerDefaultsHint = "單本書調整過的項目會保留，其餘項目跟隨這裡的設定。"
        pdfComics = "PDF 漫畫與文件"
        readerEbooks = "電子書"
        coversHidden = "已隱藏"
        showBookCovers = "顯示書籍封面"
        coverStyle = "封面顯示樣式"
        coverFit = "完整顯示"
        coverLarge = "只顯示大封面"
        coverTrim = "裁切邊框"
        coverCaption = "封面加字"
        caretSection = "遊標"
        caretShape = "遊標形狀"
        caretBlink = "遊標閃爍"
        caretMotion = "平滑移動"
        caretInstant = "即時"
        caretBar = "細線"
        caretUnderline = "底線"
        caretFilled = "實心方塊"
        caretOutline = "空心方塊"
        libraryScan = "掃描資料夾"
        libraryScanning = "正在掃描資料夾…"
        libraryScanNothing = "沒有新書"
        libraryScanFailed = "掃描失敗，資料夾授權可能已失效"
        libraryNoFolderYet = "還沒有登記資料夾"
        libraryFolderDenied = "資料夾授權失效，請重新新增"
        startPage = "啟動頁"
        startPageNotes = "全部筆記"
        startPageLibrary = "書庫 · 全部圖書"
        manageFolders = "管理資料夾"
        notesFolder = "筆記資料夾"
        booksFolder = "書籍資料夾"
        sortRecent = "最近閱讀"
        sortByTitle = "書名"
        sortByAdded = "加入時間"
        libraryRemoveFolderHint = "將移除資料夾及其書籍連結。原始檔和已匯入的本機副本都會保留。"
        stats = "統計"
        statsTitle = "閱讀統計"
        statsRange7 = "7 天"
        statsRange30 = "30 天"
        statsRange365 = "1 年"
        statsReadingTime = "閱讀時長"
        statsBooks = "讀過的書"
        statsDocs = "看過的文件"
        statsEdits = "編輯次數"
        statsDistribution = "每日分佈"
        statsMonthly = "每月分佈"
        statsActivity = "活躍度"
        statsLess = "少"
        statsMore = "多"
        statsRanking = "排行榜"
        statsRankingBooks = "書籍"
        statsRankingDocs = "文件"
        statsEmpty = "還沒有紀錄"
        statsDisabled = "統計已關閉"
        statsEnable = "開啟統計"
        statsSettingsTitle = "統計設定"
        statsEnabledLabel = "記錄統計"
        statsTrackReading = "閱讀時長"
        statsTrackDocuments = "文件編輯"
        statsShowHeatmap = "活躍熱力圖"
        statsShowRanking = "排行榜"
        statsClearData = "清除統計資料"
        statsClearDataSummary = "刪掉全部紀錄，無法復原。"
        statsCleared = "統計已清除"
        statsDuration = { seconds ->
            val hours = seconds / 3600
            val minutes = (seconds % 3600) / 60
            when {
                hours > 0 && minutes > 0 -> "$hours 小時 $minutes 分"
                hours > 0 -> "$hours 小時"
                minutes > 0 -> "$minutes 分鐘"
                seconds > 0 -> "不到 1 分鐘"
                else -> "—"
            }
        }
        statsStartFrom = { "從 $it 開始" }
        statsTimesCount = { "$it 次" }
        statsBooksCount = { "$it 本" }
        statsDocsCount = { "$it 份" }
        statsGreeting = { "嗨，$it" }
        statsGreetingGuest = "嗨，歡迎回來"
        cardSectionTitle = "個人名片"
        cardNotSet = "尚未設定"
        cardAllOff = "已把所有欄位關掉"
        cardNotAttached = "這次不附名片"
        cardPositionLabel = "位置"
        cardPositionBefore = "正文之前"
        cardPositionAfter = "正文之後"
        cardAvatar = "頭像"
        cardNickname = "暱稱"
        cardEmail = "信箱"
        cardGithub = "GitHub"
        authorTitle = "作者"
        authorRole = "軟件工程在讀"
        authorEmail = "電子郵件"
        authorGithub = "GitHub"
        authorRepo = "專案倉庫"
        authorBio = "武漢理工大學軟件工程專業學生，歡迎支持反饋本應用"
        authorSupportTitle = "支持作者"
        authorSupportWechat = "微信支付"
        authorSupportAlipay = "支付寶"
        bookErrUnknownFormat = "認不出這個檔案的格式"
        bookErrInvalidPath = "檔案路徑無效"
        bookErrFileNotFound = "找不到這個檔案"
        bookErrFileUnreadable = "讀不到這個檔案，授權可能已失效"
        bookErrFileEmpty = "這個檔案是空的"
        bookErrFileTooSmall = "檔案太小，不像完整的電子書"
        bookErrNotEpub = "這個檔案不是 EPUB"
        bookErrNotMobi = "這個檔案不是有效的 MOBI／AZW3"
        bookErrNotFb2 = "這個檔案不是 FB2 電子書"
        bookErrEpubRootfile = "EPUB 的 container.xml 沒指定內容清單"
        bookErrEpubPackage = "EPUB 的內容清單讀不出來"
        bookErrNoContent = "這本書沒有可讀的章節"
        bookErrChapterMissing = "這個章節不存在"
        bookErrChapterUnreadable = "章節檔案讀不出來"
        bookErrDrm = "這本書有 DRM 保護，無法開啟"
        bookErrCorrupt = "檔案結構不完整，可能下載不完整"
        bookErrCompression = "不支援這種壓縮方式"
        bookErrParse = "這本書解析失敗"
        bookErrOpen = "無法開啟這個檔案"
        importErrUnreadable = "讀不到這個檔案"
        importErrPdfNoExtension = "這個 PDF 沒有副檔名，請確認檔案完整"
        importErrWord = "這個檔案不是可讀取的 Word（.docx）文件"
        importErrEmpty = "這個檔案沒有內容"
        importErrHtmlEmpty = "這個 HTML 沒有可匯入的文字"
        importErrEbook = "這是電子書，請直接開啟閱讀"
        importErrUnsupported = "不支援這個檔案格式"
        importErrPdfUnreadable = "讀不到這個 PDF，請確認檔案完整"
        importErrPdfNoText = "這個 PDF 沒有文字層，多半是掃描檔"
        importErrPdfParse = "解析 PDF 失敗"
        imageErrNotReady = "這篇筆記還沒載入完成，請稍後再試"
        imageErrPermission = "沒有讀取這張圖片的權限，請重新選一次"
        imageErrUnknown = "插入圖片失敗"
        imageErrNotWritable = "這篇筆記不是可寫入的檔案"
        imageErrFormat = "認不出這張圖片的格式"
        imageErrDir = "無法在筆記資料夾建立 images 目錄"
        imageErrCreate = "無法在筆記資料夾建立檔案"
        imageErrCopy = "複製圖片到筆記資料夾時出錯"

        editorFormatH1 = "一級標題"
        editorFormatH2 = "二級標題"
        editorFormatH3 = "三級標題"
        editorFormatBold = "粗體"
        editorFormatItalic = "斜體"
        editorFormatStrike = "刪除線"
        editorFormatHighlight = "螢光筆"
        editorFormatInlineCode = "行內程式碼"
        editorFormatQuote = "引用"
        editorFormatBullet = "項目清單"
        editorFormatOrdered = "編號清單"
        editorFormatTask = "代辦清單"
        editorFormatMath = "行內數學"
        editorFormatMathBlock = "獨立數學"
        editorUndo = "撤銷"
        editorRedo = "重做"
        wordDiscard = "放棄未儲存的 Word 修改？"
        editorSaveCopy = "保存副本"
        editorMathSymbols = "數學符號"
        editorLinkPdf = "關聯原始 PDF"
        editorOpenPdf = "開啟原始 PDF"
        editorSaveRecovered = "已還原草稿"
        editorSaveFailed = "保存失敗"
        editorSaved = "已保存"
        msgCannotOpenFile = "無法開啟檔案"
        msgCopySaved = "副本已儲存"
        msgCopySaveFailed = "儲存副本失敗"
        msgUnknownError = "未知錯誤"
        msgImageTruncated = "內容較長，圖片只保留前段；長文建議改用 PDF"
        msgNoShareTarget = "沒有可用的分享目標"
        msgSystemUnsupported = "系統不支援"
        msgExportFailed = { "匯出失敗：$it" }
        msgShareFailed = { "分享失敗：$it" }
        msgImagePickerFailed = { "無法開啟圖片選擇器：$it" }
        previewFontSize = "字體大小"
        previewSyntax = "語法"
        previewCodeHighlight = "程式碼高亮"
        previewHeadingAnchors = "標題錨點"
        previewMath = "數學公式"
        previewCornerQuotes = "直角引號"
        previewToc = "目錄"
        pdfOpenFailed = "無法開啟這個 PDF"
        pdfImportAsNote = "匯入為筆記"
        pdfPage = { "第 $it 頁" }
        readerThemeDefault = "默認"
        readerThemePlain = "素白"
        readerThemeTinted = "淡彩"
        readerThemeDim = "夜色"
        readerThemeInk = "墨黑"
        msgNoFolder = "尚未選擇資料夾，無法建立筆記"
        msgCannotCreateNote = "無法在資料夾裡建立筆記"
        msgWriteFailed = "內容寫入失敗，請確認資料夾權限"
        msgNoPersistablePermission = "這個位置不支援長期授權，請換一個資料夾再試一次"
        msgCannotReadFile = "讀不到這個檔案"
        msgPdfLinked = "已關聯原始 PDF"
        defaultImportTitle = "匯入的文件"
        importDocument = "匯入檔案"
        defaultNotebook = "預設筆記本"
        statsWeekdays = listOf("一", "二", "三", "四", "五", "六", "日")
        backdropDefault = "默認"
        backdropRice = "米紙"
        backdropCream = "米黃"
        backdropMint = "薄荷"
        backdropSky = "天青"
        backdropRose = "玫瑰"
        backdropGraphite = "石墨"
        backdropInk = "墨黑"
        formatPlainText = "純文字"
        formatWord = "Word 文件"
        formatPdf = "PDF 文件"
        formatImage = "圖片"
        fontSizeSmall = "小"
        fontSizeStandard = "標準"
        fontSizeLarge = "大"
        fontSizeHuge = "超大"
        checkUpdate = "檢查更新"
        checkingUpdate = "正在檢查更新…"
        currentVersion = { "目前版本 $it" }
        updateUpToDate = "已是最新版本"
        updateAvailableTitle = "有新版本可用"
        updateAvailableBody = { "最新版本為 $it。下載後以系統安裝程式覆蓋安裝即可，筆記不會受到影響。" }
        downloadUpdate = "下載"
        later = "稍後"
        openReleasesPage = "開啟版本頁面"
        updateErrNetwork = "連不上 GitHub，請確認網路後再試"
        updateErrRateLimited = "查詢次數過多，請稍後再試"
        updateErrNoRelease = "找不到可用的版本資訊"
        updateErrMalformed = "版本資訊格式無法辨識"
    }

val ZhCnStrings =
    AppStrings().apply {
        appName = "文书匣子"
        allNotes = "全部笔记"
        notebooks = "笔记本"
        changeFolder = "更改笔记文件夹"
        folderSection = "文件夹"
        settings = "设置"
        help = "说明"
        searchEverything = "搜索笔记与书籍"
        notesSection = "笔记"
        searchNotes = "搜索笔记"
        searchNotebooks = "搜索笔记本"
        selectedCount = { "已选 $it 项" }
        share = "分享"
        export = "导出"
        delete = "删除"
        noNotes = "暂无笔记"
        noNotebooks = "暂无笔记本"
        noMatchNotes = "找不到匹配的笔记"
        noMatchNotebooks = "找不到匹配的笔记本"
        tryOtherKeywords = "试试其他关键词"
        notesCount = { "$it 篇笔记" }
        resultsCount = { "$it 条结果" }
        welcomeTitle = "欢迎使用文书匣子"
        welcomeBody = "会自动读取所选文件夹内的 .md 文件"
        chooseFolder = "选择文件夹"
        titlePlaceholder = "标题"
        bodyPlaceholder = "开始写 Markdown…"
        preview = "预览"
        backToEdit = "返回编辑"
        previewSettings = "预览设置"
        editorEnterFullscreen = "全屏"
        editorExitFullscreen = "退出全屏"
        insert = "插入"
        style = "样式"
        format = "格式"
        more = "更多"
        image = "图片"
        codeBlock = "代码块"
        editorDetails = "折叠区块"
        editorTimestamp = "日期和时间"
        editorHeading = "标题"
        editorColumn = "列"
        editorText = "文字"
        table = "表格"
        link = "链接"
        divider = "分隔线"
        backgroundColor = "背景颜色"
        backgroundImage = "背景图片"
        lastEdited = { "上次编辑 $it" }
        label = "标签"
        send = "发送"
        duplicate = "创建副本"
        find = "查找"
        cancel = "取消"
        copySelection = "复制"
        selectAll = "全选"
        cutSelection = "剪切"
        pasteSelection = "粘贴"
        copied = "已复制"
        selectionSummary = { chars, lines -> "已选 $chars 字 · $lines 行" }
        done = "完成"
        create = "创建"
        newNote = "新建笔记"
        noteTitle = "笔记标题"
        untitled = "未命名笔记"
        notebookCategory = "笔记本分类"
        newCategoryName = "新分类名称"
        newCategory = "+ 新建分类"
        settingsTitle = "设置"
        language = "语言"
        languageFollowSystem = "跟随系统语言"
        libraryFolderFallback = "文件夹"
        libraryUntitledBook = "未命名.epub"
        languageFollowSystemHint = { "系统目前为 $it" }
        theme = "主题"
        monet = "莫奈取色"
        customMonet = "自定义莫奈色"
        darkMode = "深色模式"
        followSystem = "跟随系统"
        dark = "深色"
        light = "浅色"
        seedColors = "种子色"
        launcherIcon = "图标字形"
        glyphXia = "匣"
        glyphWeibo = "微伯簋"
        glyphZengzhong = "曾仲游"
        glyphLusitu = "鲁大司徒"
        glyphShuowengu = "说文古文"
        glyphShuowenzhu = "说文竹部"
        about = "关于"
        back = "返回"
        clear = "清除"
        openFolder = "打开文件夹"
        account = "账户"
        menu = "菜单"
        toggleLayout = "切换排版"
        sort = "排序"
        sortTitle = "排序依据"
        sortCustom = "标题（默认）"
        sortCreated = "创建日期"
        sortModified = "修改日期"
        profileTitle = "个人名片"
        nickname = "昵称"
        email = "电子邮件"
        github = "GitHub"
        githubPreview = { handle -> "分享名片上显示 github.com/$handle" }
        avatar = "头像"
        uploadAvatar = "上传头像"
        searchPageTitle = "搜索"
        cardShape = "卡片形状"
        noteBackground = "笔记背景图片"
        font = "字体"
        systemFont = "系统字体"
        fontLibrary = "字体库"
        fontImport = "导入字体"
        fontDefaultEdit = "编辑默认字体"
        fontDefaultReader = "阅读默认字体"
        fontImportFailed = "这个文件读不出字体"
        fontDeleteTitle = "删除字体？"
        fontDeleteMessage = { name -> "「$name」会从字体库移除。正在使用它的地方会退回系统字体。" }
        noteBackgroundPage = "笔记背景"
        noteBackgroundDefault = "默认（莫奈）"
        noteBackgroundColor = "纯色"
        noteBackgroundImport = "导入图片"
        noteBackgroundDeleteTitle = "删除图片？"
        noteBackgroundDeleteMessage = { name -> "「$name」会从背景图库移除，之后可以重新导入。" }
        noteBackgroundInk = "文字颜色"
        noteBackgroundInkAuto = "跟随主题"
        noteBackgroundInkDark = "深色字"
        noteBackgroundInkLight = "浅色字"
        cardShapeDefault = "默认"
        cardShapeRounded = "圆润"
        cardShapeExtraRounded = "更圆"
        cardShapeSquare = "方形"
        layout = "排版"
        defaultLayout = "默认排版"
        horizontalLayout = "横排"
        verticalLayoutLabel = "竖排"
        lineNumbersLabel = "显示行号"
        writingGuide = "书写辅助线"
        guideNone = "无"
        guideRuled = "分隔线"
        guideGrid = "作文格"
        guideFollowDefault = "跟随默认"
        readerContents = "目录"
        readerFontSize = "字号"
        readerOpening = "正在打开…"
        readerOpenFailed = "打不开这本书"
        readerProgress = { page, pages -> "$page / $pages 页" }
        readerChapter = { "第 $it 章" }
        readerLayout = "排版"
        pdfRightToLeft = "从右向左翻页"
        readerModePaged = "翻页"
        readerModeScrollVertical = "上下滑动"
        readerModeScrollHorizontal = "左右滑动"
        readerLineHeight = "行距"
        readerMargin = "页边留白"
        readerCornerQuotes = "直角引号"
        lookUp = "查词"
        dictionaries = "词库"
        dictionaryManage = "词库管理"
        dictionaryBuiltin = "内置"
        dictionaryImported = "已导入"
        dictionaryEntries = { "$it 条" }
        dictionaryImport = "导入辞书"
        dictionaryImportPickKind = "这本辞书属于哪一类？"
        dictionaryFormatTitle = "辞书格式"
        dictionaryFormatBody =
            """
                JSON（推荐，可带书名与类型）：
                { "name": "我的英汉", "kind": "en-zh",
                  "entries": [ { "headword": "apple", "definition": "n. 苹果" } ] }

                分隔文字（.tsv／.txt／.csv）：
                一行一条，词头与释义之间用 TAB 分隔：
                apple [TAB] n. 苹果
                可以先用「# name: 书名」「# kind: en-zh」标明。
                类型可写 en-zh、en-en、fr-zh、zh-zh、zh-en、zh-fr。

                StarDict 词典：
                选文件时把 .ifo、.idx、.dict（或 .dict.dz）三个一起选；
                也可以直接选整包压缩档（zip／tar.xz／tar.bz2）。词条里的 HTML／Pango 标签会自动去掉。
            """
                .trimIndent()
        dictionaryDeleteTitle = "删除辞书？"
        dictionaryDeleteBody = { "「$it」会被移除，之后仍可重新导入。" }
        dictionaryEmpty = "还没有导入任何辞书。"
        dictionaryNoResult = { "未收录「$it」" }
        dictionarySuggestions = "相近词条"
        dictionaryKindEnZh = "英汉"
        dictionaryKindEnEn = "英英"
        dictionaryKindFrZh = "法汉"
        dictionaryKindZhZh = "汉语"
        dictionaryBuiltinEnZh = "内置英汉"
        dictionaryBuiltinEnEn = "内置英英"
        dictionaryBuiltinFrZh = "内置法汉"
        dictionaryBuiltinZhZh = "内置汉语"
        dictionaryKindZhEn = "汉英"
        dictionaryKindZhFr = "汉法"
        dictionaryBuiltinZhEn = "内置汉英"
        dictionaryBuiltinZhFr = "内置汉法"
        dictionaryLicenseNote =
            "英英：WordNet 3.0（Princeton WordNet License）\nhttps://wordnet.princeton.edu/\n" +
                "汉语：新华字典＋现代汉语词典（MIT）\nhttps://github.com/pwxcoo/chinese-xinhua · https://github.com/mapull/chinese-dictionary\n" +
                "英汉：ECDICT + 现代汉语词典 (MIT), FreeDict+WikDict (CC BY-SA 3.0), CC-CEDICT (CC BY-SA 4.0)\nhttps://github.com/skywind3000/ECDICT\n" +
                "法汉：FreeDict+WikDict（CC BY-SA 3.0）\nhttps://freedict.org/\n" +
                "汉英：CC-CEDICT（CC BY-SA 4.0）\nhttps://www.mdbg.net/chinese/dictionary?page=cc-cedict\n" +
                "汉法：CFDICT（CC BY-SA 3.0）\nhttps://chine.in/mandarin/dictionnaire/CFDICT/\n" +
                "许可全文：https://creativecommons.org/licenses/by-sa/4.0/ · https://creativecommons.org/licenses/by-sa/3.0/\n" +
                "数据由社区维护，仅供参考。"
        importing = "导入中…"
        dictionarySourcesTitle = "获取更多辞书"
        dictionarySourceFreedictEnZh = "FreeDict 英汉"
        dictionarySourceFreedictFrZh = "FreeDict 法汉"
        dictionarySourceHandedict = "HanDeDict 汉德"
        dictionarySourceFreedictMore = "FreeDict 其他语对"
        dictionaryLoading = "读取中…"
        dictionaryImportedDone = { "已导入「$it」" }
        dictErrUnreadable = "读不到这个文件。"
        dictErrUnsupported = "认不出这个格式，请用 JSON 或 TAB 分隔的文本文件。"
        dictErrEmpty = "文件是空的。"
        dictErrTooLarge = "辞书太大，请拆成几本再导入。"
        dictErrBadJson = "JSON 格式有误，请检查括号与引号。"
        dictErrNoEntries = "文件里没有任何词条。"
        dictErrMissingFiles =
            "缺少同名的 .idx 或 .dict。StarDict 词典要三个文件一起选（.ifo／.idx／.dict 或 .dict.dz），也可以先压成一个压缩档（zip／tar.xz）再导入。"
        dictErrStore = "写入设备失败，请确认存储空间。"
        library = "书库"
        libraryEmpty = "书库是空的"
        libraryFolderEmpty = "文件夹里还没有书，请点击上方的扫描按钮"
        sourceAdd = "新增书源"
        sourceFile = "从文件导入"
        sourceAddress = "HTTPS 网址或书源 JSON"
        sourceImport = "导入所选书源"
        sourceSkipped = "已跳过重复或不支持的书源"
        sourceUpdate = "更新订阅"
        sourceCheck = "检查书源"
        sourceManage = "管理书源"
        sourceOnline = "搜索在线书源"
        sourceScope = "选择书源"
        sourcePriority = "优先搜索"
        sourcePriorityLimit = "最多可设置 32 个优先书源"
        sourceEnabled = "已启用"
        sourceDisabled = "已停用"
        sourceLoading = "正在加载…"
        sourceRead = "开始阅读"
        sourceSave = "加入书库"
        sourceSaved = "已加入书库"
        sourceDownloaded = "下载完成"
        sourceNext = "下一页"
        sourceImportAll = "导入书源"
        sourceImported = "已导入"
        sourceRetry = "重试"
        sourceTooMany = "每次在线搜索最多选择 32 个书源"
        sourceBadAddress = "请使用公开的 HTTPS 网址"
        sourceBadFormat = "无法识别文件或书源格式"
        sourceLimit = "超过大小或处理上限"
        sourceVerification = "网站要求浏览器验证，请改用浏览器打开"
        sourceVerifyOpen = "浏览器验证"
        sourceBrowserOnly = "浏览器登录状态不会同步到 DocBox"
        sourceEditSite = "站点网址"
        sourceNoBrowser = "找不到可用的浏览器"
        sourceTimeout = "书源连接超时"
        sourceNetwork = "无法连接，请检查网络或来源"
        sourceForbidden = "书源拒绝访问"
        sourceRule = "规则不支持或无法解析"
        sourceScript = "脚本执行失败或设备不支持隔离执行"
        sourceEmpty = "未获取章节或内容"
        sourceStorage = "无法读写文件"
        sourceSignIn = "登录"
        sourceSignOut = "退出登录"
        sourceAccount = "账号"
        sourcePassword = "密码"
        sourceAuth = "请在管理书源中登录或重新登录"
        sourceLoginFailed = "DocBox 无法确认登录成功"
        sourceLoginRedirect = "重定向后仍未确认登录，可在浏览器搜索"
        sourceLoginSiteChanged = "登录要求跳转到其他站点，请核对网址"
        sourceBrowserSearch = "在浏览器搜索"
        sourceBrowserHome = "打开首页"
        sourceNotBook = "未取得可读的电子书文件"
        sourceLoginRequired = "需登录"
        sourceSignInAt = { "请先登录 $it" }
        sourceLoginOptional = "可选择登录"
        sourceSignedIn = "已登录"
        sourceSite = "站点首页（HTTPS）"
        sourceResults = "在线结果"
        sourceDelete = "移除书源？已下载的章节会保留。"
        sourceTestKey = "测试用关键词"
        sourceDetails = "书籍详情"
        sourceRefresh = "更新目录"
        libraryImport = "导入书籍"
        libraryImportFolder = "导入文件夹"
        libraryImportFailed = "无法导入这本书"
        bookSearch = "搜索书籍"
        libraryAllBooks = "全部图书"
        libraryFolders = "文件夹"
        libraryNewFolder = "新增文件夹"
        libraryNoMatch = "没有符合的书"
        libraryLocalShelf = "本机书库"
        libraryFolderBooks = { "$it 本" }
        librarySyncAdded = { "新收进 $it 本" }
        bookCovers = "书籍封面"
        readerDefaults = "阅读默认设置"
        readerDefaultsHint = "单本书调整过的项目会保留，其余项目跟随这里的设置。"
        pdfComics = "PDF 漫画与文档"
        readerEbooks = "电子书"
        coversHidden = "已隐藏"
        showBookCovers = "显示书籍封面"
        coverStyle = "封面显示样式"
        coverFit = "完整显示"
        coverLarge = "只显示大封面"
        coverTrim = "裁切边框"
        coverCaption = "封面加字"
        caretSection = "光标"
        caretShape = "光标形状"
        caretBlink = "光标闪烁"
        caretMotion = "平滑移动"
        caretInstant = "即时"
        caretBar = "细线"
        caretUnderline = "下划线"
        caretFilled = "实心方块"
        caretOutline = "空心方块"
        libraryScan = "扫描文件夹"
        libraryScanning = "正在扫描文件夹…"
        libraryScanNothing = "没有新书"
        libraryScanFailed = "扫描失败，文件夹授权可能已失效"
        libraryNoFolderYet = "还没有登记文件夹"
        libraryFolderDenied = "文件夹授权失效，请重新添加"
        startPage = "启动页"
        startPageNotes = "全部笔记"
        startPageLibrary = "书库 · 全部图书"
        manageFolders = "管理文件夹"
        notesFolder = "笔记文件夹"
        booksFolder = "书籍文件夹"
        sortRecent = "最近阅读"
        sortByTitle = "书名"
        sortByAdded = "添加时间"
        libraryRemoveFolderHint = "将移除文件夹及其中的书籍链接。原文件和已导入的本地副本都会保留。"
        stats = "统计"
        statsTitle = "阅读统计"
        statsRange7 = "7 天"
        statsRange30 = "30 天"
        statsRange365 = "1 年"
        statsReadingTime = "阅读时长"
        statsBooks = "读过的书"
        statsDocs = "看过的文件"
        statsEdits = "编辑次数"
        statsDistribution = "每日分布"
        statsMonthly = "每月分布"
        statsActivity = "活跃度"
        statsLess = "少"
        statsMore = "多"
        statsRanking = "排行榜"
        statsRankingBooks = "书籍"
        statsRankingDocs = "文件"
        statsEmpty = "还没有记录"
        statsDisabled = "统计已关闭"
        statsEnable = "开启统计"
        statsSettingsTitle = "统计设置"
        statsEnabledLabel = "记录统计"
        statsTrackReading = "阅读时长"
        statsTrackDocuments = "文件编辑"
        statsShowHeatmap = "活跃热力图"
        statsShowRanking = "排行榜"
        statsClearData = "清除统计数据"
        statsClearDataSummary = "删掉全部记录，无法复原。"
        statsCleared = "统计已清除"
        statsDuration = { seconds ->
            val hours = seconds / 3600
            val minutes = (seconds % 3600) / 60
            when {
                hours > 0 && minutes > 0 -> "$hours 小时 $minutes 分"
                hours > 0 -> "$hours 小时"
                minutes > 0 -> "$minutes 分钟"
                seconds > 0 -> "不到 1 分钟"
                else -> "—"
            }
        }
        statsStartFrom = { "从 $it 开始" }
        statsTimesCount = { "$it 次" }
        statsBooksCount = { "$it 本" }
        statsDocsCount = { "$it 份" }
        statsGreeting = { "嗨，$it" }
        statsGreetingGuest = "嗨，欢迎回来"
        cardSectionTitle = "个人名片"
        cardNotSet = "尚未设置"
        cardAllOff = "已把所有栏目关掉"
        cardNotAttached = "这次不附名片"
        cardPositionLabel = "位置"
        cardPositionBefore = "正文之前"
        cardPositionAfter = "正文之后"
        cardAvatar = "头像"
        cardNickname = "昵称"
        cardEmail = "邮箱"
        cardGithub = "GitHub"
        authorTitle = "作者"
        authorRole = "软件工程在读"
        authorEmail = "电子邮箱"
        authorGithub = "GitHub"
        authorRepo = "项目仓库"
        authorBio = "武汉理工大学软件工程专业学生，欢迎支持反馈本应用"
        authorSupportTitle = "支持作者"
        authorSupportWechat = "微信支付"
        authorSupportAlipay = "支付宝"
        bookErrUnknownFormat = "认不出这个文件的格式"
        bookErrInvalidPath = "文件路径无效"
        bookErrFileNotFound = "找不到这个文件"
        bookErrFileUnreadable = "读不到这个文件，授权可能已失效"
        bookErrFileEmpty = "这个文件是空的"
        bookErrFileTooSmall = "文件太小，不像完整的电子书"
        bookErrNotEpub = "这个文件不是 EPUB"
        bookErrNotMobi = "这个文件不是有效的 MOBI／AZW3"
        bookErrNotFb2 = "这个文件不是 FB2 电子书"
        bookErrEpubRootfile = "EPUB 的 container.xml 没指定内容清单"
        bookErrEpubPackage = "EPUB 的内容清单读不出来"
        bookErrNoContent = "这本书没有可读的章节"
        bookErrChapterMissing = "这个章节不存在"
        bookErrChapterUnreadable = "章节文件读不出来"
        bookErrDrm = "这本书有 DRM 保护，无法打开"
        bookErrCorrupt = "文件结构不完整，可能下载不完整"
        bookErrCompression = "不支持这种压缩方式"
        bookErrParse = "这本书解析失败"
        bookErrOpen = "无法打开这个文件"
        importErrUnreadable = "读不到这个文件"
        importErrPdfNoExtension = "这个 PDF 没有扩展名，请确认文件完整"
        importErrWord = "这个文件不是可读取的 Word（.docx）文件"
        importErrEmpty = "这个文件没有内容"
        importErrHtmlEmpty = "这个 HTML 没有可导入的文字"
        importErrEbook = "这是电子书，请直接打开阅读"
        importErrUnsupported = "不支持这个文件格式"
        importErrPdfUnreadable = "读不到这个 PDF，请确认文件完整"
        importErrPdfNoText = "这个 PDF 没有文字层，多半是扫描件"
        importErrPdfParse = "解析 PDF 失败"
        imageErrNotReady = "这篇笔记还没加载完成，请稍后再试"
        imageErrPermission = "没有读取这张图片的权限，请重新选一次"
        imageErrUnknown = "插入图片失败"
        imageErrNotWritable = "这篇笔记不是可写入的文件"
        imageErrFormat = "认不出这张图片的格式"
        imageErrDir = "无法在笔记文件夹建立 images 目录"
        imageErrCreate = "无法在笔记文件夹建立文件"
        imageErrCopy = "复制图片到笔记文件夹时出错"

        editorFormatH1 = "一级标题"
        editorFormatH2 = "二级标题"
        editorFormatH3 = "三级标题"
        editorFormatBold = "粗体"
        editorFormatItalic = "斜体"
        editorFormatStrike = "删除线"
        editorFormatHighlight = "荧光笔"
        editorFormatInlineCode = "行内代码"
        editorFormatQuote = "引用"
        editorFormatBullet = "项目列表"
        editorFormatOrdered = "编号列表"
        editorFormatTask = "待办列表"
        editorFormatMath = "行内数学"
        editorFormatMathBlock = "独立数学"
        editorUndo = "撤销"
        editorRedo = "重做"
        wordDiscard = "放弃未保存的 Word 修改？"
        editorSaveCopy = "保存副本"
        editorMathSymbols = "数学符号"
        editorLinkPdf = "关联原始 PDF"
        editorOpenPdf = "打开原始 PDF"
        editorSaveRecovered = "已还原草稿"
        editorSaveFailed = "保存失败"
        editorSaved = "已保存"
        msgCannotOpenFile = "无法打开文件"
        msgCopySaved = "副本已保存"
        msgCopySaveFailed = "保存副本失败"
        msgUnknownError = "未知错误"
        msgImageTruncated = "内容较长，图片只保留前段；长文建议改用 PDF"
        msgNoShareTarget = "没有可用的分享目标"
        msgSystemUnsupported = "系统不支持"
        msgExportFailed = { "导出失败：$it" }
        msgShareFailed = { "分享失败：$it" }
        msgImagePickerFailed = { "无法打开图片选择器：$it" }
        previewFontSize = "字体大小"
        previewSyntax = "语法"
        previewCodeHighlight = "代码高亮"
        previewHeadingAnchors = "标题锚点"
        previewMath = "数学公式"
        previewCornerQuotes = "直角引号"
        previewToc = "目录"
        pdfOpenFailed = "无法打开这个 PDF"
        pdfImportAsNote = "导入为笔记"
        pdfPage = { "第 $it 页" }
        readerThemeDefault = "默认"
        readerThemePlain = "素白"
        readerThemeTinted = "淡彩"
        readerThemeDim = "夜色"
        readerThemeInk = "墨黑"
        msgNoFolder = "尚未选择文件夹，无法创建笔记"
        msgCannotCreateNote = "无法在文件夹里创建笔记"
        msgWriteFailed = "内容写入失败，请确认文件夹权限"
        msgNoPersistablePermission = "这个位置不支持长期授权，请换一个文件夹再试一次"
        msgCannotReadFile = "读不到这个文件"
        msgPdfLinked = "已关联原始 PDF"
        defaultImportTitle = "导入的文件"
        importDocument = "导入文件"
        defaultNotebook = "默认笔记本"
        statsWeekdays = listOf("一", "二", "三", "四", "五", "六", "日")
        backdropDefault = "默认"
        backdropRice = "米纸"
        backdropCream = "米黄"
        backdropMint = "薄荷"
        backdropSky = "天青"
        backdropRose = "玫瑰"
        backdropGraphite = "石墨"
        backdropInk = "墨黑"
        formatPlainText = "纯文字"
        formatWord = "Word 文件"
        formatPdf = "PDF 文件"
        formatImage = "图片"
        fontSizeSmall = "小"
        fontSizeStandard = "标准"
        fontSizeLarge = "大"
        fontSizeHuge = "超大"
        checkUpdate = "检查更新"
        checkingUpdate = "正在检查更新…"
        currentVersion = { "当前版本 $it" }
        updateUpToDate = "已是最新版本"
        updateAvailableTitle = "有新版本可用"
        updateAvailableBody = { "最新版本为 $it。下载后用系统安装程序覆盖安装即可，笔记不会受到影响。" }
        downloadUpdate = "下载"
        later = "稍后"
        openReleasesPage = "打开版本页面"
        updateErrNetwork = "无法连接 GitHub，请检查网络后重试"
        updateErrRateLimited = "查询次数过多，请稍后重试"
        updateErrNoRelease = "找不到可用的版本信息"
        updateErrMalformed = "版本信息格式无法识别"
    }

val EnUsStrings =
    AppStrings().apply {
        appName = "DocBox"
        allNotes = "All notes"
        notebooks = "Notebooks"
        changeFolder = "Change notes folder"
        folderSection = "Folders"
        settings = "Settings"
        help = "Help"
        searchEverything = "Search notes and books"
        notesSection = "Notes"
        searchNotes = "Search notes"
        searchNotebooks = "Search notebooks"
        selectedCount = { "$it selected" }
        share = "Share"
        export = "Export"
        delete = "Delete"
        noNotes = "No notes yet"
        noNotebooks = "No notebooks yet"
        noMatchNotes = "No matching notes"
        noMatchNotebooks = "No matching notebooks"
        tryOtherKeywords = "Try another keyword"
        notesCount = { "$it notes" }
        resultsCount = { "$it results" }
        welcomeTitle = "Welcome to DocBox"
        welcomeBody = "DocBox reads all .md files in the selected folder."
        chooseFolder = "Choose folder"
        titlePlaceholder = "Title"
        bodyPlaceholder = "Start writing Markdown…"
        preview = "Preview"
        backToEdit = "Back to editing"
        previewSettings = "Preview settings"
        editorEnterFullscreen = "Fullscreen"
        editorExitFullscreen = "Exit fullscreen"
        insert = "Insert"
        style = "Style"
        format = "Format"
        more = "More"
        image = "Image"
        codeBlock = "Code block"
        editorDetails = "Collapsible section"
        editorTimestamp = "Date and time"
        editorHeading = "Heading"
        editorColumn = "Column"
        editorText = "Text"
        table = "Table"
        link = "Link"
        divider = "Divider"
        backgroundColor = "Background color"
        backgroundImage = "Background image"
        lastEdited = { "Last edited $it" }
        label = "Label"
        send = "Send"
        duplicate = "Duplicate"
        find = "Find"
        cancel = "Cancel"
        copySelection = "Copy"
        selectAll = "Select all"
        cutSelection = "Cut"
        pasteSelection = "Paste"
        copied = "Copied"
        selectionSummary = { chars, lines -> "$chars characters · $lines lines selected" }
        done = "Done"
        create = "Create"
        newNote = "New note"
        noteTitle = "Note title"
        untitled = "Untitled note"
        notebookCategory = "Notebook"
        newCategoryName = "New category name"
        newCategory = "+ New category"
        settingsTitle = "Settings"
        language = "Language"
        languageFollowSystem = "Follow system language"
        libraryFolderFallback = "Folder"
        libraryUntitledBook = "Untitled.epub"
        languageFollowSystemHint = { "System is set to $it" }
        theme = "Theme"
        monet = "Monet"
        customMonet = "Custom Monet"
        darkMode = "Dark mode"
        followSystem = "Follow system"
        dark = "Dark"
        light = "Light"
        seedColors = "Seed color"
        launcherIcon = "Icon glyph"
        glyphXia = "Box"
        glyphWeibo = "Weibo"
        glyphZengzhong = "Zengzhong"
        glyphLusitu = "Dasitu"
        glyphShuowengu = "Guwen"
        glyphShuowenzhu = "Zhubu"
        about = "About"
        back = "Back"
        clear = "Clear"
        openFolder = "Open folder"
        account = "Account"
        menu = "Menu"
        toggleLayout = "Toggle layout"
        sort = "Sort"
        sortTitle = "Sort by"
        sortCustom = "Title (default)"
        sortCreated = "Created date"
        sortModified = "Modified date"
        profileTitle = "Profile"
        nickname = "Nickname"
        email = "Email"
        github = "GitHub"
        githubPreview = { handle -> "Shared card shows github.com/$handle" }
        avatar = "Avatar"
        uploadAvatar = "Upload avatar"
        searchPageTitle = "Search"
        cardShape = "Card shape"
        noteBackground = "Note background"
        font = "Font"
        systemFont = "System font"
        fontLibrary = "Font library"
        fontImport = "Import font"
        fontDefaultEdit = "Default font for editing"
        fontDefaultReader = "Default font for reading"
        fontImportFailed = "That file is not a readable font"
        fontDeleteTitle = "Delete font?"
        fontDeleteMessage = { name ->
            "“$name” will be removed from the library. Anything using it falls back to the system font."
        }
        noteBackgroundPage = "Note background"
        noteBackgroundDefault = "Default (Monet)"
        noteBackgroundColor = "Solid colour"
        noteBackgroundImport = "Import image"
        noteBackgroundDeleteTitle = "Delete image?"
        noteBackgroundDeleteMessage = { name ->
            "“$name” will be removed from the library. You can import it again later."
        }
        noteBackgroundInk = "Text colour"
        noteBackgroundInkAuto = "Follow theme"
        noteBackgroundInkDark = "Dark text"
        noteBackgroundInkLight = "Light text"
        cardShapeDefault = "Default"
        cardShapeRounded = "Rounded"
        cardShapeExtraRounded = "Extra rounded"
        cardShapeSquare = "Square"
        layout = "Layout"
        defaultLayout = "Default layout"
        horizontalLayout = "Horizontal"
        verticalLayoutLabel = "Vertical"
        lineNumbersLabel = "Show line numbers"
        writingGuide = "Writing guide"
        guideNone = "None"
        guideRuled = "Ruled lines"
        guideGrid = "Grid"
        guideFollowDefault = "Use default"
        readerContents = "Contents"
        readerFontSize = "Text size"
        readerOpening = "Opening…"
        readerOpenFailed = "Couldn't open this book"
        readerProgress = { page, pages -> "$page / $pages" }
        readerChapter = { "Chapter $it" }
        readerLayout = "Layout"
        pdfRightToLeft = "Right to left"
        readerModePaged = "Pages"
        readerModeScrollVertical = "Scroll ↓"
        readerModeScrollHorizontal = "Scroll ↔"
        readerLineHeight = "Line spacing"
        readerMargin = "Margins"
        readerCornerQuotes = "Corner quotes"
        lookUp = "Look up"
        dictionaries = "Dictionaries"
        dictionaryManage = "Dictionary library"
        dictionaryBuiltin = "Built-in"
        dictionaryImported = "Imported"
        dictionaryEntries = { "$it entries" }
        dictionaryImport = "Import dictionary"
        dictionaryImportPickKind = "Which kind of dictionary is this?"
        dictionaryFormatTitle = "Dictionary format"
        dictionaryFormatBody =
            """
                JSON (recommended; can carry a name and kind):
                { "name": "My English–Chinese", "kind": "en-zh",
                  "entries": [ { "headword": "apple", "definition": "n. a fruit" } ] }

                Delimited text (.tsv / .txt / .csv):
                one entry per line, headword and definition separated by a TAB:
                apple [TAB] n. a fruit
                Optional headers: "# name: …" and "# kind: en-zh".
                Kinds: en-zh, en-en, fr-zh, zh-zh, zh-en, zh-fr.

                StarDict dictionaries:/n        Select .ifo, .idx and .dict (or .dict.dz) together, or pick the archive (zip/tar.xz/tar.bz2).
                HTML/Pango tags inside entries are stripped automatically.
            """
                .trimIndent()
        dictionaryDeleteTitle = "Delete this dictionary?"
        dictionaryDeleteBody = { "“$it” will be removed. You can import it again later." }
        dictionaryEmpty = "No imported dictionaries yet."
        dictionaryNoResult = { "No entry for “$it”" }
        dictionarySuggestions = "Nearby headwords"
        dictionaryKindEnZh = "EN–ZH"
        dictionaryKindEnEn = "EN–EN"
        dictionaryKindFrZh = "FR–ZH"
        dictionaryKindZhZh = "ZH–ZH"
        dictionaryBuiltinEnZh = "Built-in EN–ZH"
        dictionaryBuiltinEnEn = "Built-in EN–EN"
        dictionaryBuiltinFrZh = "Built-in FR–ZH"
        dictionaryBuiltinZhZh = "Built-in ZH–ZH"
        dictionaryKindZhEn = "ZH–EN"
        dictionaryKindZhFr = "ZH–FR"
        dictionaryBuiltinZhEn = "Built-in ZH–EN"
        dictionaryBuiltinZhFr = "Built-in ZH–FR"
        dictionaryLicenseNote =
            "EN–EN: WordNet 3.0 (Princeton WordNet License)\nhttps://wordnet.princeton.edu/\n" +
                "ZH–ZH: Xinhua Dictionary + Modern Chinese Dictionary (MIT)\nhttps://github.com/pwxcoo/chinese-xinhua · https://github.com/mapull/chinese-dictionary\n" +
                "EN–ZH: ECDICT + Modern Chinese Dictionary (MIT), FreeDict+WikDict (CC BY-SA 3.0), CC-CEDICT (CC BY-SA 4.0)\nhttps://github.com/skywind3000/ECDICT\n" +
                "FR–ZH: FreeDict+WikDict (CC BY-SA 3.0)\nhttps://freedict.org/\n" +
                "ZH–EN: CC-CEDICT (CC BY-SA 4.0)\nhttps://www.mdbg.net/chinese/dictionary?page=cc-cedict\n" +
                "ZH–FR: CFDICT (CC BY-SA 3.0)\nhttps://chine.in/mandarin/dictionnaire/CFDICT/\n" +
                "Licences: https://creativecommons.org/licenses/by-sa/4.0/ · https://creativecommons.org/licenses/by-sa/3.0/\n" +
                "Community-maintained, for reference only."
        importing = "Importing…"
        dictionarySourcesTitle = "Get more dictionaries"
        dictionarySourceFreedictEnZh = "FreeDict EN–ZH"
        dictionarySourceFreedictFrZh = "FreeDict FR–ZH"
        dictionarySourceHandedict = "HanDeDict ZH–DE"
        dictionarySourceFreedictMore = "More FreeDict pairs"
        dictionaryLoading = "Loading…"
        dictionaryImportedDone = { "Imported “$it”" }
        dictErrUnreadable = "Could not read this file."
        dictErrUnsupported = "Unrecognised format. Use JSON or tab-separated text."
        dictErrEmpty = "The file is empty."
        dictErrTooLarge = "The dictionary is too large; split it into smaller files."
        dictErrBadJson = "The JSON is malformed. Check the braces and quotes."
        dictErrNoEntries = "The file contains no entries."
        dictErrMissingFiles =
            "The matching .idx or .dict file is missing. A StarDict dictionary needs all three files (.ifo/.idx/.dict or .dict.dz); you can also pack them into a zip/tar.xz and import that."
        dictErrStore = "Could not save the dictionary. Check the free space on this device."
        library = "Library"
        libraryEmpty = "Your library is empty"
        libraryFolderEmpty = "No books here yet. Tap refresh to scan this folder."
        sourceAdd = "Add source"
        sourceFile = "Import from file"
        sourceAddress = "HTTPS URL or source JSON"
        sourceImport = "Import selected sources"
        sourceSkipped = "Skipped duplicates or unsupported sources"
        sourceUpdate = "Refresh subscription"
        sourceCheck = "Check source"
        sourceManage = "Manage sources"
        sourceOnline = "Search online sources"
        sourceScope = "Choose sources"
        sourcePriority = "Search first"
        sourcePriorityLimit = "Choose up to 32 priority sources"
        sourceEnabled = "Enabled"
        sourceDisabled = "Disabled"
        sourceLoading = "Loading…"
        sourceRead = "Read now"
        sourceSave = "Add to library"
        sourceSaved = "In library"
        sourceDownloaded = "Downloaded"
        sourceNext = "Next page"
        sourceImportAll = "Import sources"
        sourceImported = "Imported"
        sourceRetry = "Retry"
        sourceTooMany = "Search up to 32 sources at a time"
        sourceBadAddress = "Use a public HTTPS URL"
        sourceBadFormat = "Unrecognized file or source format"
        sourceLimit = "Size or processing limit exceeded"
        sourceVerification = "Site requires browser verification. Open it in a browser."
        sourceVerifyOpen = "Verify in browser"
        sourceBrowserOnly = "Browser sign-in stays in the browser."
        sourceEditSite = "Site address"
        sourceNoBrowser = "No browser available"
        sourceTimeout = "Source timed out"
        sourceNetwork = "Check the connection or source"
        sourceForbidden = "Source denied access"
        sourceRule = "Unsupported or invalid rule"
        sourceScript = "Script failed or sandbox unavailable"
        sourceEmpty = "No chapters or content found"
        sourceStorage = "Cannot read or save file"
        sourceSignIn = "Sign in"
        sourceSignOut = "Sign out"
        sourceAccount = "Account"
        sourcePassword = "Password"
        sourceAuth = "Sign in under Manage sources"
        sourceLoginFailed = "DocBox could not confirm sign-in"
        sourceLoginRedirect = "Sign-in unconfirmed after redirect. You can search in the browser."
        sourceLoginSiteChanged = "Sign-in redirected to another site. Check the address."
        sourceBrowserSearch = "Search in browser"
        sourceBrowserHome = "Open homepage"
        sourceNotBook = "No readable book file was returned"
        sourceLoginRequired = "Sign-in required"
        sourceSignInAt = { "Sign in to $it" }
        sourceLoginOptional = "Optional sign-in"
        sourceSignedIn = "Signed in"
        sourceSite = "Site URL (HTTPS)"
        sourceResults = "Online results"
        sourceDelete = "Remove source? Downloaded chapters will be kept."
        sourceTestKey = "Test search term"
        sourceDetails = "Book details"
        sourceRefresh = "Refresh chapters"
        libraryImport = "Import book"
        libraryImportFolder = "Import folder"
        libraryImportFailed = "Couldn't import this book"
        bookSearch = "Search books"
        libraryAllBooks = "All books"
        libraryFolders = "Folders"
        libraryNewFolder = "Add folder"
        libraryNoMatch = "No matching books"
        libraryLocalShelf = "On this device"
        libraryFolderBooks = { if (it == 1) "1 book" else "$it books" }
        librarySyncAdded = { if (it == 1) "1 book added" else "$it books added" }
        bookCovers = "Book covers"
        readerDefaults = "Reading defaults"
        readerDefaultsHint =
            "Each book keeps the options you changed while reading. All other options follow these defaults."
        pdfComics = "PDF comics and documents"
        readerEbooks = "E-books"
        coversHidden = "Hidden"
        showBookCovers = "Show book covers"
        coverStyle = "Cover style"
        coverFit = "Fit entire cover"
        coverLarge = "Large cover only"
        coverTrim = "Trim borders"
        coverCaption = "Cover and text"
        caretSection = "Cursor"
        caretShape = "Cursor shape"
        caretBlink = "Blink cursor"
        caretMotion = "Smooth cursor"
        caretInstant = "Instant"
        caretBar = "Bar"
        caretUnderline = "Underscore"
        caretFilled = "Filled box"
        caretOutline = "Empty box"
        libraryScan = "Scan folders"
        libraryScanning = "Scanning folders…"
        libraryScanNothing = "No new books"
        libraryScanFailed = "Scan failed. A folder permission may have expired"
        libraryNoFolderYet = "No folders added yet"
        libraryFolderDenied = "Folder access revoked. Add it again"
        startPage = "Start page"
        startPageNotes = "All notes"
        startPageLibrary = "Library · All books"
        manageFolders = "Manage folders"
        notesFolder = "Notes folder"
        booksFolder = "Book folders"
        sortRecent = "Recently read"
        sortByTitle = "Title"
        sortByAdded = "Date added"
        libraryRemoveFolderHint =
            "Remove the folder and its linked books? Original files and local copies will be kept."
        stats = "Stats"
        statsTitle = "Reading stats"
        statsRange7 = "7 days"
        statsRange30 = "30 days"
        statsRange365 = "1 year"
        statsReadingTime = "Reading time"
        statsBooks = "Books read"
        statsDocs = "Docs opened"
        statsEdits = "Edits"
        statsDistribution = "Daily breakdown"
        statsMonthly = "Monthly breakdown"
        statsActivity = "Activity"
        statsLess = "Less"
        statsMore = "More"
        statsRanking = "Leaderboard"
        statsRankingBooks = "Books"
        statsRankingDocs = "Documents"
        statsEmpty = "Nothing recorded yet"
        statsDisabled = "Stats are off"
        statsEnable = "Turn on"
        statsSettingsTitle = "Stats settings"
        statsEnabledLabel = "Record stats"
        statsTrackReading = "Reading time"
        statsTrackDocuments = "Document edits"
        statsShowHeatmap = "Activity grid"
        statsShowRanking = "Leaderboard"
        statsClearData = "Clear stats data"
        statsClearDataSummary = "Deletes every record. This cannot be undone."
        statsCleared = "Stats cleared"
        statsDuration = { seconds ->
            val hours = seconds / 3600
            val minutes = (seconds % 3600) / 60
            when {
                hours > 0 && minutes > 0 -> "$hours h $minutes min"
                hours > 0 -> "$hours h"
                minutes > 0 -> "$minutes min"
                seconds > 0 -> "under a minute"
                else -> "—"
            }
        }
        statsStartFrom = { "since $it" }
        statsTimesCount = { "$it times" }
        statsBooksCount = { "$it books" }
        statsDocsCount = { "$it docs" }
        statsGreeting = { "Hi, $it" }
        statsGreetingGuest = "Hi there"
        cardSectionTitle = "Personal card"
        cardNotSet = "Not set"
        cardAllOff = "All fields are turned off"
        cardNotAttached = "Not attached this time"
        cardPositionLabel = "Position"
        cardPositionBefore = "Before text"
        cardPositionAfter = "After text"
        cardAvatar = "Avatar"
        cardNickname = "Nickname"
        cardEmail = "Email"
        cardGithub = "GitHub"
        authorTitle = "Author"
        authorRole = "Software engineering student"
        authorEmail = "Email"
        authorGithub = "GitHub"
        authorRepo = "Repository"
        authorBio =
            "Software engineering student at Wuhan University of Technology. Feedback and support are always welcome."
        authorSupportTitle = "Support the author"
        authorSupportWechat = "WeChat Pay"
        authorSupportAlipay = "Alipay"
        bookErrUnknownFormat = "Could not recognise this file’s format"
        bookErrInvalidPath = "That file path is not valid"
        bookErrFileNotFound = "That file could not be found"
        bookErrFileUnreadable = "Could not read this file. Access may have expired"
        bookErrFileEmpty = "This file is empty"
        bookErrFileTooSmall = "The file is too small to be a complete e-book"
        bookErrNotEpub = "This file is not an EPUB"
        bookErrNotMobi = "This file is not a valid MOBI/AZW3"
        bookErrNotFb2 = "This file is not an FB2 e-book"
        bookErrEpubRootfile = "The EPUB’s container.xml names no package document"
        bookErrEpubPackage = "The EPUB’s package document could not be read"
        bookErrNoContent = "This book has no readable chapters"
        bookErrChapterMissing = "That chapter does not exist"
        bookErrChapterUnreadable = "The chapter file could not be read"
        bookErrDrm = "This book is DRM-protected and cannot be opened"
        bookErrCorrupt = "The file structure is incomplete. The download may be truncated"
        bookErrCompression = "This compression method is not supported"
        bookErrParse = "This book could not be parsed"
        bookErrOpen = "Could not open this file"
        importErrUnreadable = "Could not read this file"
        importErrPdfNoExtension = "This PDF has no extension. Check that the file is complete"
        importErrWord = "This is not a readable Word (.docx) document"
        importErrEmpty = "This file has no content"
        importErrHtmlEmpty = "This HTML has no text to import"
        importErrEbook = "This is an e-book. Open it in the reader instead"
        importErrUnsupported = "This file format is not supported"
        importErrPdfUnreadable = "Could not read this PDF. Check that the file is complete"
        importErrPdfNoText = "This PDF has no text layer. Most likely a scan"
        importErrPdfParse = "Could not parse this PDF"
        imageErrNotReady = "This note is still loading. Try again in a moment"
        imageErrPermission = "No permission to read that image. Pick it again"
        imageErrUnknown = "Could not insert the image"
        imageErrNotWritable = "This note is not a writable file"
        imageErrFormat = "Could not recognise that image format"
        imageErrDir = "Could not create the images folder beside this note"
        imageErrCreate = "Could not create a file in the note folder"
        imageErrCopy = "Copying the image into the note folder failed"

        editorFormatH1 = "Heading 1"
        editorFormatH2 = "Heading 2"
        editorFormatH3 = "Heading 3"
        editorFormatBold = "Bold"
        editorFormatItalic = "Italic"
        editorFormatStrike = "Strikethrough"
        editorFormatHighlight = "Highlight"
        editorFormatInlineCode = "Inline code"
        editorFormatQuote = "Quote"
        editorFormatBullet = "Bulleted list"
        editorFormatOrdered = "Numbered list"
        editorFormatTask = "Task list"
        editorFormatMath = "Inline math"
        editorFormatMathBlock = "Display math"
        editorUndo = "Undo"
        editorRedo = "Redo"
        wordDiscard = "Discard unsaved Word changes?"
        editorSaveCopy = "Save a copy"
        editorMathSymbols = "Math symbols"
        editorLinkPdf = "Link original PDF"
        editorOpenPdf = "Open original PDF"
        editorSaveRecovered = "Draft restored"
        editorSaveFailed = "Save failed"
        editorSaved = "Saved"
        msgCannotOpenFile = "Could not open the file"
        msgCopySaved = "Copy saved"
        msgCopySaveFailed = "Could not save the copy"
        msgUnknownError = "unknown error"
        msgImageTruncated =
            "The note is long, so the image keeps only the beginning. Use PDF for long notes."
        msgNoShareTarget = "no app available to share with"
        msgSystemUnsupported = "not supported by the system"
        msgExportFailed = { "Export failed: $it" }
        msgShareFailed = { "Share failed: $it" }
        msgImagePickerFailed = { "Could not open the image picker: $it" }
        previewFontSize = "Text size"
        previewSyntax = "Syntax"
        previewCodeHighlight = "Code highlighting"
        previewHeadingAnchors = "Heading anchors"
        previewMath = "Math"
        previewCornerQuotes = "Corner quotes"
        previewToc = "Contents"
        pdfOpenFailed = "Could not open this PDF"
        pdfImportAsNote = "Import as note"
        pdfPage = { "Page $it" }
        readerThemeDefault = "Default"
        readerThemePlain = "Plain"
        readerThemeTinted = "Tinted"
        readerThemeDim = "Dim"
        readerThemeInk = "Ink"
        msgNoFolder = "No folder selected, so the note cannot be created"
        msgCannotCreateNote = "Could not create the note in this folder"
        msgWriteFailed = "Writing failed. Check the folder permission."
        msgNoPersistablePermission =
            "This location cannot be granted long-term access. Pick another folder."
        msgCannotReadFile = "Could not read this file"
        msgPdfLinked = "Original PDF linked"
        defaultImportTitle = "Imported file"
        importDocument = "Import a file"
        defaultNotebook = "Default notebook"
        statsWeekdays = listOf("M", "T", "W", "T", "F", "S", "S")
        backdropDefault = "Default"
        backdropRice = "Rice paper"
        backdropCream = "Cream"
        backdropMint = "Mint"
        backdropSky = "Sky"
        backdropRose = "Rose"
        backdropGraphite = "Graphite"
        backdropInk = "Ink"
        formatPlainText = "Plain text"
        formatWord = "Word document"
        formatPdf = "PDF document"
        formatImage = "Image"
        fontSizeSmall = "Small"
        fontSizeStandard = "Standard"
        fontSizeLarge = "Large"
        fontSizeHuge = "Extra large"
        checkUpdate = "Check for updates"
        checkingUpdate = "Checking for updates…"
        currentVersion = { "Current version $it" }
        updateUpToDate = "You're on the latest version"
        updateAvailableTitle = "A new version is available"
        updateAvailableBody = {
            "Version $it is available. Download it and install it over the current app — your notes are not affected."
        }
        downloadUpdate = "Download"
        later = "Later"
        openReleasesPage = "Open releases page"
        updateErrNetwork = "Couldn't reach GitHub. Check your connection and try again."
        updateErrRateLimited = "Too many requests. Please try again later."
        updateErrNoRelease = "No release information found"
        updateErrMalformed = "The version information couldn't be read"
    }

val FrFrStrings =
    AppStrings().apply {
        appName = "BoîteDoc"
        allNotes = "Toutes les notes"
        notebooks = "Carnets"
        changeFolder = "Changer le dossier des notes"
        folderSection = "Dossiers"
        settings = "Paramètres"
        help = "Aide"
        searchEverything = "Rechercher des notes et des livres"
        notesSection = "Notes"
        searchNotes = "Rechercher des notes"
        searchNotebooks = "Rechercher des carnets"
        selectedCount = { "$it sélectionné(s)" }
        share = "Partager"
        export = "Exporter"
        delete = "Supprimer"
        noNotes = "Aucune note"
        noNotebooks = "Aucun carnet"
        noMatchNotes = "Aucune note correspondante"
        noMatchNotebooks = "Aucun carnet correspondant"
        tryOtherKeywords = "Essayez un autre mot-clé"
        notesCount = { "$it notes" }
        resultsCount = { "$it résultats" }
        welcomeTitle = "Bienvenue dans BoîteDoc"
        welcomeBody = "DocBox lit tous les fichiers .md du dossier choisi."
        chooseFolder = "Choisir un dossier"
        titlePlaceholder = "Titre"
        bodyPlaceholder = "Commencez à écrire en Markdown…"
        preview = "Aperçu"
        backToEdit = "Retour à l'édition"
        previewSettings = "Réglages de l'aperçu"
        editorEnterFullscreen = "Plein écran"
        editorExitFullscreen = "Quitter le plein écran"
        insert = "Insérer"
        style = "Style"
        format = "Format"
        more = "Plus"
        image = "Image"
        codeBlock = "Bloc de code"
        editorDetails = "Section repliable"
        editorTimestamp = "Date et heure"
        editorHeading = "Titre"
        editorColumn = "Colonne"
        editorText = "Texte"
        table = "Tableau"
        link = "Lien"
        divider = "Séparateur"
        backgroundColor = "Couleur de fond"
        backgroundImage = "Image de fond"
        lastEdited = { "Modifié le $it" }
        label = "Étiquette"
        send = "Envoyer"
        duplicate = "Dupliquer"
        find = "Rechercher"
        cancel = "Annuler"
        copySelection = "Copier"
        selectAll = "Tout sélectionner"
        cutSelection = "Couper"
        pasteSelection = "Coller"
        copied = "Copié"
        selectionSummary = { chars, lines -> "$chars caractères · $lines lignes sélectionnés" }
        done = "Terminé"
        create = "Créer"
        newNote = "Nouvelle note"
        noteTitle = "Titre de la note"
        untitled = "Note sans titre"
        notebookCategory = "Carnet"
        newCategoryName = "Nom de la nouvelle catégorie"
        newCategory = "+ Nouvelle catégorie"
        settingsTitle = "Paramètres"
        language = "Langue"
        languageFollowSystem = "Suivre la langue du système"
        libraryFolderFallback = "Dossier"
        libraryUntitledBook = "Sans titre.epub"
        languageFollowSystemHint = { "Système en $it" }
        theme = "Thème"
        monet = "Monet"
        customMonet = "Monet personnalisé"
        darkMode = "Mode sombre"
        followSystem = "Suivre le système"
        dark = "Sombre"
        light = "Clair"
        seedColors = "Couleur source"
        launcherIcon = "Glyphe d'icône"
        glyphXia = "Boîte"
        glyphWeibo = "Weibo"
        glyphZengzhong = "Zengzhong"
        glyphLusitu = "Dasitu"
        glyphShuowengu = "Guwen"
        glyphShuowenzhu = "Zhubu"
        about = "À propos"
        back = "Retour"
        clear = "Effacer"
        openFolder = "Ouvrir le dossier"
        account = "Compte"
        menu = "Menu"
        toggleLayout = "Changer la disposition"
        sort = "Trier"
        sortTitle = "Trier par"
        sortCustom = "Titre (par défaut)"
        sortCreated = "Date de création"
        sortModified = "Date de modification"
        profileTitle = "Profil"
        nickname = "Pseudo"
        email = "E-mail"
        github = "GitHub"
        githubPreview = { handle -> "La carte partagée affiche github.com/$handle" }
        avatar = "Avatar"
        uploadAvatar = "Importer un avatar"
        searchPageTitle = "Recherche"
        cardShape = "Forme de carte"
        noteBackground = "Fond de note"
        font = "Police"
        systemFont = "Police système"
        fontLibrary = "Bibliothèque de polices"
        fontImport = "Importer une police"
        fontDefaultEdit = "Police d'édition par défaut"
        fontDefaultReader = "Police de lecture par défaut"
        fontImportFailed = "Ce fichier n'est pas une police lisible"
        fontDeleteTitle = "Supprimer la police ?"
        fontDeleteMessage = { name ->
            "« $name » sera retirée de la bibliothèque. Ce qui l'utilise reviendra à la police système."
        }
        noteBackgroundPage = "Fond de note"
        noteBackgroundDefault = "Par défaut (Monet)"
        noteBackgroundColor = "Couleur unie"
        noteBackgroundImport = "Importer une image"
        noteBackgroundDeleteTitle = "Supprimer l'image ?"
        noteBackgroundDeleteMessage = { name ->
            "« $name » sera retirée de la bibliothèque. Vous pourrez la réimporter plus tard."
        }
        noteBackgroundInk = "Couleur du texte"
        noteBackgroundInkAuto = "Suivre le thème"
        noteBackgroundInkDark = "Texte foncé"
        noteBackgroundInkLight = "Texte clair"
        cardShapeDefault = "Par défaut"
        cardShapeRounded = "Arrondi"
        cardShapeExtraRounded = "Très arrondi"
        cardShapeSquare = "Carré"
        layout = "Mise en page"
        defaultLayout = "Mise en page par défaut"
        horizontalLayout = "Horizontale"
        verticalLayoutLabel = "Verticale"
        lineNumbersLabel = "Afficher les numéros de ligne"
        writingGuide = "Guide d'écriture"
        guideNone = "Aucun"
        guideRuled = "Lignes"
        guideGrid = "Grille"
        guideFollowDefault = "Par défaut"
        readerContents = "Sommaire"
        readerFontSize = "Taille du texte"
        readerOpening = "Ouverture…"
        readerOpenFailed = "Impossible d'ouvrir ce livre"
        readerProgress = { page, pages -> "$page / $pages" }
        readerChapter = { "Chapitre $it" }
        readerLayout = "Mise en page"
        pdfRightToLeft = "De droite à gauche"
        readerModePaged = "Pages"
        readerModeScrollVertical = "Défiler ↓"
        readerModeScrollHorizontal = "Défiler ↔"
        readerLineHeight = "Interligne"
        readerMargin = "Marges"
        readerCornerQuotes = "Guillemets"
        lookUp = "Rechercher"
        dictionaries = "Dictionnaires"
        dictionaryManage = "Bibliothèque de dictionnaires"
        dictionaryBuiltin = "Intégré"
        dictionaryImported = "Importé"
        dictionaryEntries = { "$it entrées" }
        dictionaryImport = "Importer un dictionnaire"
        dictionaryImportPickKind = "De quel type de dictionnaire s’agit-il ?"
        dictionaryFormatTitle = "Format des dictionnaires"
        dictionaryFormatBody =
            """
                JSON (recommandé ; peut contenir un nom et un type) :
                { "name": "Mon anglais–chinois", "kind": "en-zh",
                  "entries": [ { "headword": "apple", "definition": "n. un fruit" } ] }

                Texte délimité (.tsv / .txt / .csv) :
                une entrée par ligne, le mot et la définition séparés par une TABULATION :
                apple [TAB] n. un fruit
                En-têtes facultatifs : « # name: … » et « # kind: en-zh ».
                Types : en-zh, en-en, fr-zh, zh-zh, zh-en, zh-fr.

                Dictionnaires StarDict :
                sélectionnez .ifo, .idx et .dict (ou .dict.dz) ensemble, ou l'archive (zip/tar.xz/tar.bz2).
                Les balises HTML/Pango des entrées sont retirées automatiquement.
            """
                .trimIndent()
        dictionaryDeleteTitle = "Supprimer ce dictionnaire ?"
        dictionaryDeleteBody = {
            "« $it » sera supprimé. Vous pourrez l’importer à nouveau plus tard."
        }
        dictionaryEmpty = "Aucun dictionnaire importé pour le moment."
        dictionaryNoResult = { "Aucune entrée pour « $it »" }
        dictionarySuggestions = "Entrées proches"
        dictionaryKindEnZh = "ANG–CHI"
        dictionaryKindEnEn = "ANG–ANG"
        dictionaryKindFrZh = "FRA–CHI"
        dictionaryKindZhZh = "CHI–CHI"
        dictionaryBuiltinEnZh = "Intégré ANG–CHI"
        dictionaryBuiltinEnEn = "Intégré ANG–ANG"
        dictionaryBuiltinFrZh = "Intégré FRA–CHI"
        dictionaryBuiltinZhZh = "Intégré CHI–CHI"
        dictionaryKindZhEn = "CHI–ANG"
        dictionaryKindZhFr = "CHI–FRA"
        dictionaryBuiltinZhEn = "Intégré CHI–ANG"
        dictionaryBuiltinZhFr = "Intégré CHI–FRA"
        dictionaryLicenseNote =
            "ANG–ANG : WordNet 3.0 (Princeton WordNet License)\nhttps://wordnet.princeton.edu/\n" +
                "CHI–CHI : Xinhua Dictionary + Modern Chinese Dictionary (MIT)\nhttps://github.com/pwxcoo/chinese-xinhua · https://github.com/mapull/chinese-dictionary\n" +
                "ANG–CHI : ECDICT + Dictionnaire de chinois moderne (MIT), FreeDict+WikDict (CC BY-SA 3.0), CC-CEDICT (CC BY-SA 4.0)\nhttps://github.com/skywind3000/ECDICT\n" +
                "FRA–CHI : FreeDict+WikDict (CC BY-SA 3.0)\nhttps://freedict.org/\n" +
                "CHI–ANG : CC-CEDICT (CC BY-SA 4.0)\nhttps://www.mdbg.net/chinese/dictionary?page=cc-cedict\n" +
                "CHI–FRA : CFDICT (CC BY-SA 3.0)\nhttps://chine.in/mandarin/dictionnaire/CFDICT/\n" +
                "Licences : https://creativecommons.org/licenses/by-sa/4.0/ · https://creativecommons.org/licenses/by-sa/3.0/\n" +
                "Données communautaires, à titre indicatif."
        importing = "Importation…"
        dictionarySourcesTitle = "Obtenir d’autres dictionnaires"
        dictionarySourceFreedictEnZh = "FreeDict ANG–CHI"
        dictionarySourceFreedictFrZh = "FreeDict FRA–CHI"
        dictionarySourceHandedict = "HanDeDict CHI–ALL"
        dictionarySourceFreedictMore = "Autres paires FreeDict"
        dictionaryLoading = "Chargement…"
        dictionaryImportedDone = { "« $it » importé" }
        dictErrUnreadable = "Impossible de lire ce fichier."
        dictErrUnsupported =
            "Format non reconnu. Utilisez du JSON ou un texte séparé par des tabulations."
        dictErrEmpty = "Le fichier est vide."
        dictErrTooLarge = "Le dictionnaire est trop volumineux ; divisez-le en plusieurs fichiers."
        dictErrBadJson = "Le JSON est incorrect. Vérifiez les accolades et les guillemets."
        dictErrNoEntries = "Le fichier ne contient aucune entrée."
        dictErrMissingFiles =
            "Le fichier .idx ou .dict correspondant manque. Un dictionnaire StarDict a besoin des trois fichiers (.ifo/.idx/.dict ou .dict.dz) ; vous pouvez aussi les regrouper dans un zip/tar.xz puis l’importer."
        dictErrStore = "Impossible d’enregistrer le dictionnaire. Vérifiez l’espace libre."
        library = "Bibliothèque"
        libraryEmpty = "Votre bibliothèque est vide"
        libraryFolderEmpty = "Aucun livre. Actualisez pour analyser ce dossier."
        sourceAdd = "Ajouter une source"
        sourceFile = "Importer un fichier"
        sourceAddress = "URL HTTPS ou JSON"
        sourceImport = "Importer la sélection"
        sourceSkipped = "Doublons ou sources incompatibles ignorés"
        sourceUpdate = "Actualiser l’abonnement"
        sourceCheck = "Tester la source"
        sourceManage = "Gérer les sources"
        sourceOnline = "Rechercher en ligne"
        sourceScope = "Choisir les sources"
        sourcePriority = "Rechercher en priorité"
        sourcePriorityLimit = "32 sources prioritaires maximum"
        sourceEnabled = "Activée"
        sourceDisabled = "Désactivée"
        sourceLoading = "Chargement…"
        sourceRead = "Lire"
        sourceSave = "Ajouter à la bibliothèque"
        sourceSaved = "Dans la bibliothèque"
        sourceDownloaded = "Téléchargement terminé"
        sourceNext = "Page suivante"
        sourceImportAll = "Importer les sources"
        sourceImported = "Sources importées"
        sourceRetry = "Réessayer"
        sourceTooMany = "Recherche limitée à 32 sources à la fois"
        sourceBadAddress = "Utilisez une URL HTTPS publique"
        sourceBadFormat = "Format de fichier ou de source inconnu"
        sourceLimit = "Limite de taille ou de traitement dépassée"
        sourceVerification = "Vérification requise. Ouvrez le site dans un navigateur."
        sourceVerifyOpen = "Vérifier dans le navigateur"
        sourceBrowserOnly = "La connexion reste limitée au navigateur."
        sourceEditSite = "Adresse du site"
        sourceNoBrowser = "Aucun navigateur disponible"
        sourceTimeout = "Délai de connexion dépassé"
        sourceNetwork = "Vérifiez la connexion ou la source"
        sourceForbidden = "Accès refusé par la source"
        sourceRule = "Règle invalide ou incompatible"
        sourceScript = "Échec du script ou isolation indisponible"
        sourceEmpty = "Aucun chapitre ou contenu"
        sourceStorage = "Lecture ou écriture impossible"
        sourceSignIn = "Connexion"
        sourceSignOut = "Déconnexion"
        sourceAccount = "Compte"
        sourcePassword = "Mot de passe"
        sourceAuth = "Connectez-vous dans Gérer les sources"
        sourceLoginFailed = "DocBox n’a pas pu confirmer la connexion"
        sourceLoginRedirect =
            "Connexion non confirmée après redirection. Vous pouvez rechercher dans le navigateur."
        sourceLoginSiteChanged = "Redirection vers un autre site. Vérifiez l’adresse de connexion."
        sourceBrowserSearch = "Rechercher dans le navigateur"
        sourceBrowserHome = "Ouvrir l’accueil"
        sourceNotBook = "Aucun livre lisible reçu"
        sourceLoginRequired = "Connexion requise"
        sourceSignInAt = { "Connectez-vous à $it" }
        sourceLoginOptional = "Connexion facultative"
        sourceSignedIn = "Connecté"
        sourceSite = "Adresse du site (HTTPS)"
        sourceResults = "Résultats en ligne"
        sourceDelete = "Supprimer la source ? Les chapitres téléchargés seront conservés."
        sourceTestKey = "Terme de recherche à tester"
        sourceDetails = "Détails du livre"
        sourceRefresh = "Actualiser les chapitres"
        libraryImport = "Importer un livre"
        libraryImportFolder = "Importer un dossier"
        libraryImportFailed = "Impossible d'importer ce livre"
        bookSearch = "Rechercher des livres"
        libraryAllBooks = "Tous les livres"
        libraryFolders = "Dossiers"
        libraryNewFolder = "Ajouter un dossier"
        libraryNoMatch = "Aucun livre correspondant"
        libraryLocalShelf = "Sur cet appareil"
        libraryFolderBooks = { if (it == 1) "1 livre" else "$it livres" }
        librarySyncAdded = { if (it == 1) "1 livre ajouté" else "$it livres ajoutés" }
        bookCovers = "Couvertures des livres"
        readerDefaults = "Réglages de lecture par défaut"
        readerDefaultsHint =
            "Les réglages modifiés dans un livre sont conservés. Les autres suivent ces valeurs par défaut."
        pdfComics = "BD et documents PDF"
        readerEbooks = "Livres numériques"
        coversHidden = "Masquées"
        showBookCovers = "Afficher les couvertures des livres"
        coverStyle = "Style des couvertures"
        coverFit = "Couverture entière"
        coverLarge = "Grande couverture seule"
        coverTrim = "Rogner les bordures"
        coverCaption = "Couverture et texte"
        caretSection = "Curseur"
        caretShape = "Forme du curseur"
        caretBlink = "Clignotement du curseur"
        caretMotion = "Déplacement fluide"
        caretInstant = "Instantané"
        caretBar = "Barre"
        caretUnderline = "Soulignement"
        caretFilled = "Bloc plein"
        caretOutline = "Bloc vide"
        libraryScan = "Analyser les dossiers"
        libraryScanning = "Analyse des dossiers…"
        libraryScanNothing = "Aucun nouveau livre"
        libraryScanFailed = "Échec de l'analyse. Une autorisation a peut-être expiré"
        libraryNoFolderYet = "Aucun dossier ajouté"
        libraryFolderDenied = "Accès au dossier révoqué. À rajouter"
        startPage = "Page d'accueil"
        startPageNotes = "Toutes les notes"
        startPageLibrary = "Bibliothèque · Tous les livres"
        manageFolders = "Gérer les dossiers"
        notesFolder = "Dossier des notes"
        booksFolder = "Dossiers des livres"
        sortRecent = "Lus récemment"
        sortByTitle = "Titre"
        sortByAdded = "Date d'ajout"
        libraryRemoveFolderHint =
            "Le dossier et les liens vers ses livres seront retirés. Les originaux et les copies locales seront conservés."
        stats = "Stats"
        statsTitle = "Statistiques de lecture"
        statsRange7 = "7 jours"
        statsRange30 = "30 jours"
        statsRange365 = "1 an"
        statsReadingTime = "Temps de lecture"
        statsBooks = "Livres lus"
        statsDocs = "Docs ouverts"
        statsEdits = "Modifications"
        statsDistribution = "Répartition par jour"
        statsMonthly = "Répartition par mois"
        statsActivity = "Activité"
        statsLess = "Moins"
        statsMore = "Plus"
        statsRanking = "Classement"
        statsRankingBooks = "Livres"
        statsRankingDocs = "Documents"
        statsEmpty = "Rien d’enregistré"
        statsDisabled = "Statistiques désactivées"
        statsEnable = "Activer"
        statsSettingsTitle = "Réglages des statistiques"
        statsEnabledLabel = "Enregistrer les stats"
        statsTrackReading = "Temps de lecture"
        statsTrackDocuments = "Modifications"
        statsShowHeatmap = "Grille d’activité"
        statsShowRanking = "Classement"
        statsClearData = "Effacer les données"
        statsClearDataSummary = "Supprime tout. Irréversible."
        statsCleared = "Statistiques effacées"
        statsDuration = { seconds ->
            val hours = seconds / 3600
            val minutes = (seconds % 3600) / 60
            when {
                hours > 0 && minutes > 0 -> "$hours h $minutes min"
                hours > 0 -> "$hours h"
                minutes > 0 -> "$minutes min"
                seconds > 0 -> "moins d’une minute"
                else -> "—"
            }
        }
        statsStartFrom = { "depuis $it" }
        statsTimesCount = { "$it fois" }
        statsBooksCount = { "$it livres" }
        statsDocsCount = { "$it docs" }
        statsGreeting = { "Bonjour $it" }
        statsGreetingGuest = "Bonjour"
        cardSectionTitle = "Carte personnelle"
        cardNotSet = "Non renseignée"
        cardAllOff = "Tous les champs sont désactivés"
        cardNotAttached = "Non jointe cette fois"
        cardPositionLabel = "Position"
        cardPositionBefore = "Avant le texte"
        cardPositionAfter = "Après le texte"
        cardAvatar = "Avatar"
        cardNickname = "Pseudo"
        cardEmail = "E-mail"
        cardGithub = "GitHub"
        authorTitle = "Auteur"
        authorRole = "Étudiant en génie logiciel"
        authorEmail = "E-mail"
        authorGithub = "GitHub"
        authorRepo = "Dépôt"
        authorBio =
            "Étudiant en génie logiciel à l'Université de technologie de Wuhan. Retours et soutien toujours bienvenus."
        authorSupportTitle = "Soutenir l'auteur"
        authorSupportWechat = "WeChat Pay"
        authorSupportAlipay = "Alipay"
        bookErrUnknownFormat = "Format de fichier non reconnu"
        bookErrInvalidPath = "Chemin de fichier invalide"
        bookErrFileNotFound = "Fichier introuvable"
        bookErrFileUnreadable = "Impossible de lire ce fichier : l’autorisation a peut-être expiré"
        bookErrFileEmpty = "Ce fichier est vide"
        bookErrFileTooSmall = "Le fichier est trop petit pour être un livre complet"
        bookErrNotEpub = "Ce fichier n’est pas un EPUB"
        bookErrNotMobi = "Ce fichier n’est pas un MOBI/AZW3 valide"
        bookErrNotFb2 = "Ce fichier n’est pas un livre FB2"
        bookErrEpubRootfile = "Le container.xml de l’EPUB ne désigne aucun document de paquet"
        bookErrEpubPackage = "Le document de paquet de l’EPUB est illisible"
        bookErrNoContent = "Ce livre n’a aucun chapitre lisible"
        bookErrChapterMissing = "Ce chapitre n’existe pas"
        bookErrChapterUnreadable = "Le fichier du chapitre est illisible"
        bookErrDrm = "Ce livre est protégé par DRM et ne peut pas être ouvert"
        bookErrCorrupt =
            "Structure du fichier incomplète : le téléchargement est peut-être interrompu"
        bookErrCompression = "Cette méthode de compression n’est pas prise en charge"
        bookErrParse = "Ce livre n’a pas pu être analysé"
        bookErrOpen = "Impossible d’ouvrir ce fichier"
        importErrUnreadable = "Impossible de lire ce fichier"
        importErrPdfNoExtension = "Ce PDF n’a pas d’extension : vérifiez que le fichier est complet"
        importErrWord = "Ce fichier n’est pas un document Word (.docx) lisible"
        importErrEmpty = "Ce fichier ne contient rien"
        importErrHtmlEmpty = "Ce HTML ne contient aucun texte à importer"
        importErrEbook = "C’est un livre numérique : ouvrez-le dans le lecteur"
        importErrUnsupported = "Ce format de fichier n’est pas pris en charge"
        importErrPdfUnreadable = "Impossible de lire ce PDF : vérifiez que le fichier est complet"
        importErrPdfNoText = "Ce PDF n’a pas de couche texte : un scan, probablement"
        importErrPdfParse = "Impossible d’analyser ce PDF"
        imageErrNotReady = "La note charge encore : réessayez dans un instant"
        imageErrPermission = "Pas d’autorisation pour lire cette image : sélectionnez-la à nouveau"
        imageErrUnknown = "Impossible d’insérer l’image"
        imageErrNotWritable = "Cette note n’est pas un fichier modifiable"
        imageErrFormat = "Format d’image non reconnu"
        imageErrDir = "Impossible de créer le dossier images à côté de la note"
        imageErrCreate = "Impossible de créer un fichier dans le dossier de la note"
        imageErrCopy = "La copie de l’image dans le dossier de la note a échoué"

        editorFormatH1 = "Titre 1"
        editorFormatH2 = "Titre 2"
        editorFormatH3 = "Titre 3"
        editorFormatBold = "Gras"
        editorFormatItalic = "Italique"
        editorFormatStrike = "Barré"
        editorFormatHighlight = "Surlignage"
        editorFormatInlineCode = "Code en ligne"
        editorFormatQuote = "Citation"
        editorFormatBullet = "Liste à puces"
        editorFormatOrdered = "Liste numérotée"
        editorFormatTask = "Liste de tâches"
        editorFormatMath = "Formule en ligne"
        editorFormatMathBlock = "Formule centrée"
        editorUndo = "Annuler"
        editorRedo = "Rétablir"
        wordDiscard = "Abandonner les modifications non enregistrées du document Word ?"
        editorSaveCopy = "Enregistrer une copie"
        editorMathSymbols = "Symboles mathématiques"
        editorLinkPdf = "Lier le PDF d'origine"
        editorOpenPdf = "Ouvrir le PDF d'origine"
        editorSaveRecovered = "Brouillon restauré"
        editorSaveFailed = "Échec de l'enregistrement"
        editorSaved = "Enregistré"
        msgCannotOpenFile = "Impossible d'ouvrir le fichier"
        msgCopySaved = "Copie enregistrée"
        msgCopySaveFailed = "Impossible d'enregistrer la copie"
        msgUnknownError = "erreur inconnue"
        msgImageTruncated =
            "Note longue : l'image ne garde que le début. Utilisez le PDF pour un texte long."
        msgNoShareTarget = "aucune application de partage disponible"
        msgSystemUnsupported = "non pris en charge par le système"
        msgExportFailed = { "Échec de l'export : $it" }
        msgShareFailed = { "Échec du partage : $it" }
        msgImagePickerFailed = { "Impossible d'ouvrir le sélecteur d'images : $it" }
        previewFontSize = "Taille de la police"
        previewSyntax = "Syntaxe"
        previewCodeHighlight = "Coloration du code"
        previewHeadingAnchors = "Ancres des titres"
        previewMath = "Formules mathématiques"
        previewCornerQuotes = "Guillemets"
        previewToc = "Sommaire"
        pdfOpenFailed = "Impossible d'ouvrir ce PDF"
        pdfImportAsNote = "Importer comme note"
        pdfPage = { "Page $it" }
        readerThemeDefault = "Par défaut"
        readerThemePlain = "Blanc uni"
        readerThemeTinted = "Teinté"
        readerThemeDim = "Nuit"
        readerThemeInk = "Encre"
        msgNoFolder = "Aucun dossier sélectionné : impossible de créer la note"
        msgCannotCreateNote = "Impossible de créer la note dans ce dossier"
        msgWriteFailed = "Écriture impossible. Vérifiez l'autorisation du dossier."
        msgNoPersistablePermission =
            "Cet emplacement ne permet pas un accès durable. Choisissez un autre dossier."
        msgCannotReadFile = "Impossible de lire ce fichier"
        msgPdfLinked = "PDF d'origine lié"
        defaultImportTitle = "Fichier importé"
        importDocument = "Importer un fichier"
        defaultNotebook = "Carnet par défaut"
        statsWeekdays = listOf("L", "M", "M", "J", "V", "S", "D")
        backdropDefault = "Par défaut"
        backdropRice = "Papier de riz"
        backdropCream = "Crème"
        backdropMint = "Menthe"
        backdropSky = "Ciel"
        backdropRose = "Rose"
        backdropGraphite = "Graphite"
        backdropInk = "Encre"
        formatPlainText = "Texte brut"
        formatWord = "Document Word"
        formatPdf = "Document PDF"
        formatImage = "Image"
        fontSizeSmall = "Petite"
        fontSizeStandard = "Standard"
        fontSizeLarge = "Grande"
        fontSizeHuge = "Très grande"
        checkUpdate = "Vérifier les mises à jour"
        checkingUpdate = "Vérification des mises à jour…"
        currentVersion = { "Version actuelle $it" }
        updateUpToDate = "Vous avez la dernière version"
        updateAvailableTitle = "Une nouvelle version est disponible"
        updateAvailableBody = {
            "La version $it est disponible. Téléchargez-la et installez-la par-dessus l’application actuelle : vos notes ne sont pas affectées."
        }
        downloadUpdate = "Télécharger"
        later = "Plus tard"
        openReleasesPage = "Ouvrir la page des versions"
        updateErrNetwork = "Impossible de joindre GitHub. Vérifiez votre connexion et réessayez."
        updateErrRateLimited = "Trop de requêtes. Réessayez plus tard."
        updateErrNoRelease = "Aucune information de version trouvée"
        updateErrMalformed = "Les informations de version sont illisibles"
    }

fun AppLanguage.appStrings(): AppStrings =
    when (this.resolved()) {
        AppLanguage.SYSTEM -> ZhTwStrings
        AppLanguage.ZH_TW -> ZhTwStrings
        AppLanguage.ZH_CN -> ZhCnStrings
        AppLanguage.EN_US -> EnUsStrings
        AppLanguage.FR_FR -> FrFrStrings
    }

val LocalAppStrings = staticCompositionLocalOf { ZhTwStrings }
