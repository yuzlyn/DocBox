package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import ui.feice.mochi.theme.LocalContentColor
import ui.feice.mochi.theme.LocalTextStyle

/**
 * `Text` 的替代，多接受 `fontWeight` 與 `textAlign`。
 *
 * Mochi 的 `Text`（`ui.feice.mochi.basic.Text`）只有
 * `text / modifier / color / style / maxLines / overflow / softWrap / minFontScale`，
 * 沒有 `fontWeight` 與 `textAlign`。而本專案有多處
 * `AppText(` 與居中的說明文字，
 * 這些都不是「換個元件就好」的事：`fontWeight` 決定標題與正文的粗細對比，
 * `textAlign` 決定段落是齊左還是居中。少了它們，排版真的會變。
 *
 * 做法是把這兩個參數**併進 `TextStyle`**（`style.copy(fontWeight = …, textAlign = …)`），
 * 再交給 `BasicText` 繪製。字級、行高、字距、顏色全部沿用 Mochi 的 token，
 * 只有這兩個被明確指定的屬性被覆寫——與 M3 的 `Text` 行為一致。
 */
@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
) {
    val resolvedStyle = when {
        fontWeight == null && textAlign == null -> style
        fontWeight == null -> style.copy(textAlign = textAlign!!)
        textAlign == null -> style.copy(fontWeight = fontWeight)
        else -> style.copy(fontWeight = fontWeight, textAlign = textAlign)
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = resolvedStyle,
        color = if (color == Color.Unspecified) LocalContentColor.current else color,
        maxLines = maxLines,
        overflow = overflow,
        softWrap = softWrap,
    )
}
