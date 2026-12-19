/**
 * 預覽設定。
 *
 * 與 `AppSettings` 分開放，因為它對應的是 Android 版另一支 DataStore
 * （`data/preview/PreviewPreferences.kt`，preferences 檔名 `preview`）。
 * 混進主設定會讓「換語言要重存全部設定」這種事牽動預覽開關。
 */

export interface PreviewConfig {
  /** 0.9 = 小、1.0 = 標準、1.15 = 大、1.3 = 超大 */
  fontScale: number;
  showToc: boolean;
  syntaxHighlight: boolean;
  headingAnchors: boolean;
  math: boolean;
  cornerQuotes: boolean;
  flavor: 'GITHUB' | 'COMMONMARK';
}

export const PREVIEW_DEFAULTS: PreviewConfig = {
  fontScale: 1,
  showToc: true,
  syntaxHighlight: true,
  headingAnchors: false,
  math: true,
  cornerQuotes: true,
  flavor: 'GITHUB',
};

/** 字級檔位。與 `PreviewConfig.kt` 的 `FontScaleOptions` 一致。 */
export const FONT_SCALE_OPTIONS = [
  { value: 0.9, key: 'fontSizeSmall' },
  { value: 1, key: 'fontSizeStandard' },
  { value: 1.15, key: 'fontSizeLarge' },
  { value: 1.3, key: 'fontSizeHuge' },
] as const;

const KEY = 'docbox.preview';

export function loadPreviewConfig(): PreviewConfig {
  try {
    const raw = localStorage.getItem(KEY);
    if (!raw) return { ...PREVIEW_DEFAULTS };
    const parsed = JSON.parse(raw) as Partial<PreviewConfig>;
    return {
      ...PREVIEW_DEFAULTS,
      ...parsed,
      fontScale: typeof parsed.fontScale === 'number' ? parsed.fontScale : 1,
      flavor: parsed.flavor === 'COMMONMARK' ? 'COMMONMARK' : 'GITHUB',
    };
  } catch {
    return { ...PREVIEW_DEFAULTS };
  }
}

export function savePreviewConfig(config: PreviewConfig): void {
  try {
    localStorage.setItem(KEY, JSON.stringify(config));
  } catch {
    /* 無痕模式配額為 0，存不進去就用記憶體裡的 */
  }
}
