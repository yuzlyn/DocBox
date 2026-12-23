package com.yuzlyn.mdeditor.data.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.yuzlyn.mdeditor.data.book.ReaderMode
import com.yuzlyn.mdeditor.data.book.ReadingTheme
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences.Companion.MAX_LINE_HEIGHT_TENTHS
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences.Companion.MAX_TEXT_SCALE
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences.Companion.MIN_LINE_HEIGHT_TENTHS
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences.Companion.MIN_TEXT_SCALE
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences.Companion.marginRange

/** 閱讀器只拿到目前這本書、這個方向的設定。 */
data class ReaderSettings(
    val vertical: Boolean,
    val font: String,
    val theme: ReadingTheme,
    val mode: ReaderMode,
    val textScale: Int,
    val lineHeightTenths: Int,
    val margin: Int,
    val cornerQuotes: Boolean,
    val pdfRightToLeft: Boolean = false,
) {
    val lineHeight
        get() = lineHeightTenths / 10f
}

internal fun AppSettings.readerDefaults(pdf: Boolean) =
    ReaderSettings(
        vertical = !pdf && readerVertical,
        font = readerFont,
        theme = readingTheme,
        mode = if (pdf) pdfMode else readingMode,
        textScale = readerTextScale,
        lineHeightTenths = readerLineHeightTenths,
        margin = if (pdf) pdfMargin else readerMargin,
        cornerQuotes = readerCornerQuotes,
        pdfRightToLeft = pdf && pdfRightToLeft,
    )

/** 書庫、搜尋、統計都使用同一個書籍 URI。同名書或相同中繼資料仍可分開設定。 */
internal class BookReaderPreferences(uri: String, private val pdf: Boolean = false) {
    companion object {
        fun forgetFont(values: MutablePreferences, fileName: String) {
            for ((key, value) in values.asMap().toList()) {
                if (
                    value == fileName && key.name.startsWith("book/") && key.name.endsWith("/font")
                ) {
                    values.remove(key)
                }
            }
        }
    }

    private val pdfRightToLeft = booleanPreferencesKey("book/$uri/pdfRightToLeft")
    private val direction = booleanPreferencesKey("book/$uri/direction")
    private val horizontal = Layout("book/$uri/horizontal")
    private val vertical = Layout("book/$uri/vertical")

    private class Layout(prefix: String) {
        val font = stringPreferencesKey("$prefix/font")
        val theme = stringPreferencesKey("$prefix/theme")
        val mode = stringPreferencesKey("$prefix/mode")
        val scale = intPreferencesKey("$prefix/scale")
        val height = intPreferencesKey("$prefix/height")
        val margin = intPreferencesKey("$prefix/margin")
        val quotes = booleanPreferencesKey("$prefix/quotes")
    }

    private fun layout(isVertical: Boolean) = if (isVertical) vertical else horizontal

    fun read(values: Preferences, defaults: AppSettings): ReaderSettings {
        val initial = defaults.readerDefaults(pdf)
        val isVertical = !pdf && (values[direction] ?: initial.vertical)
        val keys = layout(isVertical)
        // 舊版只存一組翻頁方式。保留當時的方向，另一個方向首次使用自己的預設。
        val mode =
            values[keys.mode]?.let(ReaderMode::fromId)
                ?: when {
                    isVertical == initial.vertical -> initial.mode
                    isVertical -> ReaderMode.defaultFor(true)
                    else -> ReaderMode.PAGED
                }
        return ReaderSettings(
            vertical = isVertical,
            font = values[keys.font] ?: initial.font,
            theme = values[keys.theme]?.let(ReadingTheme::fromId) ?: initial.theme,
            mode =
                if (isVertical && mode == ReaderMode.SCROLL_VERTICAL) ReaderMode.SCROLL_HORIZONTAL
                else mode,
            textScale = values[keys.scale] ?: initial.textScale,
            lineHeightTenths = values[keys.height] ?: initial.lineHeightTenths,
            margin = values[keys.margin] ?: initial.margin,
            cornerQuotes = values[keys.quotes] ?: initial.cornerQuotes,
            pdfRightToLeft = pdf && (values[pdfRightToLeft] ?: initial.pdfRightToLeft),
        )
    }

    fun write(values: MutablePreferences, current: ReaderSettings, next: ReaderSettings) {
        if (pdf && next.pdfRightToLeft != current.pdfRightToLeft)
            values[pdfRightToLeft] = next.pdfRightToLeft
        if (next.vertical != current.vertical) {
            values[direction] = next.vertical
            return
        }
        val keys = layout(current.vertical)
        // 只存明確改過的欄位，其餘繼續跟隨預設（例如設定頁的閱讀字型）。
        if (next.font != current.font) values[keys.font] = next.font
        if (next.theme != current.theme) values[keys.theme] = next.theme.id
        if (next.mode != current.mode) values[keys.mode] = next.mode.id
        if (next.textScale != current.textScale)
            values[keys.scale] = next.textScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
        if (next.lineHeightTenths != current.lineHeightTenths) {
            values[keys.height] =
                next.lineHeightTenths.coerceIn(MIN_LINE_HEIGHT_TENTHS, MAX_LINE_HEIGHT_TENTHS)
        }
        if (next.margin != current.margin)
            values[keys.margin] = next.margin.coerceIn(marginRange(pdf))
        if (next.cornerQuotes != current.cornerQuotes) values[keys.quotes] = next.cornerQuotes
    }
}
