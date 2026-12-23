import {flavors} from '../theme/cat';
/**
 * 設定的持久化。
 *
 * 對應 `data/settings/AppSettingsPreferences.kt`。Kotlin 用 DataStore Preferences，
 * 這裡用 localStorage —— PWA 版的資料量只有幾十個純量，IndexedDB 反而多一層非同步。
 *
 * 兩個移植時容易漏掉的規則：
 *
 * 1. 鍵名必須與 DataStore 完全一致（snake_case），否則「從 Android 匯出的設定」
 *    在 PWA 版讀不回來，兩邊的備份就對不上。
 * 2. 每個值都要經過 clamp / fromId，不能直接信任存下來的東西。使用者可能手改
 *    localStorage，也可能是上一個版本留下來的值。
 */

import {
  DEFAULT_SETTINGS,
  type AppSettings,
  APP_LANGUAGES,
  CARD_SHAPES,
  NOTE_BACKGROUNDS,
  READING_THEMES,
  READER_LINE_HEIGHT_MAX,
  READER_LINE_HEIGHT_MIN,
  READER_MARGIN_MAX,
  READER_MARGIN_MIN,
  READER_TEXT_SCALE_MAX,
  READER_TEXT_SCALE_MIN,
  SEED_COLORS,
  WRITING_GUIDES,
} from './model';

const STORAGE_KEY = 'docbox.appSettings';

/** 設定 → DataStore 鍵名。順序與 `AppSettingsPreferences.kt:22-59` 一致。 */
const KEYS: Record<keyof AppSettings, string> = {
  caretShape: 'caret_shape',
  caretDuration: 'caret_duration',
  caretBlink: 'caret_blink',
  coverStyle: 'cover_style',
  language: 'language',
  themeMode: 'theme_mode',
  catAccent: 'cat_accent',
  seedColor: 'seed_color',
  launcherGlyph: 'launcher_glyph',
  darkMode: 'dark_mode',
  noteLayout: 'note_layout',
  noteSort: 'note_sort',
  cardShape: 'card_shape',
  noteFont: 'note_font',
  readerFont: 'reader_font',
  noteBackground: 'note_background',
  noteBackgroundPreset: 'note_background_preset',
  noteBackgroundInk: 'note_background_ink',
  verticalLayout: 'vertical_layout',
  showLineNumbers: 'show_line_numbers',
  writingGuide: 'writing_guide',
  readerTheme: 'reader_theme',
  readerVertical: 'reader_vertical',
  readerTextScale: 'reader_text_scale',
  pdfMode: 'pdf_mode',
  pdfMargin: 'pdf_margin',
  pdfRightToLeft: 'pdf_right_to_left',
  readerMode: 'reader_mode',
  readerLineHeightTenths: 'reader_line_height',
  readerMargin: 'reader_margin',
  readerCornerQuotes: 'reader_corner_quotes',
  homeTarget: 'home_target',
  statsEnabled: 'stats_enabled',
  statsTrackReading: 'stats_track_reading',
  statsTrackDocuments: 'stats_track_documents',
  statsShowHeatmap: 'stats_show_heatmap',
  statsShowRanking: 'stats_show_ranking',
  cardEnabled: 'card_enabled',
  cardPosition: 'card_position',
  cardShowAvatar: 'card_show_avatar',
  cardShowNickname: 'card_show_nickname',
  cardShowEmail: 'card_show_email',
  cardShowGithub: 'card_show_github',
};

function oneOf<T extends string>(
  value: unknown,
  allowed: readonly T[],
  fallback: T,
): T {
  return typeof value === 'string' &&
    (allowed as readonly string[]).includes(value)
    ? (value as T)
    : fallback;
}

function clamp(
  value: unknown,
  min: number,
  max: number,
  fallback: number,
): number {
  const n = typeof value === 'number' ? value : Number(value);
  if (!Number.isFinite(n)) return fallback;
  return Math.min(max, Math.max(min, Math.round(n)));
}

function bool(value: unknown, fallback: boolean): boolean {
  return typeof value === 'boolean' ? value : fallback;
}

function str(value: unknown, fallback: string): string {
  return typeof value === 'string' ? value : fallback;
}

const seedIds = SEED_COLORS.map(s => s.id);
const cardShapeIds = CARD_SHAPES.map(c => c.id);

/**
 * 把任意來源的物件洗成合法的 `AppSettings`。
 *
 * 這是唯一的入口 —— 載入、匯入、變更都走這裡，所以沒有「某個路徑忘了驗證」的破口。
 */
export function normalizeSettings(raw: unknown): AppSettings {
  const d = DEFAULT_SETTINGS;
  const o = (raw && typeof raw === 'object' ? raw : {}) as Record<
    string,
    unknown
  >;
  const languageTags = APP_LANGUAGES.map(l => l.tag);
  return {
    caretShape: oneOf(
      o.caretShape,
      ['bar', 'underline', 'filled', 'outline'] as const,
      d.caretShape,
    ),
    caretBlink: bool(o.caretBlink, d.caretBlink),
    caretDuration: [0, 60, 90, 150].includes(Number(o.caretDuration))
      ? Number(o.caretDuration)
      : d.caretDuration,
    coverStyle: oneOf(
      o.coverStyle,
      ['fit', 'large', 'trim', 'caption', 'hidden'] as const,
      d.coverStyle,
    ),
    language: oneOf(o.language, languageTags, d.language),
    themeMode: oneOf(
      o.themeMode,
      ['monet', 'custom-seed', ...flavors] as const,
      d.themeMode,
    ),
    catAccent:
      Number.isInteger(o.catAccent) &&
      Number(o.catAccent) >= 0 &&
      Number(o.catAccent) < 14
        ? Number(o.catAccent)
        : 12,
    seedColor: oneOf(
      o.seedColor,
      seedIds as unknown as string[],
      d.seedColor,
    ) as AppSettings['seedColor'],
    launcherGlyph: str(o.launcherGlyph, d.launcherGlyph),
    darkMode: oneOf(
      o.darkMode,
      ['follow-system', 'dark', 'light'] as const,
      d.darkMode,
    ),
    noteLayout: oneOf(o.noteLayout, ['masonry', 'list'] as const, d.noteLayout),
    noteSort: oneOf(
      o.noteSort,
      ['custom', 'created', 'modified'] as const,
      d.noteSort,
    ),
    cardShape: oneOf(
      o.cardShape,
      cardShapeIds as unknown as string[],
      d.cardShape,
    ) as AppSettings['cardShape'],
    noteFont: str(o.noteFont, d.noteFont) || 'system',
    readerFont: str(o.readerFont, d.readerFont) || 'system',
    noteBackground: str(o.noteBackground, d.noteBackground),
    noteBackgroundPreset: oneOf(
      o.noteBackgroundPreset,
      NOTE_BACKGROUNDS,
      d.noteBackgroundPreset,
    ),
    noteBackgroundInk: oneOf(
      o.noteBackgroundInk,
      ['auto', 'dark', 'light'] as const,
      d.noteBackgroundInk,
    ),
    verticalLayout: bool(o.verticalLayout, d.verticalLayout),
    showLineNumbers: bool(o.showLineNumbers, d.showLineNumbers),
    writingGuide: oneOf(o.writingGuide, WRITING_GUIDES, d.writingGuide),
    readerTheme: oneOf(o.readerTheme, READING_THEMES, d.readerTheme),
    readerVertical: bool(o.readerVertical, d.readerVertical),
    readerTextScale: clamp(
      o.readerTextScale,
      READER_TEXT_SCALE_MIN,
      READER_TEXT_SCALE_MAX,
      d.readerTextScale,
    ),
    pdfMode: oneOf(
      o.pdfMode,
      ['paged', 'scroll-v', 'scroll-h'] as const,
      d.pdfMode,
    ),
    pdfMargin: clamp(o.pdfMargin, 0, READER_MARGIN_MAX, d.pdfMargin),
    pdfRightToLeft: bool(o.pdfRightToLeft, d.pdfRightToLeft),
    readerMode: oneOf(o.readerMode, ['paged', 'scroll'] as const, d.readerMode),
    readerLineHeightTenths: clamp(
      o.readerLineHeightTenths,
      READER_LINE_HEIGHT_MIN,
      READER_LINE_HEIGHT_MAX,
      d.readerLineHeightTenths,
    ),
    readerMargin: clamp(
      o.readerMargin,
      READER_MARGIN_MIN,
      READER_MARGIN_MAX,
      d.readerMargin,
    ),
    readerCornerQuotes: bool(o.readerCornerQuotes, d.readerCornerQuotes),
    homeTarget: oneOf(
      o.homeTarget,
      ['notes', 'library', 'stats'] as const,
      d.homeTarget,
    ),
    statsEnabled: bool(o.statsEnabled, d.statsEnabled),
    statsTrackReading: bool(o.statsTrackReading, d.statsTrackReading),
    statsTrackDocuments: bool(o.statsTrackDocuments, d.statsTrackDocuments),
    statsShowHeatmap: bool(o.statsShowHeatmap, d.statsShowHeatmap),
    statsShowRanking: bool(o.statsShowRanking, d.statsShowRanking),
    cardEnabled: bool(o.cardEnabled, d.cardEnabled),
    cardPosition: oneOf(
      o.cardPosition,
      ['before', 'after'] as const,
      d.cardPosition,
    ),
    cardShowAvatar: bool(o.cardShowAvatar, d.cardShowAvatar),
    cardShowNickname: bool(o.cardShowNickname, d.cardShowNickname),
    cardShowEmail: bool(o.cardShowEmail, d.cardShowEmail),
    cardShowGithub: bool(o.cardShowGithub, d.cardShowGithub),
  };
}

export function loadSettings(): AppSettings {
  try {
    const text = localStorage.getItem(STORAGE_KEY);
    if (!text) return {...DEFAULT_SETTINGS};
    return normalizeSettings(JSON.parse(text));
  } catch {
    return {...DEFAULT_SETTINGS};
  }
}

export function saveSettings(settings: AppSettings): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(settings));
  } catch {
    // 配額爆掉或無痕模式：設定存不進去不該讓整個 App 停擺。
  }
}

export {KEYS as SETTINGS_KEYS};
