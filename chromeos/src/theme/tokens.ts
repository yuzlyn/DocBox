/**
 * 設計 token。
 *
 * 對應 `ui/theme/Spacing.kt`、`ui/theme/Theme.kt`（AppShapes）、`ui/theme/Type.kt`。
 * 這些數字不是「差不多就好」——168dp 的最小欄寬剛好讓一台 360dp 手機（扣掉 12dp 邊距
 * 剩 336dp）排成兩欄；換成 M3 常見的 180dp 會變成單欄，動森式瀑布流就跟清單長得一樣。
 */

/** 間距。命名規則：`sN` = N/100 × 8dp。 */
export const Space = {
  s0: 0,
  s25: 2,
  s50: 4,
  s75: 6,
  s100: 8,
  s125: 10,
  s150: 12,
  s175: 14,
  s200: 16,
  s250: 20,
  s300: 24,
  s400: 32,
  s450: 36,
  s500: 40,
  s600: 48,
  s700: 56,
  s800: 64,
  s900: 72,
} as const;

/** 圓角。對應 `AppShapes`。 */
export const Shapes = {
  extraSmall: 4,
  small: 8,
  medium: 16,
  large: 20,
  extraLarge: 32,
} as const;

/** 排版。對應 `AppTypography`，全部是 FontFamily.Default（PWA 版就是系統字堆疊）。 */
export interface TypeStyle {
  size: number;
  lineHeight: number;
  weight: number;
  letterSpacing: number;
}

export const Typography: Record<string, TypeStyle> = {
  displayLarge: { size: 57, lineHeight: 64, weight: 700, letterSpacing: -0.5 },
  displayMedium: { size: 45, lineHeight: 52, weight: 700, letterSpacing: -0.25 },
  displaySmall: { size: 36, lineHeight: 44, weight: 700, letterSpacing: 0 },
  headlineLarge: { size: 32, lineHeight: 40, weight: 600, letterSpacing: 0 },
  headlineMedium: { size: 28, lineHeight: 36, weight: 600, letterSpacing: 0 },
  headlineSmall: { size: 24, lineHeight: 32, weight: 600, letterSpacing: 0 },
  titleLarge: { size: 22, lineHeight: 28, weight: 600, letterSpacing: 0 },
  titleMedium: { size: 16, lineHeight: 24, weight: 500, letterSpacing: 0.15 },
  titleSmall: { size: 14, lineHeight: 20, weight: 500, letterSpacing: 0.1 },
  bodyLarge: { size: 16, lineHeight: 24, weight: 400, letterSpacing: 0.5 },
  bodyMedium: { size: 14, lineHeight: 20, weight: 400, letterSpacing: 0.25 },
  bodySmall: { size: 12, lineHeight: 16, weight: 400, letterSpacing: 0.4 },
  labelLarge: { size: 14, lineHeight: 20, weight: 500, letterSpacing: 0.1 },
  labelMedium: { size: 12, lineHeight: 16, weight: 500, letterSpacing: 0.5 },
  labelSmall: { size: 11, lineHeight: 16, weight: 500, letterSpacing: 0.5 },
};

/** 首頁瀑布流的欄寬規則。同 `ui/component/MasonryColumns.kt`。 */
export const MinColumnWidth = 168;
export const MaxColumns = 6;
export const MinTwoColumnWidth = 320;
export const MaxListColumns = 2;
export const MinTwoColumnListWidth = 500;

export function masonryColumns(width: number): number {
  if (width < MinTwoColumnWidth) return 1;
  return Math.min(MaxColumns, Math.max(2, Math.floor(width / MinColumnWidth)));
}

export function listColumns(width: number): number {
  return width >= MinTwoColumnListWidth ? 2 : 1;
}

export function noteGridColumns(layout: 'masonry' | 'list', width: number): number {
  return layout === 'list' ? listColumns(width) : masonryColumns(width);
}

/** 側欄斷點：寬度 ≥ 840 **且** 橫向。 */
export const SideBarWidth = 256;

export function useExpandedSideBar(screenWidth: number, screenHeight: number): boolean {
  // 只看寬度會吃掉一台直向平板；只看方向會吃掉橫向手機。兩個條件都要。
  return screenWidth >= 840 && screenWidth > screenHeight;
}

/** 內容最大寬度。 */
/*
 * 內容區最大寬度。
 *
 * 這裡原本有四種值（720 / 560 / 840 / 520），是照著各頁猜的。
 * 回頭查 Android 原始碼才發現：全專案**只有兩種**
 *   - 720dp：設定、說明、統計、支援、作者（6 處）
 *   - 560dp：個人名片頁（1 處，內容是一張直立的名片）
 *
 * 多出來的 840（統計）與 520（統計停用）是我自己加的，結果是每一頁
 * 的內容左緣都停在不同位置：設定在 468、統計在 408、支援在 548。
 * 在寬視窗上切換頁面時，整塊內容會左右跳，看起來「大小各異」。
 *
 * 現在只留 APK 的兩種。統計頁從 840 改回 720 之後，
 * 與設定／說明／支援共用同一條左軸線。
 */
export const ContentMaxWidthSettings = 720;
export const ContentMaxWidthProfile = 560;
/** 統計頁與其他設定頁同寬，避免切頁時內容左右跳。 */
export const ContentMaxWidthStats = ContentMaxWidthSettings;
/** 統計停用時的說明卡；沿用同一個寬度，不再另立一種。 */
export const ContentMaxWidthDisabledStats = ContentMaxWidthSettings;

/** 首頁進場動畫。同 `MainScreen.kt`。 */
export const APPEAR_WINDOW_MS = 900;
export const APPEAR_ITEM_LIMIT = 16;
export const APPEAR_STEP_MS = 45;
export const APPEAR_MAX_STEPS = 10;
export const MIN_PRESS_HOLD_MS = 140;
export const CARD_PRESSED_SCALE = 0.94;
export const CARD_RIPPLE_ALPHA = 0.12;

/** 頂欄收合。 */
export const TopBarHeight = Space.s700;
