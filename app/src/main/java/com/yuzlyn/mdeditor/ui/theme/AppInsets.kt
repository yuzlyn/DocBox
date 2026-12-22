package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// 系統手勢的可滑動範圍可能比小白條高很多。排版只需要避開實際導覽列與底部缺口。
internal val WindowInsets.Companion.appNavigationBars: WindowInsets
    @Composable get() = appBarInsets(navigationBars, displayCutout)

internal fun appBarInsets(bars: WindowInsets, cutout: WindowInsets) =
    bars.union(cutout.only(WindowInsetsSides.Bottom))

/** 僅供固定操作區使用。捲動容器要把留白放在內容末端。 */
@Composable
internal fun Modifier.appNavigationBarsPadding() =
    windowInsetsPadding(WindowInsets.appNavigationBars)

internal fun scrollInsets(spacing: WindowInsets, bars: WindowInsets, ime: WindowInsets) =
    spacing.union(bars.only(WindowInsetsSides.Bottom).exclude(ime))

/** 外層已避讓左右系統列和鍵盤。底邊沿用設計間距與可見導覽列的較大值，不裁切捲動視窗。 */
@Composable
internal fun appScrollPadding(
    horizontal: Dp = 0.dp,
    top: Dp = horizontal,
    bottom: Dp = horizontal,
): PaddingValues =
    scrollInsets(
            WindowInsets(left = horizontal, top = top, right = horizontal, bottom = bottom),
            WindowInsets.appNavigationBars,
            WindowInsets.ime,
        )
        .asPaddingValues()
