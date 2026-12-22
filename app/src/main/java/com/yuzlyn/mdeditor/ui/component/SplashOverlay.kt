package com.yuzlyn.mdeditor.ui.component

import android.graphics.drawable.Drawable
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.yuzlyn.mdeditor.data.settings.LauncherGlyph
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

/**
 * 開屏標誌的邊長。
 *
 * Android 12 的起始視窗把自適應圖示畫成 108dp 的 2/3，實測就是 160dp； 這裡用同一個尺寸，系統視窗交棒過來的那一幀不會看到圖示突然放大或縮小。
 */
private val LOGO_SIZE = 160.dp

/**
 * App 自繪的開屏。
 *
 * 系統起始視窗只能用編譯期資源：底色跟不上莫奈取色，圖示也只能是打包時那一顆。 所以真正的開屏由這裡畫——底色是當前 `colorScheme.surface`，標誌是**桌面上那顆圖示**
 * （[LauncherIcon.currentIconBitmap]，字形與配色都跟使用者選的一致）。
 *
 * @param icon 別名圖示的點陣；取不到時退回用 [glyph] 畫在主題 primary 上。
 * @param finish 設為 true 後開始退場，動畫結束回呼 [onFinished]。
 */
@Composable
fun SplashOverlay(
    icon: Drawable?,
    glyph: LauncherGlyph,
    surface: Color,
    finish: Boolean,
    onFinished: () -> Unit,
) {

    val density = LocalDensity.current
    // 別名圖示是自適應圖示（會自帶遮罩），點陣化之後就和桌面上那顆一模一樣。
    // 換算只做一次；取不到就留 null，走下面的退回畫法。
    val bitmap =
        remember(icon, density) {
            icon?.let {
                runCatching {
                        val px = (LOGO_SIZE.value * density.density).toInt()
                        it.toBitmap(px, px).asImageBitmap()
                    }
                    .getOrNull()
            }
        }
    val fade = remember { Animatable(0f) }
    val fadeOut = AppMotion.fastEffects<Float>()
    LaunchedEffect(finish) {
        if (!finish) return@LaunchedEffect
        fade.animateTo(1f, fadeOut)
        onFinished()
    }

    Box(
        modifier =
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = 1f - fade.value }
                .background(surface)
                // 開屏期間不讓點擊穿透到下層：淡出的那幾幀也不該誤觸。
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                }
    ) {
        Box(
            modifier =
                Modifier.align(Alignment.Center)
                    .size(LOGO_SIZE)
                    // 自適應圖示通常已自帶遮罩；再裁一次圓角是為了在沒遮罩的機型上
                    // 也不會露出一塊方形底色。
                    .clip(MochiRoundedRectangle(LOGO_SIZE * 0.22f))
        ) {
            if (bitmap != null) {
                Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
            } else {
                // 別名圖示取不到（極少數：元件被系統停用、圖示解不開）才走這條。
                // 用主題 primary 畫底、字形來自設定，至少亮暗與字形仍是對的。
                Box(
                    modifier =
                        Modifier.fillMaxSize()
                            .clip(MochiRoundedRectangle(LOGO_SIZE * 0.22f))
                            .background(MochiTheme.colorScheme.primary)
                ) {
                    // 這裡畫的是**點陣**（由設定挑選的字形 PNG），不是向量圖示，
                    // 所以不能用 MochiIonicon（它只吃 Ionicons 的名字）；
                    // 改用 Compose 原生的 Image + painterResource，行為與改版前一致。
                    Image(
                        painter = painterResource(glyph.foreground),
                        contentDescription = null,
                        colorFilter =
                            androidx.compose.ui.graphics.ColorFilter.tint(
                                MochiTheme.colorScheme.onPrimary
                            ),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
