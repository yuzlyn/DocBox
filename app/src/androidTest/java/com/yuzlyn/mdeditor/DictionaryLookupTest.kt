package com.yuzlyn.mdeditor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.ui.reader.DictionaryLookupSheet
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import org.junit.Rule
import org.junit.Test

class DictionaryLookupTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun lookupUsesTheSharedMediumStop() {
        compose.setContent {
            MDEditorTheme {
                DictionaryLookupSheet("回", "zh", onDismiss = {}, onOpenDictionaries = {})
            }
        }
        compose.assertHalfSheetExpands(compose.onAllNodes(hasText("回"))[0])
    }

    @Test
    fun englishSelectionShowsChineseSensesAndUsage() {
        compose.setContent {
            MDEditorTheme(AppSettings(language = AppLanguage.ZH_TW)) {
                DictionaryLookupSheet("Bank,", "en", onDismiss = {}, onOpenDictionaries = {})
            }
        }
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasText("河岸", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("銀行", substring = true).assertIsDisplayed()
        compose.onNodeWithText("河岸", substring = true).assertIsDisplayed()
        compose.onNodeWithText("存款", substring = true).assertIsDisplayed()
    }
}
