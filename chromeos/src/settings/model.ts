/**
 * 設定模型的 PWA 移植。
 *
 * 對應 `data/settings/AppSettings.kt`。所有列舉都以字串 id 儲存（不是序數），
 * 每個列舉都有 `fromId()` 並帶安全預設值 —— 舊資料或未知值要降級，不能讓畫面炸掉。
 * `HomeTarget.fromId` 甚至把已移除的 `"folders"` 對應到 LIBRARY，保留的正是這條規則。
 */

// ---------------------------------------------------------------- 語言

export type Lang = 'zh-TW' | 'zh-CN' | 'en-US' | 'fr-FR';

export interface AppLanguageOption {
  /** 儲存用的 tag。SYSTEM 是一個「標記」而不是語言。 */
  tag: string;
  /** 語言自稱，永遠用該語言自己寫（English 不是「英語」）。 */
  nativeName: string;
}

export const APP_LANGUAGES: AppLanguageOption[] = [
  {tag: 'system', nativeName: ''},
  {tag: 'zh-TW', nativeName: '繁體中文'},
  {tag: 'zh-CN', nativeName: '简体中文'},
  {tag: 'en-US', nativeName: 'English'},
  {tag: 'fr-FR', nativeName: 'Français'},
];

/**
 * 系統語言 → 應用語言。
 *
 * `zh` 要分地區：只有 `CN` 走簡體，其餘繁體。這條規則寫在 `AppSettings.kt:8-42`，
 * 少了它，一個 `zh-HK` 的系統會被判成簡體。
 */
export function systemDefaultLanguage(): Lang {
  if (typeof navigator === 'undefined') return 'en-US';
  const tags = (
    navigator.languages && navigator.languages.length
      ? [...navigator.languages]
      : [navigator.language || 'en-US']
  ).map(t => t.toLowerCase());
  for (const tag of tags) {
    if (tag.startsWith('zh')) {
      return /(^|-)cn(-|$)/.test(tag) || tag === 'zh-cn' ? 'zh-CN' : 'zh-TW';
    }
    if (tag.startsWith('fr')) return 'fr-FR';
    if (tag.startsWith('en')) return 'en-US';
  }
  return 'en-US';
}

/** 把儲存的 tag（可能是 `system` 或未知值）解析成真正要用的語言。 */
export function resolveLanguage(tag: string): Lang {
  if (tag === 'system' || !tag) return systemDefaultLanguage();
  const hit = APP_LANGUAGES.find(l => l.tag === tag);
  return hit && hit.tag !== 'system' ? (hit.tag as Lang) : 'en-US';
}

// ---------------------------------------------------------------- 主題

export type ThemeMode = import('../theme/cat').Flavor | 'monet' | 'custom-seed';

/** 種子色。LOTUS 是預設，取自莫內《睡蓮》淺水區。 */
export const SEED_COLORS = [
  {id: 'lavender', hex: '#6750A4'},
  {id: 'ocean', hex: '#00696D'},
  {id: 'forest', hex: '#2E6B4F'},
  {id: 'clay', hex: '#8B5000'},
  {id: 'rose', hex: '#8E4585'},
  {id: 'slate', hex: '#4F5B92'},
  {id: 'lotus', hex: '#5D8895'},
] as const;

export type SeedColorId = (typeof SEED_COLORS)[number]['id'];

export function seedHex(id: string): string {
  return SEED_COLORS.find(s => s.id === id)?.hex ?? '#5D8895';
}

export type DarkModeOption = 'follow-system' | 'dark' | 'light';

/** 卡片圓角（dp）。 */
export const CARD_SHAPES = [
  {id: 'default', radius: 12},
  {id: 'rounded', radius: 24},
  {id: 'extra-rounded', radius: 32},
  {id: 'square', radius: 4},
] as const;

export type CardShapeId = (typeof CARD_SHAPES)[number]['id'];

export function cardRadius(id: string): number {
  return CARD_SHAPES.find(c => c.id === id)?.radius ?? CARD_SHAPES[0].radius;
}

/** 桌面圖標字形。PWA 版沒有啟動器圖標，但設定頁需要列出同一組選項以免 UI 缺塊。 */
export const LAUNCHER_GLYPHS = [
  'xia',
  'weibo',
  'zengzhong',
  'lusitu',
  'shuowengu',
  'shuowenzhu',
] as const;

// ---------------------------------------------------------------- 版面

export type NoteLayout = 'masonry' | 'list';
export type NoteSort = 'custom' | 'created' | 'modified';
export type HomeTarget = 'notes' | 'library' | 'stats';

export type WritingGuide = 'none' | 'ruled' | 'grid';
export const WRITING_GUIDES: WritingGuide[] = ['none', 'ruled', 'grid'];

/** 直書／橫書。 */
export type LayoutId = 'horizontal' | 'vertical';

// ---------------------------------------------------------------- 背景

export type NoteBackground =
  'default' | 'rice' | 'cream' | 'mint' | 'sky' | 'rose' | 'graphite' | 'ink';

export const NOTE_BACKGROUNDS: NoteBackground[] = [
  'default',
  'rice',
  'cream',
  'mint',
  'sky',
  'rose',
  'graphite',
  'ink',
];

/** 背景圖片上的文字顏色。自訂圖片無法靠 luminance 保證對比，只能直接問使用者。 */
export type NoteBackgroundInk = 'auto' | 'dark' | 'light';

// ---------------------------------------------------------------- 閱讀器

export type ReadingTheme = 'default' | 'plain' | 'tinted' | 'dim' | 'ink';

export const READING_THEMES: ReadingTheme[] = [
  'default',
  'plain',
  'tinted',
  'dim',
  'ink',
];

/**
 * 閱讀底紙配色 —— 六元組：(底紙, 主文字, 次要文字, 頂欄, 底欄, 強調色)。
 * 直接取自 `AppSettings.kt:162-217`，不是重新設計的。
 */
export interface ReadingPalette {
  surface: string;
  onSurface: string;
  onSurfaceVariant: string;
  topBar: string;
  bottomBar: string;
  accent: string;
}

export const READING_PALETTES: Record<ReadingTheme, ReadingPalette> = {
  default: {
    surface: '#FAF6EF',
    onSurface: '#241F19',
    onSurfaceVariant: '#5D554A',
    topBar: '#F2ECE1',
    bottomBar: '#F2ECE1',
    accent: '#7A5320',
  },
  plain: {
    surface: '#F1E4CC',
    onSurface: '#33281A',
    onSurfaceVariant: '#6B5A43',
    topBar: '#E8D9BC',
    bottomBar: '#E8D9BC',
    accent: '#8A5A22',
  },
  tinted: {
    surface: '#E7F2EA',
    onSurface: '#1B2A21',
    onSurfaceVariant: '#4E6357',
    topBar: '#DBEBDF',
    bottomBar: '#DBEBDF',
    accent: '#2F6B4F',
  },
  dim: {
    surface: '#E8F0FA',
    onSurface: '#1A2634',
    onSurfaceVariant: '#4B5A6C',
    topBar: '#DAE7F6',
    bottomBar: '#DAE7F6',
    accent: '#2C5C8A',
  },
  ink: {
    surface: '#1E2023',
    onSurface: '#E7E1D8',
    onSurfaceVariant: '#B5ADA2',
    topBar: '#26292D',
    bottomBar: '#26292D',
    accent: '#C8A87A',
  },
};

export const ROSE_PALETTE: ReadingPalette = {
  surface: '#F9EAEE',
  onSurface: '#2D1E23',
  onSurfaceVariant: '#6A5460',
  topBar: '#F2DDE3',
  bottomBar: '#F2DDE3',
  accent: '#8A3A55',
};

export type ReaderMode = 'paged' | 'scroll';

export const READER_TEXT_SCALE_MIN = 70;
export const READER_TEXT_SCALE_MAX = 200;
export const READER_TEXT_SCALE_STEP = 10;
export const READER_LINE_HEIGHT_MIN = 13;
export const READER_LINE_HEIGHT_MAX = 21;
export const READER_MARGIN_MIN = 12;
export const READER_MARGIN_MAX = 40;
export const READER_MARGIN_STEP = 4;

// ---------------------------------------------------------------- 名片

export type CardPosition = 'before' | 'after';

// ---------------------------------------------------------------- 設定本體

/**
 * 對應 `data class AppSettings(...)`。
 *
 * 欄位名稱刻意用 camelCase 與 Kotlin 一致，讓移植者能一行一行對照；
 * 持久化鍵則在 `store.ts` 裡轉成 snake_case，與 DataStore 的鍵完全相同。
 */
export interface AppSettings {
  caretShape: 'bar' | 'underline' | 'filled' | 'outline';
  caretBlink: boolean;
  caretDuration: number;
  coverStyle: 'fit' | 'large' | 'trim' | 'caption' | 'hidden';
  language: string;
  themeMode: ThemeMode;
  catAccent: number;
  seedColor: SeedColorId;
  launcherGlyph: string;
  darkMode: DarkModeOption;
  noteLayout: NoteLayout;
  noteSort: NoteSort;
  cardShape: CardShapeId;
  noteFont: string;
  readerFont: string;
  noteBackground: string;
  noteBackgroundPreset: NoteBackground;
  noteBackgroundInk: NoteBackgroundInk;
  verticalLayout: boolean;
  showLineNumbers: boolean;
  writingGuide: WritingGuide;
  readerTheme: ReadingTheme;
  readerVertical: boolean;
  readerTextScale: number;
  readerMode: ReaderMode;
  readerLineHeightTenths: number;
  pdfMode: 'paged' | 'scroll-v' | 'scroll-h';
  pdfMargin: number;
  pdfRightToLeft: boolean;
  readerMargin: number;
  readerCornerQuotes: boolean;
  homeTarget: HomeTarget;
  statsEnabled: boolean;
  statsTrackReading: boolean;
  statsTrackDocuments: boolean;
  statsShowHeatmap: boolean;
  statsShowRanking: boolean;
  cardEnabled: boolean;
  cardPosition: CardPosition;
  cardShowAvatar: boolean;
  cardShowNickname: boolean;
  cardShowEmail: boolean;
  cardShowGithub: boolean;
}

export const DEFAULT_SETTINGS: AppSettings = {
  caretShape: 'bar',
  caretBlink: true,
  caretDuration: 90,
  coverStyle: 'fit',
  language: 'system',
  // 預設固定種子：桌面圖標是靜態資源，跟不了壁紙色，兩者要一致只能固定取色。
  themeMode: 'custom-seed',
  catAccent: 12,
  seedColor: 'lotus',
  launcherGlyph: 'xia',
  darkMode: 'follow-system',
  noteLayout: 'masonry',
  noteSort: 'custom',
  cardShape: 'default',
  noteFont: 'system',
  readerFont: 'system',
  noteBackground: '',
  noteBackgroundPreset: 'default',
  noteBackgroundInk: 'auto',
  verticalLayout: false,
  showLineNumbers: true,
  writingGuide: 'none',
  readerTheme: 'default',
  readerVertical: false,
  readerTextScale: 100,
  readerMode: 'paged',
  readerLineHeightTenths: 17,
  pdfMode: 'paged',
  pdfMargin: 20,
  pdfRightToLeft: false,
  readerMargin: 20,
  readerCornerQuotes: true,
  homeTarget: 'notes',
  statsEnabled: true,
  statsTrackReading: true,
  statsTrackDocuments: true,
  statsShowHeatmap: true,
  statsShowRanking: true,
  cardEnabled: true,
  cardPosition: 'after',
  cardShowAvatar: true,
  cardShowNickname: true,
  cardShowEmail: true,
  cardShowGithub: true,
};
