package com.yuzlyn.mdeditor.ui.library

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.core.net.toUri
import com.yuzlyn.mdeditor.data.source.BrowserAction
import com.yuzlyn.mdeditor.ui.component.SearchResultCard
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.screen.SegmentedSettingRow
import com.yuzlyn.mdeditor.ui.screen.SettingPosition
import com.yuzlyn.mdeditor.ui.screen.SettingsRow
import com.yuzlyn.mdeditor.ui.theme.AppIcons

@Composable
internal fun SourceVerificationRow(
    name: String,
    target: String,
    settingPosition: SettingPosition? = null,
    action: BrowserAction? = null,
    onOpened: () -> Unit = {},
    launch: (Intent) -> Unit = LocalContext.current::startActivity,
) {
    val strings = LocalAppStrings.current
    val focus = LocalFocusManager.current
    val uri = remember(target) { target.toUri() }
    var unavailable by remember(target) { mutableStateOf(false) }
    val open = {
        if (settingPosition != null) focus.clearFocus()
        // 不支援 Custom Tabs 的瀏覽器會將 ACTION_VIEW 當成一般的網頁連結。
        val intent =
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .intent
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .setData(uri)
        unavailable =
            try {
                launch(intent)
                false
            } catch (_: ActivityNotFoundException) {
                true
            } catch (_: SecurityException) {
                true
            }
        if (!unavailable) onOpened()
    }
    val label =
        when (action) {
            BrowserAction.Search -> strings.sourceBrowserSearch
            BrowserAction.Home,
            BrowserAction.SignIn -> strings.sourceBrowserHome
            null -> strings.sourceVerifyOpen
        }
    val detail =
        when {
            unavailable -> strings.sourceNoBrowser
            action == BrowserAction.SignIn -> strings.sourceSignInAt(uri.authority.orEmpty())
            action == null -> strings.sourceBrowserOnly
            else -> uri.authority.orEmpty()
        }
    if (settingPosition != null) {
        SegmentedSettingRow(
            settingPosition,
            SettingsRow(AppIcons.Link, label, subtitle = detail, onClick = open),
        )
    } else SearchResultCard(name, detail, action = label, onClick = open)
}
