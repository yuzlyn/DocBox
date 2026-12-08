package com.yuzlyn.mdeditor.ui.screen

import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import ui.feice.mochi.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.update.InstalledApp
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.PROJECT_REPO_URL
import com.yuzlyn.mdeditor.ui.i18n.helpDoc
import com.yuzlyn.mdeditor.ui.component.Appear
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.AppScaffold
import com.yuzlyn.mdeditor.ui.theme.AppText
import com.yuzlyn.mdeditor.ui.theme.AppText

/**
 * 說明頁：把 README 直接放進 App，依當前語言顯示，頁尾附專案倉庫與作者 GitHub。
 */
@Composable
fun HelpScreen(
    language: AppLanguage,
    onBack: () -> Unit,
    /** 作者那一列改成本地頁面，不再直接跳出去瀏覽器。 */
    onOpenAuthor: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val doc = remember(language) { language.helpDoc() }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val versionName = remember(context) { InstalledApp.versionName(context) }

    // `AppScaffold` 的 `title` 是 `String`（頂欄字級由它自己套 titleLarge），
    // 不再像 M3 `TopAppBar` 那樣收一個 title composable；內距仍由 content 的
    // `innerPadding` 決定，所以下面的 `Modifier.padding(innerPadding)` 原樣保留，
    // 內文的起始座標與改版前一致。
    AppScaffold(title = strings.help,navigationIcon = {
                    BackNavigationIcon(onBack = onBack, description = strings.back)
                },containerColor = MochiTheme.colorScheme.surface) { innerPadding ->
        ConstrainedContent(
            maxWidth = 720.dp,
            modifier = Modifier.padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    // 系統手勢列：innerPadding 不含底部，補上才不會讓最後一段壓在小白條下。
                    .navigationBarsPadding()
                    .padding(horizontal = Space.s200, vertical = Space.s200),
                verticalArrangement = Arrangement.spacedBy(Space.s400)
            ) {
                // 說明頁是一篇長文，不是功能清單：標題只留應用名，其餘一段一段讀。
                // 段落間距 16dp、區塊之間 32dp，眼睛才會把這幾段讀成同一篇文章。
                Text(
                    text = strings.appName,
                    style = MochiTheme.textStyles.headlineMedium,
                    color = MochiTheme.colorScheme.onSurface
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Space.s200)
                ) {
                    doc.paragraphs.forEachIndexed { index, paragraph ->
                        Appear(index = index) {
                            Text(
                                text = paragraph,
                                style = MochiTheme.textStyles.bodyMedium,
                                color = MochiTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                SegmentedListGroup(
                    title = doc.linksTitle,
                    rows = listOf(
                        SettingsRow(
                            icon = AppIcons.Link,
                            title = doc.repoLabel,
                            subtitle = PROJECT_REPO_URL,
                            onClick = { uriHandler.openUri(PROJECT_REPO_URL) }
                        ),
                        SettingsRow(
                            icon = AppIcons.Person,
                            title = doc.githubLabel,
                            subtitle = strings.authorRole,
                            onClick = onOpenAuthor
                        )
                    )
                )

                // 授權署名：CC BY 4.0 要求保留姓名與 DOI，所以即使這一頁不再列功能，
                // 這一行也不能跟著刪。壓成 labelSmall，讀起來是註腳而不是正文。
                Text(
                    text = doc.credit,
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant
                )

                // 更新檢查的邊界說明：與版本號排在同一段小字裡，
                // 讓「這個程式會連到哪裡」和「你現在裝的是哪一版」讀起來是同一件事。
                Text(
                    text = doc.updateNotice,
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant
                )

                // 詞庫的邊界：匯入的是「別人的檔案」，查詞卻不該把選取的字送出去。
                // 和上面那段排在一起，讀者一次看完「會連到哪裡、檔案去哪裡」。
                Text(
                    text = doc.dictionaryNotice,
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant
                )

                // 授權聲明：GPLv3 要求隨程式提供授權資訊；完整條文在 assets/licenses。
                Text(
                    text = doc.licenseNotice,
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant
                )

                // 版號列：Mochi 的 `Text` 沒有 `textAlign`，改走 `AppText`
                // （把 textAlign 併進 TextStyle），置中與整寬的版面與改版前相同。
                AppText(
                    text = listOf(strings.appName, versionName)
                        .filter { it.isNotBlank() }
                        .joinToString(" "),
                    style = MochiTheme.textStyles.bodySmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
