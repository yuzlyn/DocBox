package com.yuzlyn.mdeditor

import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.core.view.descendants
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.ui.i18n.ZhTwStrings
import com.yuzlyn.mdeditor.ui.screen.HelpScreen
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Rule
import org.junit.Test

class HelpScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun checkPage(script: String) {
        val done = AtomicBoolean()
        compose.waitUntil(timeoutMillis = 12000) {
            if (!done.get())
                compose.runOnUiThread {
                    val root = compose.activity.window.decorView as ViewGroup
                    root.descendants.filterIsInstance<WebView>().firstOrNull()?.evaluateJavascript(
                        script
                    ) {
                        if (it == "true") done.set(true)
                    }
                }
            done.get()
        }
    }

    @Test
    fun packagedArticleRendersOfflineAndKeepsAuthorNavigation() {
        val author = mutableStateOf(false)
        compose.setContent {
            MDEditorTheme(AppSettings(language = AppLanguage.ZH_TW)) {
                if (!author.value)
                    HelpScreen(
                        AppLanguage.ZH_TW,
                        onBack = {},
                        onOpenAuthor = { author.value = true },
                    )
            }
        }
        fun open(href: String) {
            checkPage(
                """(() => {
                const link = document.querySelector('a[href="$href"]');
                if (!link) return false;
                link.click();
                return true;
            })()"""
            )
        }
        fun checkArticle(tag: String, heading: String) {
            checkPage(
                """document.documentElement.lang === '$tag' &&
                document.querySelector('h1')?.textContent.includes('$heading') &&
                document.documentElement.scrollWidth <= innerWidth &&
                !!document.querySelector('table') && !!document.querySelector('pre code') &&
                document.body.innerText.includes('10.5281/zenodo.22467946') &&
                document.images.length > 0 && [...document.images].every(i => i.naturalWidth > 0)"""
            )
        }
        checkArticle("zh-TW", "文書匣子")
        val back = compose.onNodeWithContentDescription(ZhTwStrings.back)
        back.assertIsDisplayed()
        checkPage(
            "parseFloat(getComputedStyle(document.body).paddingTop) > 0 && (scrollTo(0, 360), scrollY > 200)"
        )
        // JavaScript can report the offset before WebView delivers onScrollChange to Compose.
        compose.waitUntil(3000) { !back.isDisplayed() }
        open("README.zh-CN.md")
        checkArticle("zh-CN", "文书匣子")
        checkPage("scrollY === 0")
        compose.waitUntil(3000) { back.isDisplayed() }
        open("README.fr-FR.md")
        checkArticle("fr-FR", "BoîteDoc")
        open("README.md")
        checkArticle("en-US", "DocBox")
        open("https://github.com/yuzlyn")
        compose.waitUntil(3000) { author.value }
        compose.waitUntil(3000) {
            compose.runOnUiThread {
                val root = compose.activity.window.decorView as ViewGroup
                root.descendants.none { it is WebView }
            }
        }
    }
}
