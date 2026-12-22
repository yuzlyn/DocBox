import {
  addOutline,
  analyticsOutline,
  appsOutline,
  arrowRedoOutline,
  arrowUndoOutline,
  barChartOutline,
  bookOutline,
  bookmarkOutline,
  calendarOutline,
  checkmarkDoneOutline,
  checkmarkOutline,
  chevronBackOutline,
  chevronForwardOutline,
  closeOutline,
  cloudDownloadOutline,
  codeSlashOutline,
  colorPaletteOutline,
  contractOutline,
  copyOutline,
  createOutline,
  documentAttachOutline,
  documentTextOutline,
  downloadOutline,
  ellipsisVerticalOutline,
  expandOutline,
  eyeOffOutline,
  eyeOutline,
  folderOpenOutline,
  folderOutline,
  globeOutline,
  gridOutline,
  heartOutline,
  helpCircleOutline,
  imageOutline,
  informationCircleOutline,
  languageOutline,
  linkOutline,
  listOutline,
  mailOutline,
  menuOutline,
  moonOutline,
  openOutline,
  optionsOutline,
  pencilOutline,
  personOutline,
  pricetagOutline,
  pushOutline,
  refreshOutline,
  removeOutline,
  reorderThreeOutline,
  sadOutline,
  saveOutline,
  searchOutline,
  sendOutline,
  settingsOutline,
  shareSocialOutline,
  squareOutline,
  sunnyOutline,
  swapHorizontalOutline,
  swapVerticalOutline,
  textOutline,
  timeOutline,
  trashOutline,
} from 'ionicons/icons';

// 與 Android AppIcons.kt 共用同一組輪廓圖示。
const outlines: Record<string, string> = {
  add: addOutline,
  add_link: linkOutline,
  arrow_back: chevronBackOutline,
  check: checkmarkOutline,
  check_box_outline_blank: squareOutline,
  chevron_back: chevronBackOutline,
  chevron_right: chevronForwardOutline,
  close: closeOutline,
  content_copy: copyOutline,
  delete: trashOutline,
  delete_outline: trashOutline,
  download: downloadOutline,
  edit: pencilOutline,
  edit_note: createOutline,
  fullscreen: expandOutline,
  fullscreen_exit: contractOutline,
  more_vert: ellipsisVerticalOutline,
  refresh: refreshOutline,
  save_alt: saveOutline,
  search: searchOutline,
  select_all: checkmarkDoneOutline,
  sort: swapVerticalOutline,
  swap_horiz: swapHorizontalOutline,
  swap_vert: swapVerticalOutline,
  undo: arrowUndoOutline,
  redo: arrowRedoOutline,
  visibility: eyeOutline,
  description: documentTextOutline,
  note: documentTextOutline,
  note_add: documentTextOutline,
  notes: documentTextOutline,
  picture_as_pdf: documentTextOutline,
  file_open: folderOpenOutline,
  folder: folderOutline,
  folder_open: folderOpenOutline,
  create_new_folder: folderOpenOutline,
  bookmark_border: bookmarkOutline,
  favorite: heartOutline,
  image: imageOutline,
  wallpaper: imageOutline,
  link: linkOutline,
  menu_book: bookOutline,
  code: codeSlashOutline,
  html: codeSlashOutline,
  format_line_spacing: reorderThreeOutline,
  format_list_numbered: listOutline,
  format_size: textOutline,
  horizontal_rule: removeOutline,
  text_fields: textOutline,
  table_chart: gridOutline,
  grid_on: gridOutline,
  grid_view: gridOutline,
  label: pricetagOutline,
  bar_chart: barChartOutline,
  insights: analyticsOutline,
  date_range: calendarOutline,
  schedule: timeOutline,
  dark_mode: moonOutline,
  palette: colorPaletteOutline,
  person: personOutline,
  settings: settingsOutline,
  tune: optionsOutline,
  translate: languageOutline,
  help_outline: helpCircleOutline,
  info: informationCircleOutline,
  mail_outline: mailOutline,
  menu: menuOutline,
  share: shareSocialOutline,
  list: listOutline,
  view_list: listOutline,
  sd_card: saveOutline,
  system_update: cloudDownloadOutline,
  chevron_left: chevronBackOutline,
  help: helpCircleOutline,
  mail: mailOutline,
  light_mode: sunnyOutline,
  dashboard: appsOutline,
  file_upload: pushOutline,
  upload_file: documentAttachOutline,
  open_in_new: openOutline,
  sentiment_dissatisfied: sadOutline,
  language: globeOutline,
  visibility_off: eyeOffOutline,
  send: sendOutline,
  remove: removeOutline,
  folder_special: folderOutline,
  search_off: searchOutline,
  done: checkmarkOutline,
  person_outline: personOutline,
};
import type {CSSProperties} from 'react';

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
export function Icon({
  name,
  size = 24,
  className = '',
  filled = false,
  style,
  label,
}: IconProps) {
  const symbol = symbolOf(name);
  const image = outlines[symbol];
  if (image) {
    const mask =
      'url("data:image/svg+xml,' +
      encodeURIComponent(
        image
          .slice(image.indexOf(',') + 1)
          .replace('<svg ', "<svg stroke='currentColor' ")
          .replace("class='ionicon'", '')
          .replace(
            '</svg>',
            '<style>.ionicon-fill-none{fill:none}.ionicon-stroke-width{stroke-width:32px}</style></svg>',
          ),
      ) +
      '") center/contain no-repeat';
    return (
      <span
        className={'mi ion ' + className}
        aria-label={label}
        aria-hidden={!label}
        role={label ? 'img' : undefined}
        style={{fontSize: size, mask, ...style}}
      />
    );
  }
  return (
    <span
      className={`mi ${filled ? 'filled' : ''} ${className}`.trim()}
      style={{fontSize: size, ...style}}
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
