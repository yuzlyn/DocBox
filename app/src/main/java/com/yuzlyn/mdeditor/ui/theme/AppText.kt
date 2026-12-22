package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.theme.LocalTextStyle

/**
 * `Text` 的替代，多接受 `fontWeight` 與 `textAlign`。
 *
 * Mochi 的 `Text`（`ui.feice.mochi.basic.Text`）只有 `text / modifier / color / style / maxLines /
 * overflow / softWrap / minFontScale`， 沒有 `fontWeight` 與 `textAlign`。而本專案有多處 `Text(..., fontWeight
 * = FontWeight.SemiBold)` 與居中的說明文字， 這些都不是「換個元件就好」的事：`fontWeight` 決定標題與正文的粗細對比， `textAlign`
 * 決定段落是齊左還是居中。少了它們，排版真的會變。
 *
 * 做法是把這兩個參數**併進 `TextStyle`**（`style.copy(fontWeight = …, textAlign = …)`）， 再交給 Mochi 的 `Text`
 * 繪製。字級、行高、字距、顏色與量測全部沿用 Mochi 的實作， 只有這兩個被明確指定的屬性被覆寫——與 M3 的 `Text` 行為一致。
 *
 * 為什麼不直接呼叫 `BasicText`：Compose 1.12 的 `BasicText` 顏色參數已改成 `ColorProducer`（延遲求值），直接傳 `Color`
 * 會編譯失敗；轉一手反而多一層風險。 委派給 Mochi 的 `Text` 讓「畫字」這件事全 App 只有一條路徑。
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
    val resolvedStyle =
        when {
            fontWeight == null && textAlign == null -> style
            fontWeight == null -> style.copy(textAlign = textAlign!!)
            textAlign == null -> style.copy(fontWeight = fontWeight)
            else -> style.copy(fontWeight = fontWeight, textAlign = textAlign)
        }
    MochiText(
        text = text,
        modifier = modifier,
        color = color,
        style = resolvedStyle,
        maxLines = maxLines,
        overflow = overflow,
        softWrap = softWrap,
    )
}
