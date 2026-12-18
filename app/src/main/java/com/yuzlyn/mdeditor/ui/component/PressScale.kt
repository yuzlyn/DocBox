package com.yuzlyn.mdeditor.ui.component

/**
 * 按壓回縮的比例。
 *
 * 頂欄圓鈕、側欄圓鈕與頭像共用同一個數字：這幾顆按鈕大小不同（32／48／56dp），
 * 但按下去的「縮多少」要一致，否則同一排按鈕會有的大有的小。
 *
 * 0.88 是量出來的：32dp 的頂欄鈕縮 3.8dp、48dp 側欄鈕縮 5.8dp；
 * 之前用 0.96 時 32dp 只縮 1.3dp（每邊 0.65dp），肉眼根本看不出來。
 */
internal const val PRESSED_SCALE = 0.88f

/**
 * 按下去至少保持這麼久才開始回彈。
 *
 * 為什麼需要它：`motionSpecFastSpatial`（stiffness 800）要 60–70ms 才走到 88%，
 * 而正常點按的「按下→抬起」常常只有 50–80ms——手指放開時彈簧才走到一半，
 * 立刻反向，畫面上等於沒縮。長按看得到、正常點看不到，就是這個原因。
 * 140ms 足夠讓眼睛收到一次完整的「壓下去」，又不會讓按鈕像卡住。
 */
internal const val MIN_PRESS_HOLD_MS = 140L

/**
 * 卡片的按壓比例。
 *
 * 卡片面積大，4% 已經是十幾 dp；不需要像 32dp 圓鈕那樣壓到 0.88。
 * 卡片有波紋當即時回饋，所以不套用「最短保持」——那會讓整張卡在被點開前多停一拍。
 */
internal const val CARD_PRESSED_SCALE = 0.94f

/**
 * 卡片的波紋濃度。
 *
 * M3 的 pressed state layer 是 0.10；卡片面積大、底色又接近背景，
 * 0.10 看起來像「有一點髒」而不是「按下去了」。0.12 仍在同一量級，
 * 配合 0.94 的回縮才讀得出來。
 */
internal const val CARD_RIPPLE_ALPHA = 0.12f
