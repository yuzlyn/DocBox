package com.yuzlyn.mdeditor.ui.preview

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.yuzlyn.mdeditor.data.preview.PreviewConfig
import com.yuzlyn.mdeditor.data.preview.PreviewPalette
import com.yuzlyn.mdeditor.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.theme.MochiTheme

private const val PREVIEW_URL = "file:///android_asset/preview/preview.html"
private const val TAG = "MDEditor_Preview"

private fun jsString(value: String): String =
    JSONObject.quote(value).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")

private fun PreviewConfig.toJs(): String =
    JSONObject()
        .apply {
            put("flavor", flavor.name)
            put("showToc", showToc)
            put("syntaxHighlight", syntaxHighlight)
            put("headingAnchors", headingAnchors)
            put("math", math)
        }
        .toString()

internal class PreviewBridge(private val notifyReady: () -> Unit) {
    @JavascriptInterface
    fun onReady() {
        notifyReady()
    }

    @JavascriptInterface
    fun onError(message: String) {
        Log.e(TAG, message)
    }
}

private class PreviewClipboard(private val context: Context) {
    @JavascriptInterface
    fun copy(text: String) {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText("Markdown code", text))
    }
}

/**
 * 掛上兩個 JS 橋接。
 *
 * 為什麼要抽成獨立函式：直接寫在 `WebView(ctx).apply { }` 裡時，`bridge` 與 `clipboard` 是被外層 lambda 捕獲的變數，lint
 * 的型別解析會退化成泛型 `T`，於是誤報 `JavascriptInterface`「沒有任何方法標註解」。走參數傳進來後型別可解析， 這個檢查就能繼續守著——橋接物件少標一個
 * `@JavascriptInterface`，方法在 API 17+ 會直接對 JS 隱形，功能靜默失效，值得留一道防線。
 */
private fun WebView.installJsBridges(bridge: PreviewBridge, clipboard: PreviewClipboard) {
    addJavascriptInterface(bridge, "PreviewBridge")
    addJavascriptInterface(clipboard, "AndroidClipboard")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MarkdownPreview(
    markdown: String,
    config: PreviewConfig,
    palette: PreviewPalette,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    noteUri: String? = null,
    readmeLanguage: String? = null,
    readmeTopInset: Dp = 0.dp,
    onScrollY: ((Int) -> Unit)? = null,
    onOpenLink: ((Uri) -> Boolean)? = null,
) {
    val context = LocalContext.current
    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    val readyState = remember { mutableStateOf(false) }
    // 型別要寫出來：`remember { }` 的推導結果在 lint 的型別解析裡會退化成泛型 T，
    // 於是 addJavascriptInterface 被誤判成「介面方法沒標 @JavascriptInterface」。
    val clipboard: PreviewClipboard = remember { PreviewClipboard(context.applicationContext) }
    // JS 在背景執行緒通知就緒。離開預覽時，Compose 會取消待執行的回呼。
    val scope = rememberCoroutineScope()
    val bridge: PreviewBridge =
        remember(scope) { PreviewBridge { scope.launch { readyState.value = true } } }
    // 相對圖片路徑（images/xxx.jpg）要回到筆記所在資料夾去撈，這裡準備好解析器。
    val imageLoader = remember(noteUri) { AttachmentWebLoader(context, noteUri) }
    val currentImageLoader = rememberUpdatedState(imageLoader)
    val currentOpenLink = rememberUpdatedState(onOpenLink)
    val currentScrollY = rememberUpdatedState(onScrollY)

    fun inject(webView: WebView?) {
        webView ?: return
        if (readmeLanguage != null) {
            webView.evaluateJavascript(
                "document.documentElement.classList.add('readme'); document.documentElement.lang = ${jsString(readmeLanguage)}",
                null,
            )
        }
        webView.evaluateJavascript("window.applyTheme(${jsString(palette.cssVariables)})", null)
        webView.evaluateJavascript("window.applyConfig(${config.toJs()})", null)
        webView.evaluateJavascript("window.updateMarkdown(${jsString(markdown)})", null)
        // 一定排在 updateMarkdown 之後：換章節點是渲染時新建的，先開開關再渲染等於白做。
        webView.evaluateJavascript("window.setCornerQuotes(${config.cornerQuotes})", null)
        // 直排要在內容渲染後才量得到寬度，交由頁面內的 setVertical 處理捲動起點。
        webView.evaluateJavascript("window.setVertical($vertical)", null)
    }

    LaunchedEffect(Unit) {
        delay(3500)
        readyState.value = true
    }

    Box(modifier = modifier.background(MochiTheme.colorScheme.surface)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewRef.value = this
                    if (readmeLanguage != null) {
                        setOnScrollChangeListener { _, _, y, _, _ ->
                            currentScrollY.value?.invoke(y)
                        }
                    }
                    setBackgroundColor(palette.surfaceArgb)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = true
                        allowContentAccess = false
                        blockNetworkLoads = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                        useWideViewPort = false
                        loadWithOverviewMode = false
                        setSupportZoom(false)
                        builtInZoomControls = false
                        displayZoomControls = false
                        mediaPlaybackRequiresUserGesture = true
                    }
                    installJsBridges(bridge, clipboard)
                    webViewClient =
                        object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest,
                            ): WebResourceResponse? =
                                currentImageLoader.value?.intercept(request.url)

                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest,
                            ): Boolean {
                                val uri: Uri = request.url
                                if (
                                    request.isForMainFrame &&
                                        currentOpenLink.value?.invoke(uri) == true
                                )
                                    return true
                                if (uri.scheme in setOf("http", "https", "mailto")) {
                                    runCatching {
                                        ctx.startActivity(
                                            Intent(Intent.ACTION_VIEW, uri)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                                return true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                readyState.value = true
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                Log.e(TAG, "webview error: ${error?.description}")
                                readyState.value = true
                            }
                        }
                    loadUrl("$PREVIEW_URL#bg=${Uri.encode(palette.surfaceHex)}")
                }
            },
            onRelease = { view ->
                webViewRef.value = null
                view.destroy()
            },
            update = {},
        )

        if (!readyState.value) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MochiProgressRing(progress = null, modifier = Modifier.size(Space.s600))
            }
        }
    }

    // 說明頁把留白放在網頁裡，讓第一段文字隨頂欄一起捲走。
    LaunchedEffect(readyState.value, readmeTopInset, readmeLanguage) {
        if (readyState.value && readmeLanguage != null) {
            webViewRef.value?.evaluateJavascript(
                "document.body.style.paddingTop = '${readmeTopInset.value}px'",
                null,
            )
        }
    }

    LaunchedEffect(readmeLanguage) { if (readmeLanguage != null) webViewRef.value?.scrollTo(0, 0) }

    LaunchedEffect(readyState.value, markdown, config, palette, vertical) {
        if (!readyState.value) return@LaunchedEffect
        delay(120)
        inject(webViewRef.value)
    }
}
