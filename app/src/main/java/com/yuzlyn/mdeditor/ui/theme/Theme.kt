package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.fonts.FontStore
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.DarkModeOption
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import com.yuzlyn.mdeditor.ui.component.LocalCaretSettings
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.appStrings
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.effect.overscroll.MochiOverscrollFactory
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiColorScheme
import ui.feice.mochi.theme.MochiShapes
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.animateMochiColorScheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme

internal val appCardShape = MochiRoundedRectangle(Space.s150)

/**
 * 圓角規格（0/4/8/12/16/20/28/32/48/full），整體取較大一檔。
 *
 * Mochi 的 `MochiShapes` 有 9 個槽位且全部有預設值。這裡只覆寫舊版 `AppShapes` 真正用到、 而且數值不同的四個：M3 的 extraSmall 4 /
 * small 8 與 Mochi 預設 4 / 8 相同，不必寫； medium 舊版 16（Mochi 12）、large 舊版 20（Mochi 16）、extraLarge 舊版
 * 32（Mochi 28）。 保留原本 16/20/32 這組數值，是為了讓既有版面在換庫之後維持同一個視覺尺寸。
 *
 * 半徑一律走 Mochi 的 `MochiRoundedRectangle`（G2 連續曲率），不要用 `RoundedCornerShape`—— Mochi
 * 的形狀語義是連續曲率，混用兩種圓角在放大檢視下接邊會不對。
 */
val AppShapes =
    MochiShapes(
        extraSmall = MochiRoundedRectangle(4.dp),
        small = MochiRoundedRectangle(8.dp),
        medium = MochiRoundedRectangle(16.dp),
        large = MochiRoundedRectangle(20.dp),
        extraLarge = MochiRoundedRectangle(32.dp),
    )

/**
 * 依 noteFont 設定值取得筆記內容字體；"system" 或空代表使用系統字體（回傳 null）。
 *
 * 字型檔已經從 `assets/fonts` 搬到 `filesDir/fonts`（使用者可以自己匯入、刪除）， 所以這裡不再走 AssetManager，而是直接讀檔案。檔案被刪掉時回傳
 * null， 而不是拋例外——設定值留著舊檔名是正常的，不該讓整頁打不開。
 */
@Composable
fun noteFontFamily(noteFont: String): FontFamily? {
    val context = LocalContext.current
    return remember(noteFont) {
        if (noteFont == FontStore.SYSTEM || noteFont.isBlank()) {
            null
        } else {
            FontStore.fileOf(context, noteFont)?.let { file ->
                runCatching { FontFamily(Font(file)) }.getOrNull()
            }
        }
    }
}

@Composable
fun MDEditorTheme(settings: AppSettings = AppSettings(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val darkTheme =
        when (settings.darkMode) {
            DarkModeOption.FOLLOW_SYSTEM -> systemDark
            DarkModeOption.DARK -> true
            DarkModeOption.LIGHT -> false
        }

    // MONET：Android 12+ 用系統壁紙派生的主色；取色失敗時退回使用者自選的種子色。
    //
    // 為什麼直接讀 `system_accent1_500` 而不是 material3 的 `dynamicLightColorScheme`：
    // 換到 Mochi 之後整個 UI 層已經不再 import material3，只為了「拿一個主色」把
    // 一整套 M3 ColorScheme 拉回來並不划算——那個函式內部就是在算同一組 system_accent 色。
    // 直接讀這個系統資源，得到的仍是壁紙派生的主色，語義與原本一致。
    //
    // 這顆色**只當種子色**：Mochi 會用它派生整套 tone。Mochi 內建的
    // `ColorSchemeMode.Monet*` 走的是同一條資源路徑，但它的 palette style 固定，
    // 換不過去等於把「使用者自選的配色風格」悄悄改掉，所以在這裡自己取色、自己派生。
    //
    // 讀資源用 `LocalResources.current` 而不是 `LocalContext.current.getColor(...)`：
    // 後者不會因為 Configuration 變更而失效，取到的值可能是舊的
    // （lint 的 `LocalContextGetResourceValueCall` 就是在擋這件事）。
    val resources = LocalResources.current
    val monetSeed =
        if (
            settings.themeMode == ThemeMode.MONET &&
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
        ) {
            remember(resources) {
                runCatching { Color(resources.getColor(android.R.color.system_accent1_500, null)) }
                    .getOrNull()
            }
        } else {
            null
        }

    val seedColor = monetSeed ?: Color(settings.seedColor.argb)

    // CUSTOM_SEED / 低版本 / MONET 取色失敗：標準 M3 TonalSpot（中性色表面），默認對比度。
    // Mochi 的 light/darkColorScheme 內部有 64 筆 LRU 快取，重複呼叫不會重算 HCT，
    // 但外層仍包 remember，避免每次重組都做一次 key 比對與查表。
    val baseScheme: MochiColorScheme =
        remember(seedColor, darkTheme) {
            if (darkTheme) darkColorScheme(seedColor) else lightColorScheme(seedColor)
        }

    // 深色方案把表面家族整體抬一階（見 DarkSurfaces.kt）：M3 原本的表面階梯在近黑底上
    // 只差 4 個 tone，卡片會和頁面糊在一起。函數自己判斷明暗，亮色方案原樣返回。
    val colorScheme =
        remember(baseScheme, settings.themeMode, settings.catAccent) {
            catPalettes[settings.themeMode]?.scheme(settings.catAccent)
                ?: baseScheme.liftDarkSurfaces()
        }

    // 顏色切換用 Mochi 的 Oklab 過場（預設 420ms），與整個 App 的動效語義一致；
    // 關閉系統動畫時 Mochi 會自己退化為直接切換，不必在這裡再判斷一次。
    // 保留 M3 原始 surfaceContainer 色階：背景、卡片、對話框需要不同層級，
    // 不可把多個 container 全域改成同一色，否則亮暗與對比模式都失去層次。

    // 設定裡存的可能是「跟隨系統」：那一刻才換算成實際語種，換了系統語言就跟著換。
    // 除了語言設定，系統語系本身也要當 key——設定沒動、只是系統語言變了，畫面也得重組。
    val systemLocale = LocalConfiguration.current.locales[0]
    val strings =
        remember(settings.language, systemLocale) { settings.language.resolved().appStrings() }

    // 系統列圖示明暗由 MochiTheme 自己接管（systemBarAppearance 預設 true，
    // 走 MochiSystemBarsEffect）。原本這裡那段 WindowInsetsControllerCompat 必須拿掉，
    // 否則兩邊會互相覆蓋，而 Mochi 那份還會把「全螢幕深色浮層」的情況一起算進去。
    val reduce = mochiReduceMotion()
    // 一般捲動以 Mochi 臨界阻尼歸位，減少動態效果時連邊緣拉伸也關閉。
    val overscroll = remember(reduce) { if (reduce) null else MochiOverscrollFactory() }
    CompositionLocalProvider(
        LocalAppStrings provides strings,
        LocalCaretSettings provides settings.caret,
        LocalCatppuccin provides (settings.themeMode in catPalettes),
        LocalOverscrollFactory provides overscroll,
    ) {
        MochiTheme(
            motionScheme = if (reduce) reducedMotion else standardMotion,
            colors = animateMochiColorScheme(colorScheme, animate = !reduce),
            textStyles = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
