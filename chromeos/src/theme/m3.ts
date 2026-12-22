/**
 * M3 動態配色。
 *
 * 對應 `ui/theme/Theme.kt` + `ui/theme/DarkSurfaces.kt`。
 *
 * 有兩個地方不能照抄 Google 的 `@material/material-color-utilities`：
 *
 * 1. **TonalSpot 的 chroma。** Google 的 `SchemeTonalSpot` 把 primary 的 chroma 固定成 36，
 *    但 App 的 `AppSettings.kt:64` 記載 LOTUS 種子 `#5D8895` 派生 primary = `#396471`。
 *    實測 `#396471` 的 HCT 是 hue 219.7 / chroma 24.8 / tone 39.9 —— 也就是
 *    **種子自己的 chroma**，不是 36。若照抄 Google 會得到 `#00687B`，整個 App 的色調
 *    會從「灰藍」變成「鮮青」，一眼就看得出來不是同一套配色。所以 primary/secondary/
 *    tertiary 都改用種子 chroma 封頂（見 `buildScheme`）。
 *
 * 2. **深色表面加亮。** M3 深色表面的 tone 只差 4 階（4/6/10/12/17/22），卡片會溶進頁面。
 *    `liftDarkSurfaces` 把 surface 系列 +2 tone、container 系列 +8 tone，做出 10 階的
 *    卡片／頁面落差，同時保證內文仍有 11:1 對比。
 */

import {
  Hct,
  MaterialDynamicColors,
  SchemeTonalSpot,
  argbFromHex,
  hexFromArgb,
} from '@material/material-color-utilities';

/** 一整套 M3 色角。名稱與 Compose 的 `ColorScheme` 一致。 */
export interface ColorScheme {
  primary: string;
  onPrimary: string;
  primaryContainer: string;
  onPrimaryContainer: string;
  inversePrimary: string;
  secondary: string;
  onSecondary: string;
  secondaryContainer: string;
  onSecondaryContainer: string;
  tertiary: string;
  onTertiary: string;
  tertiaryContainer: string;
  onTertiaryContainer: string;
  background: string;
  onBackground: string;
  surface: string;
  onSurface: string;
  surfaceVariant: string;
  onSurfaceVariant: string;
  surfaceTint: string;
  inverseSurface: string;
  inverseOnSurface: string;
  error: string;
  onError: string;
  errorContainer: string;
  onErrorContainer: string;
  outline: string;
  outlineVariant: string;
  scrim: string;
  /** 陰影色。M3 的 shadow 永遠是純黑，但放進 scheme 讓 CSS 可以用 `--md-shadow`。 */
  shadow: string;
  surfaceBright: string;
  surfaceDim: string;
  surfaceContainerLowest: string;
  surfaceContainerLow: string;
  surfaceContainer: string;
  surfaceContainerHigh: string;
  surfaceContainerHighest: string;
}

// `MaterialDynamicColors.primary` 本身是 DynamicColor 物件（可呼叫，也帶 `getArgb`）。
// 宣告成單純的 `DynamicColor` 就好，不要寫成 `() => {...}`：兩個型別在結構上不相容。
const ROLES: [
  keyof ColorScheme,
  {getArgb: (s: InstanceType<typeof SchemeTonalSpot>) => number},
][] = [
  ['primary', MaterialDynamicColors.primary],
  ['onPrimary', MaterialDynamicColors.onPrimary],
  ['primaryContainer', MaterialDynamicColors.primaryContainer],
  ['onPrimaryContainer', MaterialDynamicColors.onPrimaryContainer],
  ['inversePrimary', MaterialDynamicColors.inversePrimary],
  ['secondary', MaterialDynamicColors.secondary],
  ['onSecondary', MaterialDynamicColors.onSecondary],
  ['secondaryContainer', MaterialDynamicColors.secondaryContainer],
  ['onSecondaryContainer', MaterialDynamicColors.onSecondaryContainer],
  ['tertiary', MaterialDynamicColors.tertiary],
  ['onTertiary', MaterialDynamicColors.onTertiary],
  ['tertiaryContainer', MaterialDynamicColors.tertiaryContainer],
  ['onTertiaryContainer', MaterialDynamicColors.onTertiaryContainer],
  ['background', MaterialDynamicColors.background],
  ['onBackground', MaterialDynamicColors.onBackground],
  ['surface', MaterialDynamicColors.surface],
  ['onSurface', MaterialDynamicColors.onSurface],
  ['surfaceVariant', MaterialDynamicColors.surfaceVariant],
  ['onSurfaceVariant', MaterialDynamicColors.onSurfaceVariant],
  ['surfaceTint', MaterialDynamicColors.surfaceTint],
  ['inverseSurface', MaterialDynamicColors.inverseSurface],
  ['inverseOnSurface', MaterialDynamicColors.inverseOnSurface],
  ['error', MaterialDynamicColors.error],
  ['onError', MaterialDynamicColors.onError],
  ['errorContainer', MaterialDynamicColors.errorContainer],
  ['onErrorContainer', MaterialDynamicColors.onErrorContainer],
  ['outline', MaterialDynamicColors.outline],
  ['outlineVariant', MaterialDynamicColors.outlineVariant],
  ['scrim', MaterialDynamicColors.scrim],
  ['shadow', MaterialDynamicColors.shadow],
  ['surfaceBright', MaterialDynamicColors.surfaceBright],
  ['surfaceDim', MaterialDynamicColors.surfaceDim],
  ['surfaceContainerLowest', MaterialDynamicColors.surfaceContainerLowest],
  ['surfaceContainerLow', MaterialDynamicColors.surfaceContainerLow],
  ['surfaceContainer', MaterialDynamicColors.surfaceContainer],
  ['surfaceContainerHigh', MaterialDynamicColors.surfaceContainerHigh],
  ['surfaceContainerHighest', MaterialDynamicColors.surfaceContainerHighest],
];

/** 深色表面加亮的幅度（tone 階）。同 `DarkSurfaces.kt:32-36`。 */
const DARK_BACKGROUND_LIFT = 2;
const DARK_CONTAINER_LIFT = 8;
/** 亮度在這個值以上就當作淺色 scheme，不動它。 */
const DARK_SURFACE_LUMINANCE = 0.5;

const LIFT_BACKGROUND: (keyof ColorScheme)[] = [
  'surface',
  'surfaceDim',
  'surfaceContainerLowest',
];
const LIFT_CONTAINER: (keyof ColorScheme)[] = [
  'surfaceBright',
  'surfaceVariant',
  'surfaceContainerLow',
  'surfaceContainer',
  'surfaceContainerHigh',
  'surfaceContainerHighest',
];

function relativeLuminance(hex: string): number {
  const argb = argbFromHex(hex.startsWith('#') ? hex : `#${hex}`);
  const r = ((argb >> 16) & 0xff) / 255;
  const g = ((argb >> 8) & 0xff) / 255;
  const b = (argb & 0xff) / 255;
  const lin = (c: number) =>
    c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b);
}

/** HCT 往返，只改 tone。同 `Color.liftTone()`。 */
function liftTone(hex: string, delta: number): string {
  const hct = Hct.fromInt(argbFromHex(hex));
  const tone = Math.min(100, Math.max(0, hct.tone + delta));
  return hexFromArgb(Hct.from(hct.hue, hct.chroma, tone).toInt());
}

/**
 * 深色表面加亮。淺色 scheme 原樣傳回 —— 加了只會讓淺色頁面變灰。
 */
export function liftDarkSurfaces(scheme: ColorScheme): ColorScheme {
  if (relativeLuminance(scheme.surface) >= DARK_SURFACE_LUMINANCE)
    return scheme;
  const out = {...scheme};
  for (const key of LIFT_BACKGROUND)
    out[key] = liftTone(scheme[key], DARK_BACKGROUND_LIFT);
  for (const key of LIFT_CONTAINER)
    out[key] = liftTone(scheme[key], DARK_CONTAINER_LIFT);
  return out;
}

/**
 * 由種子色派生整套 scheme。
 *
 * 先讓 Google 的 `SchemeTonalSpot` 產生基準值，再把三個有色角色換成「種子 chroma 封頂」
 * 的版本 —— 這樣中性色（neutral/neutralVariant）仍走標準流程，只有有色角色變回 App 的色調。
 */
export function buildScheme(
  seedHexValue: string,
  isDark: boolean,
): ColorScheme {
  const seed = Hct.fromInt(argbFromHex(seedHexValue));
  const base = new SchemeTonalSpot(seed, isDark, 0);
  const scheme = {} as ColorScheme;
  for (const [key, role] of ROLES) {
    scheme[key] = hexFromArgb(role.getArgb(base));
  }

  // 有色角色改用種子自己的 chroma：這就是 #5D8895 → #396471 的來源。
  const primaryChroma = Math.min(seed.chroma, 36);
  const secondaryChroma = Math.min(seed.chroma, 16);
  const tertiaryChroma = Math.min(seed.chroma, 24);
  const tertiaryHue = (seed.hue + 60) % 360;

  const toneAt = (hue: number, chroma: number, tone: number) =>
    hexFromArgb(Hct.from(hue, chroma, tone).toInt());

  if (isDark) {
    scheme.primary = toneAt(seed.hue, primaryChroma, 80);
    scheme.onPrimary = toneAt(seed.hue, primaryChroma, 20);
    scheme.primaryContainer = toneAt(seed.hue, primaryChroma, 30);
    scheme.onPrimaryContainer = toneAt(seed.hue, primaryChroma, 90);
    scheme.inversePrimary = toneAt(seed.hue, primaryChroma, 40);
    scheme.secondary = toneAt(seed.hue, secondaryChroma, 80);
    scheme.onSecondary = toneAt(seed.hue, secondaryChroma, 20);
    scheme.secondaryContainer = toneAt(seed.hue, secondaryChroma, 30);
    scheme.onSecondaryContainer = toneAt(seed.hue, secondaryChroma, 90);
    scheme.tertiary = toneAt(tertiaryHue, tertiaryChroma, 80);
    scheme.onTertiary = toneAt(tertiaryHue, tertiaryChroma, 20);
    scheme.tertiaryContainer = toneAt(tertiaryHue, tertiaryChroma, 30);
    scheme.onTertiaryContainer = toneAt(tertiaryHue, tertiaryChroma, 90);
    scheme.surfaceTint = scheme.primary;
    scheme.inverseSurface = toneAt(seed.hue, 6, 90);
    scheme.inverseOnSurface = toneAt(seed.hue, 6, 20);
  } else {
    scheme.primary = toneAt(seed.hue, primaryChroma, 40);
    scheme.onPrimary = '#FFFFFF';
    scheme.primaryContainer = toneAt(seed.hue, primaryChroma, 90);
    scheme.onPrimaryContainer = toneAt(seed.hue, primaryChroma, 10);
    scheme.inversePrimary = toneAt(seed.hue, primaryChroma, 80);
    scheme.secondary = toneAt(seed.hue, secondaryChroma, 40);
    scheme.onSecondary = '#FFFFFF';
    scheme.secondaryContainer = toneAt(seed.hue, secondaryChroma, 90);
    scheme.onSecondaryContainer = toneAt(seed.hue, secondaryChroma, 10);
    scheme.tertiary = toneAt(tertiaryHue, tertiaryChroma, 40);
    scheme.onTertiary = '#FFFFFF';
    scheme.tertiaryContainer = toneAt(tertiaryHue, tertiaryChroma, 90);
    scheme.onTertiaryContainer = toneAt(tertiaryHue, tertiaryChroma, 10);
    scheme.surfaceTint = scheme.primary;
    scheme.inverseSurface = toneAt(seed.hue, 6, 20);
    scheme.inverseOnSurface = toneAt(seed.hue, 6, 95);
  }

  return liftDarkSurfaces(scheme);
}

/** 色角 → CSS 變數。`--md-primary` 等名稱與 `preview.html` 完全一致。 */
export function schemeToCssVars(scheme: ColorScheme): Record<string, string> {
  const vars: Record<string, string> = {};
  for (const [key, value] of Object.entries(scheme)) {
    // primaryContainer → primary-container
    const kebab = key.replace(/[A-Z]/g, m => `-${m.toLowerCase()}`);
    vars[`--md-${kebab}`] = value;
  }
  return vars;
}

/** 由 `prefers-color-scheme` 與使用者設定決定最終亮暗。 */
export function isDarkMode(option: string, prefersDark: boolean): boolean {
  if (option === 'dark') return true;
  if (option === 'light') return false;
  return prefersDark;
}
