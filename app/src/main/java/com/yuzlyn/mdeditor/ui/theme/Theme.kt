package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.materialkolor.dynamicColorScheme
import com.yuzlyn.mdeditor.data.fonts.FontStore
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.DarkModeOption
import com.yuzlyn.mdeditor.data.settings.ThemeMode
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.appStrings
import ui.feice.mochi.theme.MochiColorScheme
import ui.feice.mochi.theme.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiShapes
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.animateMochiColorScheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme

/**
 * 圓角規格（0/4/8/12/16/20/28/32/48/full），整體取較大一檔。
 *
 * Mochi 的 `MochiShapes` 有 9 個槽位且全部有預設值。這裡只覆寫舊版 `AppShapes` 真正用到、
 * 而且數值不同的四個：M3 的 extraSmall 4 / small 8 與 Mochi 預設 4 / 8 相同，不必寫；
 * medium 舊版 16（Mochi 12）、large 舊版 20（Mochi 16）、extraLarge 舊版 32（Mochi 28）。
 * 保留原本 16/20/32 這組數值，是為了讓既有版面在換庫之後維持同一個視覺尺寸。
 *
 * 半徑一律走 Mochi 的 `MochiRoundedRectangle`（G2 連續曲率），不要用 `RoundedCornerShape`——
 * Mochi 的形狀語義是連續曲率，混用兩種圓角在放大檢視下接邊會不對。
 */
val AppShapes = MochiShapes(
    extraSmall = MochiRoundedRectangle(4.dp),
    small = MochiRoundedRectangle(8.dp),
    medium = MochiRoundedRectangle(16.dp),
    large = MochiRoundedRectangle(20.dp),
    extraLarge = MochiRoundedRectangle(32.dp)
)

/**
 * 依 noteFont 設定值取得筆記內容字體；"system" 或空代表使用系統字體（回傳 null）。
 *
 * 字型檔已經從 `assets/fonts` 搬到 `filesDir/fonts`（使用者可以自己匯入、刪除），
 * 所以這裡不再走 AssetManager，而是直接讀檔案。檔案被刪掉時回傳 null，
 * 而不是拋例外——設定值留著舊檔名是正常的，不該讓整頁打不開。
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
fun MDEditorTheme(
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (settings.darkMode) {
        DarkModeOption.FOLLOW_SYSTEM -> systemDark
        DarkModeOption.DARK -> true
        DarkModeOption.LIGHT -> false
    }

    // MONET：Android 12+ 用系統壁紙動態取色；取色失敗時退回種子色派生（參考 PixelPlayer）。
    // 取色是普通函數（讀系統資源 + 建整套 ColorScheme），不 remember 的話每次 settings
    // 變動都會重算，改個筆記背景色也付這筆成本，正好和彈窗收合動畫搶同一幀。
    //
    // 這裡刻意仍然用 material3 的 `dynamicLightColorScheme` 取「壁紙主色」，
    // 但**只把它當種子色**：Mochi 自己的 Monet（ColorSchemeMode.Monet*）是讀
    // `system_accent1_500`，與 wallpaper 派生的全套 tone 不是同一條路徑，
    // 直接換過去會讓既有使用者「換一張壁紙、App 主色卻沒換」。
    // 用同一顆壁紙主色當 keyColor 交給 Mochi 派生，才是把莫奈觀感原樣搬過來。
    val monetSeed = if (
        settings.themeMode == ThemeMode.MONET &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    ) {
        remember(context, darkTheme) {
            runCatching {
                val scheme = if (darkTheme) {
                    androidx.compose.material3.dynamicDarkColorScheme(context)
                } else {
                    androidx.compose.material3.dynamicLightColorScheme(context)
                }
                scheme.primary
            }.getOrNull()
        }
    } else {
        null
    }

    val seedColor = monetSeed ?: Color(settings.seedColor.argb)

    // CUSTOM_SEED / 低版本 / MONET 取色失敗：標準 M3 TonalSpot（中性色表面），默認對比度。
    // Mochi 的 light/darkColorScheme 內部有 64 筆 LRU 快取，重複呼叫不會重算 HCT，
    // 但外層仍包 remember，避免每次重組都做一次 key 比對與查表。
    val baseScheme: MochiColorScheme = remember(seedColor, darkTheme) {
        if (darkTheme) darkColorScheme(seedColor) else lightColorScheme(seedColor)
    }

    // 深色方案把表面家族整體抬一階（見 DarkSurfaces.kt）：M3 原本的表面階梯在近黑底上
    // 只差 4 個 tone，卡片會和頁面糊在一起。函數自己判斷明暗，亮色方案原樣返回。
    val colorScheme = remember(baseScheme) { baseScheme.liftDarkSurfaces() }

    // 顏色切換用 Mochi 的 Oklab 過場（預設 420ms），與整個 App 的動效語義一致；
    // 關閉系統動畫時 Mochi 會自己退化為直接切換，不必在這裡再判斷一次。
    // 保留 M3 原始 surfaceContainer 色階：背景、卡片、對話框需要不同層級，
    // 不可把多個 container 全域改成同一色，否則亮暗與對比模式都失去層次。

    // 設定裡存的可能是「跟隨系統」：那一刻才換算成實際語種，換了系統語言就跟著換。
    // 除了語言設定，系統語系本身也要當 key——設定沒動、只是系統語言變了，畫面也得重組。
    val systemLocale = LocalConfiguration.current.locales[0]
    val strings = remember(settings.language, systemLocale) {
        settings.language.resolved().appStrings()
    }

    // 系統列圖示明暗由 MochiTheme 自己接管（systemBarAppearance 預設 true，
    // 走 MochiSystemBarsEffect）。原本這裡那段 WindowInsetsControllerCompat 必須拿掉，
    // 否則兩邊會互相覆蓋，而 Mochi 那份還會把「全螢幕深色浮層」的情況一起算進去。
    CompositionLocalProvider(LocalAppStrings provides strings) {
        MochiTheme(
            colors = animateMochiColorScheme(colorScheme),
            textStyles = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
