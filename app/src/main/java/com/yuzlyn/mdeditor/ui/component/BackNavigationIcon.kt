package com.yuzlyn.mdeditor.ui.component

import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.basic.MochiIconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import ui.feice.mochi.basic.MochiButtonStyle

/**
 * 常駐側欄在不在。
 *
 * 平板橫屏時側欄一直站在左邊，任何一頁都能靠它換頁；這時頁面自己那顆返回箭頭就是
 * 第二條通往同一個地方的路——多一顆只是讓標題往右縮，還會讓人以為「返回會離開 App」。
 *
 * 用 CompositionLocal 而不是給每個頁面加一個 `showBack` 參數：
 * 設定、主題、字體、字典、說明、作者、支持、統計設定…十幾個頁面都吃同一個判斷，
 * 逐一往參數裡塞，遲早有人漏掉一頁（漏掉的那頁在平板上就多一顆箭頭）。
 * 預設 false：任何沒有特地提供這個值的場景（預覽、閱讀器、編輯器）都照舊畫返回。
 */
val LocalSideBarPresent = staticCompositionLocalOf { false }

/**
 * 首頁系頁面的返回箭頭。
 *
 * 側欄在的時候直接不畫；不在的時候就是原本那顆 48dp 的 M3 圖示鈕。
 * 各頁的 `navigationIcon` 一律改成呼叫它，形狀與位置才不會各寫一份。
 */
@Composable
fun BackNavigationIcon(onBack: () -> Unit, description: String? = null) {
    if (LocalSideBarPresent.current) return
    MochiIconButton( style = MochiButtonStyle.Text,onClick = onBack,) {
        MochiIonicon(
name = AppIcons.ArrowBack, contentDescription = description
)
    }
}
