package com.yuzlyn.mdeditor.ui.reader

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.yuzlyn.mdeditor.data.book.Book
import com.yuzlyn.mdeditor.data.book.BookFormat
import com.yuzlyn.mdeditor.data.book.BookResource
import com.yuzlyn.mdeditor.data.book.ChapterContent
import com.yuzlyn.mdeditor.data.book.ChapterHtml
import com.yuzlyn.mdeditor.data.book.ReaderPaths
import com.yuzlyn.mdeditor.data.book.ReaderStyle
import com.yuzlyn.mdeditor.data.fonts.FontStore
import com.yuzlyn.mdeditor.ui.component.SelectionLoupe
import com.yuzlyn.mdeditor.ui.component.selectionLoupe
import java.io.ByteArrayInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 書頁的渲染層：一個 WebView，加上「把書裡的資源餵進去」的攔截器。
 *
 * 為什麼用 WebView 而不是自己畫：書的排版（EPUB 的 CSS、KF8 的樣式表、圖片、表格） 是它內容的一部分，只有瀏覽器引擎能把它渲染對。Readest / foliate
 * 也是同一條路。
 *
 * 三件事必須自己管：
 * 1. **資源由 [Book] 現拿**，不落地、不整包載入。請求進來才去 ZIP / 記錄裡讀， 所以一本 200MB 的書開起來也只有當前章節在記憶體裡。
 * 2. **腳本由我們注入**，書自己的 `<script>` 早在 [ChapterHtml] 就被剝掉了； 攔截器再把所有「不是書」的網址擋掉，書就沒有管道連外。
 * 3. **一次只裝一章**（Readest / foliate 的做法）。整本書塞進一份文件會讓 WebView 的渲染行程卡死——真機日誌是 `Skipped 10599 frames`。
 *    跨章由頁內腳本調 [ReaderBridge.chapterFragment] 就地換內容， 不 reload、不白屏，所以「一路讀到底」照樣成立。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BookReaderView(
    book: Book,
    /** 打開時定位到這一章；之後章號由書頁自己回報，不再觸發重載。 */
    chapter: Int,
    /** 全書章數，頁內腳本靠它判斷「還有沒有下一章」。 */
    chapterCount: Int,
    /** 章內錨點；配合 [locateToken] 遞增可以重複跳到同一個錨點。 */
    anchor: String?,
    modifier: Modifier = Modifier,
    /** 跳到某章（絕對章號）。[locateToken] 遞增一次觸發一次。 */
    locateChapter: Int = -1,
    locateFraction: Float = 0f,
    locateAnchor: String? = null,
    locateToken: Int = 0,
    /** 上次讀到的章內比例（0..1）。 */
    initialFraction: Float = 0f,
    style: ReaderStyle,
    onOpenChapter: (chapter: Int, anchor: String?) -> Unit,
    onProgress: (page: Int, pages: Int, fraction: Float) -> Unit,
    /** 目前讀到全書第幾章、章內比例。 */
    onLocation: (chapter: Int, fraction: Float) -> Unit,
    onCenterTap: () -> Unit,
    onLoaded: () -> Unit,
    /** 長按選取回報；`null` 代表選取被收掉。矩形是 相對 WebView 的實體像素。 */
    onSelection: (ReaderSelection?) -> Unit = {},
    /** 長按成立的那一瞬間：只給觸覺回饋，選單要等手指放開才出現。 */
    onSelectionStart: () -> Unit = {},
    /** Kotlin 這邊要主動收掉選取、全選或讀取全文時走它。 */
    selectionController: ReaderSelectionController? = null,
) {
    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    val loupe = remember(book) { SelectionLoupe() }
    // 攔截器與 JS 介面活在 WebView 自己的執行緒，拿不到最新的 Compose 值，
    // 所以整包放進 State 讓它們每次自己取。
    val chapterError = com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings.current.bookErrChapterUnreadable
    val hooks =
        rememberUpdatedState(
            ReaderHooks(
                chapterError = chapterError,
                book = book,
                cornerQuotes = style.cornerQuotes,
                onOpenChapter = onOpenChapter,
                onProgress = onProgress,
                onLocation = onLocation,
                onCenterTap = onCenterTap,
                onLoaded = onLoaded,
                onSelection = onSelection,
                onSelectionStart = {
                    loupe.start()
                    onSelectionStart()
                },
            )
        )
    val currentStyle = rememberUpdatedState(style)
    // 換方向／換翻頁方式會重載文件，那時要回到「使用者正在讀的這一章」。
    val currentChapter = rememberUpdatedState(chapter)
    val currentFraction = rememberUpdatedState(initialFraction)
    val context = LocalContext.current
    val handler =
        remember(book, context) {
            val appContext = context.applicationContext
            ReaderResourceHandler(book) { fileName ->
                FontStore.fileOf(appContext, fileName)?.let { file ->
                    runCatching { file.readBytes() }.getOrNull()
                }
            }
        }

    key(book) {
        AndroidView(
            modifier = modifier.selectionLoupe(loupe, style.vertical),
            factory = { ctx ->
                val view =
                    object : WebView(ctx) {
                            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                                when (event.actionMasked) {
                                    MotionEvent.ACTION_DOWN,
                                    MotionEvent.ACTION_MOVE ->
                                        if (event.pointerCount == 1) {
                                            loupe.move(Offset(event.x, event.y))
                                        }
                                    MotionEvent.ACTION_POINTER_DOWN,
                                    MotionEvent.ACTION_UP,
                                    MotionEvent.ACTION_CANCEL -> loupe.end()
                                }
                                val handled = super.dispatchTouchEvent(event)
                                // AndroidView 預設到 Final 階段才派送 MOVE。從按下就讓 WebView
                                // 優先接手，避免外層的 Mochi 右滑返回把翻頁中途變成 CANCEL。
                                if (event.actionMasked == MotionEvent.ACTION_DOWN && handled) {
                                    parent?.requestDisallowInterceptTouchEvent(true)
                                }
                                return handled
                            }
                        }
                        .apply {
                            layoutParams =
                                android.view.ViewGroup.LayoutParams(
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                            setBackgroundColor(argb(style.background))
                            configureForReading()
                            addJavascriptInterface(ReaderBridge(hooks), "Android")
                            webViewClient = ReaderClient(ctx, hooks, handler)
                            webViewRef.value = this
                        }
                view
            },
            onRelease = { view ->
                loupe.end()
                webViewRef.value = null
                selectionController?.detach(view)
                runCatching { view.removeJavascriptInterface("Android") }
                runCatching { view.stopLoading() }
                runCatching { view.destroy() }
            },
        )
    }

    val webView = webViewRef.value

    // 選取控制器只是把「Kotlin → 頁內腳本」的三個動作接上；WebView 換掉就重接，
    // 免得舊的 view 已經 destroy、呼叫 evaluateJavascript 卻沒有對象。
    LaunchedEffect(webView) {
        val view = webView ?: return@LaunchedEffect
        selectionController?.attach(view)
    }

    // 只在「換書／換排版方向／換翻頁方式／換引號排法」時才重新載入，而且只載入**一章**。
    // **章號刻意不在 key 裡**：跨章由頁內腳本就地換內容，不該重載文件。
    // 引號排法是生成 HTML 時就改掉的，改不了已成形的 DOM，所以切換時只能重載；
    // 位置靠 `initialFraction`（呼叫端傳的是當前位置）接回去。
    LaunchedEffect(webView, style.vertical, style.mode, style.cornerQuotes) {
        if (webView == null) return@LaunchedEffect
        // 換文件等於舊的 Range 全部失效；先收掉 Compose 那邊的選單，
        // 否則它會浮在一個已經不存在的選取位置上。
        loupe.end()
        hooks.value.onSelection(null)
        val target = currentChapter.value
        // **`ChapterHtml.build` 必須一起丟到 IO 執行緒。**
        //
        // 它要把整章文字包成 HTML、拼上內嵌的 CSS 與幾百行的 JS
        // （`ChapterHtml.kt` 那份腳本是字串常數，每次 build 都要重新接一遍），
        // 一次幾十毫秒到上百毫秒。先前只有 `readChapter` 在 IO，
        // build 留在主執行緒，於是「打開書」的那一下就是卡在這裡：
        // 主執行緒被佔住，連載入中的轉圈都畫不出來，看起來就是一段白屏。
        //
        // `ChapterHtml.build` 是純函式（不碰 Context、不碰 WebView），
        // 搬到 IO 沒有副作用；`loadDataWithBaseURL` 才回到主執行緒呼叫。
        val html =
            withContext(Dispatchers.IO) {
                val content =
                    runCatching { book.readChapter(target) }
                        .getOrElse {
                            // 單章讀壞不該讓整本書打不開：留一個空章佔位，章號仍然對得上。
                            ChapterContent(
                                if (book.metadata.format == BookFormat.ONLINE)
                                    "<p>$chapterError</p>"
                                else "<p></p>",
                                "",
                            )
                        }
                ChapterHtml.build(
                    book = book,
                    content = content,
                    style = currentStyle.value,
                    chapter = target,
                    chapterCount = chapterCount,
                    initialAnchor = anchor,
                    initialFraction = currentFraction.value,
                )
            }
        withContext(Dispatchers.Main.immediate) {
            if (webViewRef.value !== webView) return@withContext
            webView.loadDataWithBaseURL(
                ReaderPaths.ORIGIN + ReaderPaths.chapter(target),
                html,
                "text/html",
                "utf-8",
                null,
            )
        }
    }

    // 只換顏色與字級：改 CSS + textZoom，不重載文件，閱讀位置才不會跳掉。
    LaunchedEffect(webView, style) {
        val view = webView ?: return@LaunchedEffect
        view.setBackgroundColor(argb(style.background))
        if (view.settings.textZoom != style.textScale) {
            // textZoom 會觸發整份文件重排，所以重排完要再量一次頁數。
            view.settings.textZoom = style.textScale
            view.postDelayed(
                {
                    view.evaluateJavascript("window.__reader && window.__reader.repaginate()", null)
                },
                REPAGINATE_DELAY_MS,
            )
        }
        view.evaluateJavascript(
            "window.__reader && window.__reader.setStyle(${JSONObject.quote(style.css())})",
            null,
        )
    }

    // 目錄／書內連結跳章時走這裡。目標章不在 DOM 裡時，腳本會就地換內容；
    // 就在當前章時只是重新定位，不換 DOM。
    LaunchedEffect(webView, locateToken) {
        val view = webView ?: return@LaunchedEffect
        if (locateToken == 0 || locateChapter < 0 || locateChapter >= chapterCount) {
            return@LaunchedEffect
        }
        val jump =
            String.format(
                java.util.Locale.US,
                "window.__reader && window.__reader.goChapter(%d, %.4f)",
                locateChapter,
                locateFraction.coerceIn(0f, 1f),
            )
        if (locateAnchor != null) {
            view.evaluateJavascript(
                "$jump; window.__reader && window.__reader.goAnchor(${JSONObject.quote(locateAnchor)})",
                null,
            )
        } else {
            view.evaluateJavascript(jump, null)
        }
    }
}

/** `ReaderStyle` 給的是 0xRRGGBB，Android 要 ARGB，少了 alpha 會變成全透明。 */
private fun argb(color: Long): Int = (0xFF000000L or (color and 0xFFFFFF)).toInt()

/** 字級變了之後等 WebView 把版面重排完再重新計算頁數。 */
private const val REPAGINATE_DELAY_MS = 90L

// 只載入 App 內建的 assets 與書檔，沒有 INTERNET 權限、沒開 allowFileAccess，
// JS 僅用來跑內附的 markdown-it / MathJax。這條 lint 假設的「遠端內容」前提不成立。
@SuppressLint("SetJavaScriptEnabled")
private fun WebView.configureForReading() {
    val settings = this.settings
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = false
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.loadsImagesAutomatically = true
    settings.blockNetworkImage = false
    settings.cacheMode = WebSettings.LOAD_NO_CACHE
    // 字級是我們自己在 CSS 裡控的，不要讓 WebView 再套一層系統字級／雙擊縮放。
    settings.textZoom = 100
    settings.setSupportZoom(false)
    settings.builtInZoomControls = false
    settings.displayZoomControls = false
    settings.mediaPlaybackRequiresUserGesture = true
    isVerticalScrollBarEnabled = false
    isHorizontalScrollBarEnabled = false
    overScrollMode = WebView.OVER_SCROLL_NEVER
    // 不裝 setOnLongClickListener：長按選取由頁內腳本處理（見 ChapterHtml 的 selection 區塊）。
    // 從前這裡回 true 把長按整個吃掉，等於連選字都起不來。
    // 但原生右鍵選單（開啟連結、儲存圖片）仍要擋掉：它和我們自己的複製／查詞選單會同時出現。
    setOnCreateContextMenuListener { _, _, _ -> }
}

/** 給 WebView 執行緒回呼主執行緒用的一包資料。 */
private class ReaderHooks(
    val chapterError: String,
    val book: Book,
    /** 換章片段要用同一種引號排法，否則章界前後會不一致。 */
    val cornerQuotes: Boolean,
    val onOpenChapter: (Int, String?) -> Unit,
    val onProgress: (Int, Int, Float) -> Unit,
    val onLocation: (Int, Float) -> Unit,
    val onCenterTap: () -> Unit,
    val onLoaded: () -> Unit,
    val onSelection: (ReaderSelection?) -> Unit,
    val onSelectionStart: () -> Unit,
)

/** 頁內腳本呼叫的入口；全部切回主執行緒，才能直接改 Compose 狀態。 */
private class ReaderBridge(private val hooks: State<ReaderHooks>) {

    private val main = Handler(Looper.getMainLooper())

    /**
     * 已經生成好的章節片段。
     *
     * 換章要**同步**回傳給 JS（JS 正在等），而讀 ZIP + 改寫資源路徑是毫秒級但非零， 前後各留幾章的快取就够把「來回翻」的延遲壓到 0。
     *
     * 鍵是「引號排法 + 章號」：切成直角引號之後，先前用彎引號生成的片段不能拿來頂， 否則換章一瞬間又會看到 “”。
     */
    private val fragmentCache = LinkedHashMap<String, String>()

    /** 正在背景生成的章；避免同一章被重複排隊。 */
    private val pending = java.util.Collections.synchronizedSet(HashSet<String>())

    private companion object {
        const val FRAGMENT_CACHE_SIZE = 8
    }

    @JavascriptInterface
    fun onReady() {
        main.post { hooks.value.onLoaded() }
    }

    @JavascriptInterface
    fun onProgress(page: Int, pages: Int, fraction: Float) {
        main.post {
            hooks.value.onProgress(
                page.coerceAtLeast(0),
                pages.coerceAtLeast(1),
                fraction.coerceIn(0f, 1f),
            )
        }
    }

    @JavascriptInterface
    fun onChapter(delta: Int) {
        if (delta == 0) return
        // 換章現在由頁內腳本自己做（就地換內容），正常不會再走到這裡。
        // 留著是為了在日誌裡看見「腳本那邊居然要求換章」這種異常。
        Log.d("ReaderLayout", "onChapter delta=$delta")
    }

    /**
     * 取某一章的內容片段，供頁內腳本換章時塞進 `#__stage`。
     *
     * 這是「整本書一路讀到底」的關鍵：腳本滑到章界時同步向這裡要下一章， 拿到的片段直接換掉 DOM 子樹——沒有 `loadData`、沒有白屏， 也沒有重新解析書的樣式表。
     *
     * 回傳空字串代表這一章取不到（章號越界或解壓失敗），腳本會停住不動。
     *
     * 這裡用 [runBlocking] 是刻意的：`@JavascriptInterface` 跑在 WebView 的 橋接執行緒，JS 正同步等這個回傳，切去別的執行緒只是多一次排隊。
     * 讀一章是幾毫秒的事，加上 [fragmentCache] 之後同一章只做一次。
     */
    @JavascriptInterface
    fun chapterFragment(chapter: Int): String {
        val hooks = hooks.value
        val count = hooks.book.chapterCount
        if (chapter < 0 || chapter >= count) return ""
        val key = cacheKey(chapter, hooks.cornerQuotes)
        synchronized(fragmentCache) {
            fragmentCache[key]?.let {
                return it
            }
        }
        val html = buildFragment(hooks, chapter)
        if (html.isNotEmpty()) synchronized(fragmentCache) { putFragment(key, html) }
        return html
    }

    private fun buildFragment(hooks: ReaderHooks, chapter: Int): String =
        runCatching {
                val content = runBlocking { hooks.book.readChapter(chapter) }
                ChapterHtml.fragment(hooks.book, content, chapter, hooks.cornerQuotes)
            }
            .getOrElse {
                if (hooks.book.metadata.format == BookFormat.ONLINE) "<p>${hooks.chapterError}</p>"
                else ""
            }

    private fun cacheKey(chapter: Int, cornerQuotes: Boolean): String =
        (if (cornerQuotes) "c" else "p") + chapter

    private fun putFragment(key: String, html: String) {
        if (fragmentCache.size >= FRAGMENT_CACHE_SIZE) {
            fragmentCache.keys.firstOrNull()?.let { fragmentCache.remove(it) }
        }
        fragmentCache[key] = html
    }

    /**
     * 背景預取相鄰章。
     *
     * 換章要**同步**回傳，這是唯一會讓「一路滑到底」頓一下的地方。趁讀者還在 當前章時把下一章先做好放進 [fragmentCache]，到章界時就是純記憶體查找。
     * 只在前進方向預取，往回翻時才順手帶上前一章（讀者往回翻的機率低得多）。
     */
    private fun prefetch(hooks: ReaderHooks, chapter: Int) {
        val count = hooks.book.chapterCount
        if (chapter < 0 || chapter >= count) return
        val key = cacheKey(chapter, hooks.cornerQuotes)
        synchronized(fragmentCache) { if (fragmentCache.containsKey(key)) return }
        if (!pending.add(key)) return
        Thread(
                {
                    try {
                        val html = buildFragment(hooks, chapter)
                        if (html.isNotEmpty())
                            synchronized(fragmentCache) { putFragment(key, html) }
                    } finally {
                        pending.remove(key)
                    }
                },
                "reader-prefetch-$chapter",
            )
            .start()
    }

    /**
     * 目前讀到全書第幾章、章內比例。
     *
     * 換章在頁內完成，所以這是「位置事件」而不是「載入事件」—— Compose 那邊拿到它只更新標題與進度，不會重載文件。
     */
    @JavascriptInterface
    fun onLocation(chapter: Int, fraction: Float) {
        main.post { hooks.value.onLocation(chapter, fraction.coerceIn(0f, 1f)) }
        val f = fraction.coerceIn(0f, 1f)
        val h = hooks.value
        prefetch(h, chapter + 1)
        if (f < 0.3f) prefetch(h, chapter - 1)
    }

    @JavascriptInterface
    fun onTap(zone: String?) {
        Log.d("ReaderLayout", "onTap zone=$zone")
        if (zone != "center") return
        main.post { hooks.value.onCenterTap() }
    }

    /**
     * 長按選取的結果。
     *
     * 空字串＝選取被收掉（換章、點空白處、換字級重排）。矩形已換成 WebView 內的實體像素。
     */
    @JavascriptInterface
    fun onSelection(text: String?, left: Float, top: Float, right: Float, bottom: Float) {
        val selected = text?.takeIf { it.isNotBlank() }
        val value = selected?.let { ReaderSelection(it, Rect(left, top, right, bottom)) }
        main.post { hooks.value.onSelection(value) }
    }

    /**
     * 長按成立。
     *
     * 跟 [onSelection] 分開：長按當下要立刻震一下，但選單不能這時就跳出來—— 手指還按著，選單浮在附近會把後續的拖曳事件從 WebView 搶走。
     * 選單等放手（[onSelection] 帶回最終範圍）再畫。
     */
    @JavascriptInterface
    fun onSelectionStart() {
        main.post { hooks.value.onSelectionStart() }
    }

    /**
     * 版面量測值。只寫 log——排版本來就該在真實 WebView 裡量， 出問題時 `adb logcat -s ReaderLayout` 就能看到實際欄寬、欄距、頁數，
     * 不必靠截圖反推。
     */
    @JavascriptInterface
    fun onMetrics(json: String?) {
        if (json.isNullOrEmpty()) return
        Log.d("ReaderLayout", json)
    }
}

/**
 * 只認得自己人：書內資源回內容，其餘一律擋掉。
 *
 * 這一層同時是安全邊界——書裡若有遠端圖片或追蹤像素，會在發出去之前就被拒絕， 使用者看書的過程不會有任何連外流量。
 *
 * 抽成獨立類別是為了讓儀器測試能直接餵真的 URL 進驗證（WebView 的攔截行為 只有真機跑得出來）。
 */
internal class ReaderResourceHandler(
    book: Book,
    /** 字型檔名的內容；由呼叫端提供，這一層不碰檔案系統。 */
    private val fontBytes: (String) -> ByteArray? = { null },
) {

    private val cache = ResourceCache(book)

    fun response(url: android.net.Uri): WebResourceResponse? {
        if (url.host != ReaderPaths.HOST) {
            return empty(403, "Blocked")
        }
        ReaderPaths.fontNameFromPath(url.path.orEmpty())?.let { name ->
            val bytes = fontBytes(name) ?: return empty(404, "Not Found")
            val mime = if (name.endsWith(".otf", ignoreCase = true)) "font/otf" else "font/ttf"
            return WebResourceResponse(
                mime,
                null,
                200,
                "OK",
                mapOf("Cache-Control" to "no-store"),
                ByteArrayInputStream(bytes),
            )
        }
        val key =
            ReaderPaths.resourceKeyFromPath(url.path.orEmpty()) ?: return empty(404, "Not Found")
        val resource = cache.get(key) ?: return empty(404, "Not Found")
        return WebResourceResponse(
            resource.mime,
            null,
            200,
            "OK",
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream(resource.bytes),
        )
    }

    private fun empty(code: Int, message: String) =
        WebResourceResponse(
            "text/plain",
            "utf-8",
            code,
            message,
            emptyMap(),
            ByteArrayInputStream(ByteArray(0)),
        )
}

private class ReaderClient(
    private val context: Context,
    private val hooks: State<ReaderHooks>,
    private val handler: ReaderResourceHandler,
) : WebViewClient() {

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? {
        // 主文件是 loadDataWithBaseURL 塞進來的，不走網路，這裡攔不到也不必攔。
        if (request.isForMainFrame) return null
        return handler.response(request.url)
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url
        if (url.host == ReaderPaths.HOST) {
            val target = ReaderPaths.chapterFromPath(url.path.orEmpty()) ?: return false
            hooks.value.onOpenChapter(target, url.fragment)
            return true
        }
        if (url.scheme == "http" || url.scheme == "https") {
            // 書裡的超連結指向別人的網站，交給瀏覽器，不在閱讀器裡開。
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
        return true
    }

    private fun empty(code: Int, message: String) =
        WebResourceResponse(
            "text/plain",
            "utf-8",
            code,
            message,
            emptyMap(),
            ByteArrayInputStream(ByteArray(0)),
        )
}

/**
 * 資源快取。
 *
 * 同一章的圖片、字型會被反覆請求（重排、換主題都會重畫），每次都回 ZIP 裡挖一次 太浪費；但也不能無限存——漫畫 EPUB 一本就幾百 MB，所以按位元組數封頂。
 */
internal class ResourceCache(private val book: Book) {

    private val entries =
        object : LinkedHashMap<String, BookResource>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BookResource>) =
                false
        }

    private var bytes = 0L

    /**
     * 這裡用 [runBlocking] 是刻意的：`shouldInterceptRequest` 跑在 WebView 自己的 背景執行緒，本來就該同步回答，切去別的執行緒只是多一次排隊。
     */
    @Synchronized
    fun get(key: String): BookResource? {
        entries[key]?.let {
            return it
        }
        val resource =
            runCatching { runBlocking { book.readResource(key) } }.getOrNull() ?: return null
        entries[key] = resource
        bytes += resource.bytes.size
        trim()
        return resource
    }

    private fun trim() {
        val iterator = entries.entries.iterator()
        while (bytes > MAX_BYTES && iterator.hasNext()) {
            val entry = iterator.next()
            bytes -= entry.value.bytes.size
            iterator.remove()
        }
    }

    private companion object {
        const val MAX_BYTES = 12L * 1024 * 1024
    }
}

/** bounds 是選取文字在 WebView 可見範圍內的外框，單位為實體像素。 */
data class ReaderSelection(val text: String, val bounds: Rect)

/**
 * 把「收掉選取／全選／讀取全文」三個動作接到目前的 WebView 上。
 *
 * 為什麼要這個小物件：選單畫在 Compose 裡，動作卻要打在頁內腳本上。 把 evaluateJavascript 藏在這裡，ReaderScreen 就不必持有 WebView，
 * 也不會在換書、轉向時拿到已經 destroy 的舊 view。
 */
class ReaderSelectionController {

    private var clearImpl: (() -> Unit)? = null
    private var selectAllImpl: (() -> Unit)? = null
    private var readTextImpl: (((String?) -> Unit) -> Unit)? = null
    private var attachedView: WebView? = null

    internal fun attach(view: WebView) {
        attachedView = view
        clearImpl = {
            view.evaluateJavascript("window.__reader && window.__reader.clearSelection()", null)
        }
        selectAllImpl = {
            view.evaluateJavascript("window.__reader && window.__reader.selectAll()", null)
        }
        readTextImpl = { onResult ->
            view.evaluateJavascript("window.__reader && window.__reader.selectionText()") { raw ->
                // evaluateJavascript 回的是 JSON 字串（含引號與轉義），交給 JSONTokener 還原。
                val text =
                    if (raw.isNullOrBlank() || raw == "null") {
                        null
                    } else {
                        runCatching { org.json.JSONTokener(raw).nextValue() as? String }.getOrNull()
                    }
                onResult(text)
            }
        }
    }

    /**
     * 只清掉「還是這一個 view」的接線。
     *
     * 換書時舊 AndroidView 的 onRelease 可能比新 view 的 attach 晚一步跑； 無條件清空會把剛接好的新 view 一起斷掉，選取選單就再也沒有反應。
     */
    internal fun detach(view: WebView) {
        if (attachedView !== view) return
        attachedView = null
        clearImpl = null
        selectAllImpl = null
        readTextImpl = null
    }

    fun clear() {
        clearImpl?.invoke()
    }

    fun selectAll() {
        selectAllImpl?.invoke()
    }

    /** 讀取完整選取文字；沒有選取或頁面已釋放時回 null。 */
    fun readText(onResult: (String?) -> Unit) {
        val impl = readTextImpl
        if (impl == null) onResult(null) else impl(onResult)
    }
}
