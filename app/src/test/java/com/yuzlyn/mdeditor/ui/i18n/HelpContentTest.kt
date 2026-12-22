package com.yuzlyn.mdeditor.ui.i18n

import com.yuzlyn.mdeditor.data.settings.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpContentTest {
    @Test
    fun bundledReadmeFollowsLanguage() {
        assertEquals("README.zh-TW.md", Readme.forLanguage(AppLanguage.ZH_TW).fileName)
        assertEquals("README.zh-CN.md", Readme.forLanguage(AppLanguage.ZH_CN).fileName)
        assertEquals("README.md", Readme.forLanguage(AppLanguage.EN_US).fileName)
        assertEquals("README.fr-FR.md", Readme.forLanguage(AppLanguage.FR_FR).fileName)
    }

    @Test
    fun offlineDocumentPreservesFormattingAndNotices() {
        val body =
            "## Title\n\n![Screenshot](docs/screenshots/example.png)\n\n```sh\n  command\n```"
        val source =
            "# DocBox\n[![API](https://img.shields.io/badge/test)](https://example.com)\n$body"
        for (language in AppLanguage.entries) {
            val doc = language.helpDoc()
            val markdown = doc.renderReadme(source, "DocBox 1.2.3")
            assertTrue(markdown.contains(body))
            assertFalse(markdown.contains("img.shields.io"))
            assertTrue(markdown.contains(PROJECT_REPO_URL))
            assertTrue(markdown.contains(AUTHOR_GITHUB_URL))
            assertTrue(markdown.contains(doc.licenseNotice))
            assertTrue(markdown.contains("10.5281/zenodo.22467946"))
            assertTrue(markdown.trimEnd().endsWith("DocBox 1.2.3"))
        }
    }
}
