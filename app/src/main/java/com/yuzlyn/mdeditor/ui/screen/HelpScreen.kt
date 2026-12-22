package com.yuzlyn.mdeditor.ui.screen

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import com.yuzlyn.mdeditor.data.preview.PreviewConfig
import com.yuzlyn.mdeditor.data.preview.rememberPreviewPalette
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.update.InstalledApp
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.i18n.AUTHOR_GITHUB_URL
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.PROJECT_REPO_URL
import com.yuzlyn.mdeditor.ui.i18n.Readme
import com.yuzlyn.mdeditor.ui.i18n.appStrings
import com.yuzlyn.mdeditor.ui.i18n.helpDoc
import com.yuzlyn.mdeditor.ui.preview.MarkdownPreview
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HelpScreen(language: AppLanguage, onBack: () -> Unit, onOpenAuthor: () -> Unit = {}) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val config = remember { PreviewConfig(showToc = false, math = false, cornerQuotes = false) }
    val palette = rememberPreviewPalette(config)
    val initial = Readme.forLanguage(language)
    var selected by rememberSaveable(initial) { mutableStateOf(initial) }
    val readme = selected

    var scrollY by remember(readme) { mutableIntStateOf(0) }
    AppScaffold(
        scrollOffset = { scrollY },
        title = strings.help,
        navigationIcon = { BackNavigationIcon(onBack = onBack, description = strings.back) },
    ) { topInset ->
        val markdown by
            produceState("", readme, context) {
                value =
                    withContext(Dispatchers.IO) {
                        val source =
                            try {
                                context.assets
                                    .open("preview/${readme.fileName}")
                                    .bufferedReader()
                                    .use { it.readText() }
                            } catch (_: IOException) {
                                "[${readme.fileName}]($PROJECT_REPO_URL/blob/main/${readme.fileName})"
                            }
                        val appName = readme.language.appStrings().appName
                        readme.language
                            .helpDoc()
                            .renderReadme(
                                source,
                                "$appName ${InstalledApp.versionName(context)}".trim(),
                            )
                    }
            }
        MarkdownPreview(
            markdown = markdown,
            config = config,
            palette = palette,
            modifier = Modifier.fillMaxSize(),
            readmeTopInset = topInset,
            onScrollY = { scrollY = it },
            readmeLanguage = readme.language.tag,
            onOpenLink = { uri ->
                when {
                    uri.toString() == AUTHOR_GITHUB_URL -> {
                        onOpenAuthor()
                        true
                    }
                    uri.scheme == "file" &&
                        uri.path?.startsWith("/android_asset/preview/") == true -> {
                        val path = uri.path.orEmpty().removePrefix("/android_asset/preview/")
                        val other = Readme.entries.find { it.fileName == path }
                        if (other != null) {
                            selected = other
                        } else if (path != "preview.html") {
                            val kind = if (path.endsWith('/')) "tree" else "blob"
                            runCatching { uriHandler.openUri("$PROJECT_REPO_URL/$kind/main/$path") }
                        }
                        true
                    }
                    else -> false
                }
            },
        )
    }
}
