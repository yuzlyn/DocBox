package com.yuzlyn.mdeditor.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import ui.feice.mochi.theme.MochiColorScheme

/**
 * 深色方案裡的「表面」色階整體往上抬。
 *
 * 為什麼要抬：M3 深色方案的表面家族是 tone 4 / 6 / 10 / 12 / 17 / 22，
 * 這條階梯在**純黑背景**上幾乎看不出來——筆記卡片（surfaceContainerLow，tone 10）
 * 與頁面底色（surface，tone 6）只差 4 個色階，實機上像同一塊黑。
 * 使用者的實際反饋就是「卡片顏色暗了、跟背景糊在一起」。
 *
 * 抬多少：背景只抬 2（保住 OLED 那種近黑的觀感，使用者也只抱怨卡片），
 * 容器家族抬 8（tone 10 → 18、17 → 25），於是「卡片 / 頁面」的落差從 4 階變成 10 階，
 * 抽屜、對話框、搜尋列這些上層容器也一起浮起來，符合 M3「越靠使用者越亮」的語義。
 *
 * 這不是在「交換或合併」色階（AGENTS 第 12 條禁止的那件事）：每個角色抬的是**同一個方向、
 * 同一個幅度的一組值**，階梯的順序與「兩兩可分辨」都保留，只是整條往上平移。
 * 代價是正文對比會略降（底紙變亮、`onSurface` 不動），實測五個種子色仍在 11:1 以上，
 * 遠高於 WCAG AA 的 4.5，`DarkSurfacesTest` 會把這條釘住。
 *
 * `surfaceBright` 與 `surfaceVariant` 必須跟著抬，否則最高一階抬到 30 之後
 * 會反超原本比它們亮的 24 / 30，那才是真的把色階語義弄壞。
 *
 * 亮色方案**原樣返回**：本函數自己判斷明暗，呼叫端不必（也不該）再判斷一次，
 * 這樣「只改暗色、不動亮色」就成了一個可以被單測釘住的性質，而不是靠呼叫點的 if。
 *
 * 換到 Mochi 之後角色名一字未改：`MochiColorScheme` 的 38 個角色是 M3 的完整對應，
 * 所以這條規則與它的單測可以原封不動地搬過來——這正是「只換元件、不改配色語義」的驗收點。
 */
private const val DARK_BACKGROUND_LIFT = 2.0
private const val DARK_CONTAINER_LIFT = 8.0

/** 亮暗分界：`surface` 亮度低於此值就當成深色方案（M3 深色 surface 的亮度約 0.005）。 */
private const val DARK_SURFACE_LUMINANCE = 0.5f

/**
 * 只改表面家族的色階，其餘角色（primary / error / outline / on* …）一律不動。
 *
 * 用 HCT 抬 tone 而不是混白色：混白會把中性色拉出色偏（深色底本來就幾乎無彩度，
 * 混一點白就變成看得出來的灰藍），而 tone 是 M3 自己那一維，抬完還是同一個色相。
 */
internal fun MochiColorScheme.liftDarkSurfaces(): MochiColorScheme {
    // 亮色方案直接返回同一個實例：呼叫端就算誤用也改不到亮色。
    if (surface.luminance() >= DARK_SURFACE_LUMINANCE) return this
    // Mochi 0.6 的深色容器使用 MD3 階梯，surfaceVariant 仍取 SPEC_2025。
    // 保留該角色的色相，亮度至少在最高容器與亮面之間。
    val variantFloor = (Hct.fromInt(surfaceContainerHighest.toArgb()).tone +
        Hct.fromInt(surfaceBright.toArgb()).tone) / 2 + DARK_CONTAINER_LIFT
    return copy(
        surface = surface.liftTone(DARK_BACKGROUND_LIFT),
        surfaceDim = surfaceDim.liftTone(DARK_BACKGROUND_LIFT),
        surfaceBright = surfaceBright.liftTone(DARK_CONTAINER_LIFT),
        surfaceVariant = surfaceVariant.liftTone(DARK_CONTAINER_LIFT, minimum = variantFloor),
        surfaceContainerLowest = surfaceContainerLowest.liftTone(DARK_BACKGROUND_LIFT),
        surfaceContainerLow = surfaceContainerLow.liftTone(DARK_CONTAINER_LIFT),
        surfaceContainer = surfaceContainer.liftTone(DARK_CONTAINER_LIFT),
        surfaceContainerHigh = surfaceContainerHigh.liftTone(DARK_CONTAINER_LIFT),
        surfaceContainerHighest = surfaceContainerHighest.liftTone(DARK_CONTAINER_LIFT)
    )
}

/**
 * 抬一個 color 的 HCT tone。
 *
 * 色相與彩度沿用該色自己的（也就是沿用莫奈／種子色派生的結果），
 * 只改明度這一維；夾在 0..100 之間，避免極端種子色把 tone 推出有效範圍。
 */
private fun Color.liftTone(delta: Double, minimum: Double = 0.0): Color {
    val hct = Hct.fromInt(toArgb())
    val tone = maxOf(hct.tone + delta, minimum).coerceAtMost(100.0)
    return Color(Hct.from(hct.hue, hct.chroma, tone).toInt())
}
