package com.yuzlyn.mdeditor.data.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.yuzlyn.mdeditor.data.book.ReaderMode
import com.yuzlyn.mdeditor.data.book.ReadingTheme
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences.Companion.MAX_LINE_HEIGHT_TENTHS
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences.Companion.MAX_MARGIN
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences.Companion.MAX_TEXT_SCALE
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences.Companion.MIN_LINE_HEIGHT_TENTHS
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences.Companion.MIN_MARGIN
import com.yuzlyn.mdeditor.data.settings.AppSettingsPreferences.Companion.MIN_TEXT_SCALE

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
) {
    val lineHeight
        get() = lineHeightTenths / 10f
}

/** 書庫、搜尋、統計都使用同一個書籍 URI。同名書或相同中繼資料仍可分開設定。 */
internal class BookReaderPreferences(uri: String) {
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
        val isVertical = values[direction] ?: defaults.readerVertical
        val keys = layout(isVertical)
        // 舊版只存一組翻頁方式。保留當時的方向，另一個方向首次使用自己的預設。
        val mode =
            values[keys.mode]?.let(ReaderMode::fromId)
                ?: when {
                    isVertical == defaults.readerVertical -> defaults.readingMode
                    isVertical -> ReaderMode.defaultFor(true)
                    else -> ReaderMode.PAGED
                }
        return ReaderSettings(
            vertical = isVertical,
            font = values[keys.font] ?: defaults.readerFont,
            theme = values[keys.theme]?.let(ReadingTheme::fromId) ?: defaults.readingTheme,
            mode =
                if (isVertical && mode == ReaderMode.SCROLL_VERTICAL) ReaderMode.SCROLL_HORIZONTAL
                else mode,
            textScale = values[keys.scale] ?: defaults.readerTextScale,
            lineHeightTenths = values[keys.height] ?: defaults.readerLineHeightTenths,
            margin = values[keys.margin] ?: defaults.readerMargin,
            cornerQuotes = values[keys.quotes] ?: defaults.readerCornerQuotes,
        )
    }

    fun write(values: MutablePreferences, current: ReaderSettings, next: ReaderSettings) {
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
            values[keys.margin] = next.margin.coerceIn(MIN_MARGIN, MAX_MARGIN)
        if (next.cornerQuotes != current.cornerQuotes) values[keys.quotes] = next.cornerQuotes
    }
}
