package com.yuzlyn.mdeditor

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.settings.AppLanguage
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.source.BrowserAction
import com.yuzlyn.mdeditor.data.source.Problem
import com.yuzlyn.mdeditor.data.source.Source
import com.yuzlyn.mdeditor.data.source.SourceError
import com.yuzlyn.mdeditor.data.source.browserLink
import com.yuzlyn.mdeditor.ui.component.SearchResultCard
import com.yuzlyn.mdeditor.ui.i18n.ZhTwStrings
import com.yuzlyn.mdeditor.ui.library.SourceVerificationRow
import com.yuzlyn.mdeditor.ui.library.explain
import com.yuzlyn.mdeditor.ui.screen.SettingPosition
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.MDEditorTheme
import com.yuzlyn.mdeditor.ui.theme.Space
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import ui.feice.mochi.anim.LocalMochiReduceMotion

class SourceVerificationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun signInPageOffersManualVerificationWithoutSubmittingAForm() {
        val home = "https://books.example/"
        val attempts = mutableListOf<Intent>()
        var cleared = 0
        compose.setContent {
            MDEditorTheme(AppSettings(language = AppLanguage.ZH_TW)) {
                SourceVerificationRow(
                    "書源",
                    home,
                    settingPosition = SettingPosition(),
                    onOpened = { cleared++ },
                ) {
                    attempts.add(it)
                    if (attempts.size == 2) throw ActivityNotFoundException()
                }
            }
        }
        compose.onNodeWithText(ZhTwStrings.sourceBrowserOnly).assertIsDisplayed()
        compose.runOnIdle { assertTrue(attempts.isEmpty()) }
        compose.onNodeWithText(ZhTwStrings.sourceVerifyOpen).performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(home, attempts.single().dataString)
            assertEquals(1, cleared)
        }
        compose.onNodeWithText(ZhTwStrings.sourceVerifyOpen).performTouchInput { click() }
        compose.onNodeWithText(ZhTwStrings.sourceNoBrowser).assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, cleared) }
    }

    @Test
    fun signInErrorsDistinguishDenialMissingConfirmationAndVerification() {
        fun message(problem: Problem, status: Int) =
            ZhTwStrings.explain(SourceError(problem, status), signingIn = true)
        assertEquals("${ZhTwStrings.sourceForbidden} · HTTP 403", message(Problem.AUTH, 403))
        assertEquals("${ZhTwStrings.sourceLoginFailed} · HTTP 200", message(Problem.AUTH, 200))
        assertEquals("${ZhTwStrings.sourceLoginRedirect} · HTTP 301", message(Problem.AUTH, 301))
        assertEquals("${ZhTwStrings.sourceLoginRedirect} · HTTP 302", message(Problem.AUTH, 302))
        assertEquals(
            "${ZhTwStrings.sourceLoginSiteChanged} · HTTP 301",
            message(Problem.LOGIN_SITE, 301),
        )
        assertEquals("${ZhTwStrings.sourceVerification} · HTTP 403", message(Problem.VERIFY, 403))
    }

    @Test
    fun browserSearchUsesOnlyTheOriginalSearchOnTap() {
        val search = "https://books.example/s/test?"
        val source = Source("fixture", "書源", "https://books.example/", "{}")
        val link = requireNotNull(source.browserLink(SourceError(Problem.VERIFY, 403, search)))
        val attempts = mutableListOf<Intent>()
        compose.setContent {
            MDEditorTheme(AppSettings(language = AppLanguage.ZH_TW)) {
                SourceVerificationRow(source.name, link.url, action = link.action) {
                    attempts.add(it)
                }
            }
        }
        compose.onNodeWithText("books.example").assertIsDisplayed()
        compose.runOnIdle { assertTrue(attempts.isEmpty()) }
        compose.onNodeWithText(ZhTwStrings.sourceVerifyOpen).assertDoesNotExist()
        compose.onNodeWithText(ZhTwStrings.sourceBrowserSearch).performTouchInput { click() }
        compose.runOnIdle { assertEquals(search, attempts.single().dataString) }
    }

    @Test fun browserCardMatchesBookAndCancelsOnDrag() = checkRoundedBrowserCard(false)

    @Test fun reducedMotionBrowserCardMatchesBookAndCancelsOnDrag() = checkRoundedBrowserCard(true)

    private fun checkRoundedBrowserCard(reduced: Boolean) {
        var opens = 0
        compose.setContent {
            CompositionLocalProvider(LocalMochiReduceMotion provides reduced) {
                MDEditorTheme(AppSettings(language = AppLanguage.ZH_TW)) {
                    AppSurface(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.statusBarsPadding().padding(Space.s200),
                            verticalArrangement = Arrangement.spacedBy(Space.s150),
                        ) {
                            SearchResultCard("一般書名", "作者") {}
                            SourceVerificationRow(
                                "測試書源",
                                "https://books.example/s/test?",
                                action = BrowserAction.Search,
                            ) {
                                opens++
                            }
                        }
                    }
                }
            }
        }
        val book =
            compose.onNodeWithText("一般書名").assertHasClickAction().captureToImage().toPixelMap()
        val row = compose.onNodeWithText(ZhTwStrings.sourceBrowserSearch).assertHasClickAction()
        val link = row.captureToImage().toPixelMap()
        assertEquals(book.width, link.width)
        assertNotEquals(book[2, 2], book[book.width / 2, 5])
        assertEquals(book[2, 2], link[2, 2])
        assertEquals(book[book.width / 2, 5], link[link.width / 2, 5])
        row.performTouchInput { down(center) }
        compose.waitForIdle()
        row.performTouchInput { cancel() }
        compose.runOnIdle { assertEquals(0, opens) }
        row.performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun narrowLargeTextMovesTheBrowserActionBelowTheSite() {
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f)
            ) {
                MDEditorTheme(AppSettings(language = AppLanguage.ZH_TW)) {
                    AppSurface(Modifier.fillMaxSize()) {
                        Column(Modifier.statusBarsPadding().padding(Space.s200).width(288.dp)) {
                            SourceVerificationRow(
                                "測試書源",
                                "https://books.example/s/test?",
                                action = BrowserAction.Search,
                            ) {}
                        }
                    }
                }
            }
        }
        val host =
            compose
                .onNodeWithText("books.example", useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot
        val action =
            compose
                .onNodeWithText(ZhTwStrings.sourceBrowserSearch, useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot
        assertTrue(action.top > host.bottom)
        assertEquals(host.left, action.left, 1f)
        compose.onNodeWithText(ZhTwStrings.sourceBrowserSearch).assertHasClickAction()
    }

    @Test
    fun verificationOpensOnlyOnTapAndHandlesMissingBrowser() {
        val target = "https://books.example/"
        val attempts = mutableListOf<Intent>()
        compose.setContent {
            MDEditorTheme(AppSettings(language = AppLanguage.ZH_TW)) {
                SourceVerificationRow("書源", target, action = BrowserAction.Home) {
                    attempts.add(it)
                    if (attempts.size == 2) throw ActivityNotFoundException()
                }
            }
        }
        compose.onNodeWithText("書源").assertIsDisplayed()
        compose.onNodeWithText("books.example").assertIsDisplayed()
        compose.runOnIdle { assertTrue(attempts.isEmpty()) }
        compose.onNodeWithText(ZhTwStrings.sourceBrowserHome).performClick()
        compose.runOnIdle {
            val intent = attempts.single()
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals(target, intent.dataString)
            assertTrue(intent.hasCategory(Intent.CATEGORY_BROWSABLE))
            assertTrue(intent.hasExtra(CustomTabsIntent.EXTRA_SESSION))
            val headers = intent.getBundleExtra(android.provider.Browser.EXTRA_HEADERS)
            assertTrue(
                headers?.keySet().orEmpty().all { it.equals("Accept-Language", ignoreCase = true) }
            )
        }
        compose.onNodeWithText(ZhTwStrings.sourceBrowserHome).performClick()
        compose.onNodeWithText(ZhTwStrings.sourceNoBrowser).assertIsDisplayed()
    }
}
