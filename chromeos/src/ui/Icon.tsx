/**
 * 圖示。
 *
 * 用 Material Symbols Rounded 的可變字型，不是 SVG 檔堆。理由：
 * Android 版是 `Icons.Rounded.*`（Material Icons），要對得上就得用同一套字形；
 * 而且字型是一個 5MB 的 WOFF2 檔案，快取一次就全部圖示都能用，
 * 比幾十個 SVG 檔各自往返省得多。
 *
 * 名字用官方 Material Symbol 名稱（`menu`、`sort`、`palette`），
 * 對照表在下方 `SYMBOL_ALIAS`，把 Compose 的圖示名轉過去。
 */

import type { CSSProperties } from 'react';

export type IconName =
  | 'add'
  | 'arrow_back'
  | 'bar_chart'
  | 'book'
  | 'check'
  | 'chevron_left'
  | 'chevron_right'
  | 'close'
  | 'code'
  | 'content_copy'
  | 'dashboard'
  | 'dark_mode'
  | 'delete'
  | 'description'
  | 'edit'
  | 'edit_note'
  | 'favorite'
  | 'folder'
  | 'folder_open'
  | 'format_line_spacing'
  | 'format_list_numbered'
  | 'grid_on'
  | 'help'
  | 'info'
  | 'insights'
  | 'language'
  | 'light_mode'
  | 'list'
  | 'mail'
  | 'menu'
  | 'menu_book'
  | 'more_vert'
  | 'notes'
  | 'palette'
  | 'person'
  | 'picture_as_pdf'
  | 'refresh'
  | 'sd_card'
  | 'search'
  | 'select_all'
  | 'settings'
  | 'share'
  | 'sort'
  | 'swap_vert'
  | 'system_update'
  | 'text_fields'
  | 'translate'
  | 'tune'
  | 'upload_file'
  | 'wallpaper'
  | 'check_box_outline_blank'
  | 'sentiment_dissatisfied'
  | 'fullscreen'
  | 'fullscreen_exit'
  | 'link'
  | 'open_in_new'
  | 'file_upload'
  | 'schedule'
  | 'date_range';

/**
 * Compose 圖示名 → Material Symbol 名。
 *
 * 大部分同名，只有少數在 Android 上是 `Icons.Default.X` 但 Symbol 家族叫別的名字。
 * 這個表存在的意義是：畫面程式碼可以寫 Compose 的名字，讀起來跟 App 一一對應。
 */
const SYMBOL_ALIAS: Record<string, string> = {
  Description: 'description',
  PictureAsPdf: 'picture_as_pdf',
  Code: 'code',
  Notes: 'notes',
  MenuBook: 'menu_book',
  Html: 'code',
  Palette: 'palette',
  DarkMode: 'dark_mode',
  LightMode: 'light_mode',
  TextFields: 'text_fields',
  Wallpaper: 'wallpaper',
  SwapVert: 'swap_vert',
  FormatListNumbered: 'format_list_numbered',
  FormatLineSpacing: 'format_line_spacing',
  GridOn: 'grid_on',
  CheckBoxOutlineBlank: 'check_box_outline_blank',
  SdCard: 'sd_card',
  Refresh: 'refresh',
  Insights: 'insights',
  BarChart: 'bar_chart',
  Schedule: 'schedule',
  EditNote: 'edit_note',
  DateRange: 'date_range',
  Tune: 'tune',
  Menu: 'menu',
  Search: 'search',
  Sort: 'sort',
  Add: 'add',
  Close: 'close',
  Check: 'check',
  Delete: 'delete',
  DeleteOutline: 'delete',
  Share: 'share',
  Person: 'person',
  Settings: 'settings',
  HelpOutline: 'help',
  Language: 'language',
  Translate: 'translate',
  SystemUpdate: 'system_update',
  Folder: 'folder',
  FolderOpen: 'folder_open',
  MailOutline: 'mail',
  Favorite: 'favorite',
  ArrowBack: 'arrow_back',
  ChevronLeft: 'chevron_left',
  ChevronRight: 'chevron_right',
  MoreVert: 'more_vert',
  SelectAll: 'select_all',
  UploadFile: 'upload_file',
  FileUpload: 'file_upload',
  LinkIcon: 'link',
  OpenInNew: 'open_in_new',
  ContentCopy: 'content_copy',
  Fullscreen: 'fullscreen',
  FullscreenExit: 'fullscreen_exit',
};

export function symbolOf(name: string): string {
  return SYMBOL_ALIAS[name] ?? name;
}

interface IconProps {
  name: IconName | string;
  size?: number;
  className?: string;
  filled?: boolean;
  style?: CSSProperties;
  /** 有語意的圖示要給報讀器說明；純裝飾傳空字串。 */
  label?: string;
}

/**
 * 圖示本體。
 *
 * `aria-hidden` 預設為 true：Material Icons 在 Android 是「無語意」的，
 * 需要語意的地方由按鈕自己補 `aria-label`，不靠圖示名。
 */
export function Icon({ name, size = 24, className = '', filled = false, style, label }: IconProps) {
  const symbol = symbolOf(name);
  return (
    <span
      className={`mi ${filled ? 'filled' : ''} ${className}`.trim()}
      style={{ fontSize: size, ...style }}
      aria-hidden={label ? undefined : true}
      aria-label={label}
      role={label ? 'img' : undefined}
    >
      {symbol}
    </span>
  );
}

/**
 * 把 Compose 的 `ImageVector` 尺寸慣例（20/24 dp）換成 px。
 * Web 的 1px ≈ 1dp，但小尺寸圖示要對齊行高，所以用固定表而不是等比縮放。
 */
export const IconSize = {
  small: 16,
  compact: 18,
  medium: 20,
  default: 24,
  large: 28,
} as const;

/** 文字短標籤的背景色（格式徽章用）。 */
export const formatIconName: Record<string, string> = {
  docx: 'description',
  pdf: 'picture_as_pdf',
  markdown: 'code',
  text: 'notes',
  epub: 'menu_book',
  mobi: 'menu_book',
  azw3: 'menu_book',
  html: 'code',
};
