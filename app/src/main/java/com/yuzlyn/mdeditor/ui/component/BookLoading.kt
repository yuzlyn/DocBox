package com.yuzlyn.mdeditor.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.yuzlyn.mdeditor.ui.theme.AppCircularProgress
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.Space
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.basic.Text
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

/** 掃描、匯入和開書共用，開始時立即顯示，完成時淡出。 */
@Composable
internal fun BookLoading(
    visible: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    background: Color = MochiTheme.colorScheme.surfaceContainerHigh,
    foreground: Color = MochiTheme.colorScheme.onSurface,
) {
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(AppMotion.fastEffects()),
    ) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AppSurface(color = background, shape = MochiRoundedRectangle(Space.s300)) {
                Column(
                    modifier =
                        Modifier.padding(Space.s300).semantics(mergeDescendants = true) {
                            liveRegion = LiveRegionMode.Polite
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.s150),
                ) {
                    if (!mochiReduceMotion()) AppCircularProgress(size = Space.s500)
                    Text(text = label, color = foreground, style = MochiTheme.textStyles.bodyMedium)
                }
            }
        }
    }
}
