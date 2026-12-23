import type {Locale, Strings} from './i18n';
declare global {
  interface Window {
    desktop?: {
      port?: number;
      importSource?: (
        title: string,
        format: string,
        bytes: Uint8Array,
      ) => Promise<unknown>;
      onAccentChanged?: (notify: (color: string) => void) => () => void;
      initialLanguage?: string;
      systemLanguage: () => Promise<string>;
      setFullScreen: (enabled: boolean) => void;
      onFullScreenChanged: (notify: (enabled: boolean) => void) => () => void;
      setLanguage: (locale: Locale) => void;
      appearance: (dark: boolean) => Promise<string | null>;
      choose: (
        type: string,
        extensions: string[],
        multiple: boolean,
      ) => Promise<string[]>;
      png: (title: string, src: string) => Promise<string | undefined>;
      pdf: (title: string) => Promise<string | undefined>;
      openPdf: (file: string) => Promise<string>;
      onOpenFile?: (callback: (file: string) => void) => () => void;
    };
  }
}
export type Layout = {
  verticalLayout?: boolean | null;
  writingGuide?: string | null;
  backgroundPreset?: string | null;
  backgroundInk?: string | null;
  noteFont?: string | null;
};
export type Note = Layout & {
  sourceFormat?: string;
  sourceUri?: string;
  id: string;
  title: string;
  content: string;
  notebookTag: string;
  createdAt: number;
  lastModified: number;
  contentUnavailable?: boolean;
  cover?: string;
};
export type Settings = {
  verticalLayout: boolean;
  writingGuide: string;
  showLineNumbers: boolean;
  caretShape: 'BAR' | 'UNDERLINE' | 'FILLED' | 'OUTLINE';
  caretBlink: boolean;
  caretDuration: number;
  noteBackgroundPreset: string;
  noteBackgroundInk: string;
  readerVertical: boolean;
  readerMode: string;
  readerTheme: string;
  readerLineHeightTenths: number;
  coverStyle: string;
  pdfMode: string;
  pdfMargin: number;
  pdfRightToLeft: boolean;
  readerMargin: number;
  homeTarget: string;
  cardPosition: string;
  language: string;
  cardEnabled?: boolean;
  cardShowAvatar?: boolean;
  cardShowNickname?: boolean;
  cardShowGithub?: boolean;
  cardShowEmail?: boolean;
  darkMode: string;
  themeMode: string;
  seedColor: string;
  noteLayout: string;
  noteSort: string;
  statsEnabled: boolean;
  statsTrackReading: boolean;
  statsTrackDocuments: boolean;
  statsShowHeatmap: boolean;
  statsShowRanking: boolean;
  readerTextScale: number;
  readerCornerQuotes: boolean;
  noteFont: string;
  readerFont: string;
  noteBackground: string;
};
export type Profile = {
  nickname: string;
  email: string;
  github: string;
  avatarPath?: string;
};
export type Health = {
  dataDir: string;
  notesDir: string;
  preferredNotesDir?: string;
  version: string;
  database?: string;
};
export const base = `http://127.0.0.1:${window.desktop?.port || 8765}/api/`;
export const query = (p: Record<string, string>) =>
  '?' + new URLSearchParams(p);
export const byId = (id: string) => query({id});
export async function api<T>(
  path: string,
  method = 'GET',
  body?: object,
): Promise<T> {
  const response = await fetch(base + path, {
    method,
    headers: body ? {'Content-Type': 'application/json'} : {},
    body: JSON.stringify(body),
    // 匯入整套漫畫需複製多個大檔案，等待後端完成才更新書庫。
    signal:
      path === 'books/folder' || path === 'books/import'
        ? undefined
        : AbortSignal.timeout(path === 'health' ? 3000 : 60000),
  });
  const json = await response.json();
  if (!response.ok || !json.ok)
    throw Error(json.error?.message || json.error?.code || response.statusText);
  return json.data;
}
export const post = <T>(path: string, body: object = {}) =>
  api<T>(path, 'POST', body);
export const defaultTag = '默認筆記本';
export const defaults: Settings = {
  verticalLayout: false,
  writingGuide: 'none',
  showLineNumbers: true,
  caretShape: 'BAR',
  caretBlink: true,
  caretDuration: 90,
  noteBackgroundPreset: 'default',
  noteBackgroundInk: 'auto',
  readerVertical: false,
  readerMode: 'paged',
  readerTheme: 'default',
  readerLineHeightTenths: 17,
  coverStyle: 'fit',
  pdfMode: 'paged',
  pdfMargin: 20,
  pdfRightToLeft: false,
  readerMargin: 20,
  homeTarget: 'NOTES',
  cardPosition: 'after',
  language: 'system',
  darkMode: 'FOLLOW_SYSTEM',
  themeMode: 'WINDOWS',
  seedColor: 'BLUE',
  noteLayout: 'MASONRY',
  noteSort: 'MODIFIED',
  statsEnabled: true,
  statsTrackReading: true,
  statsTrackDocuments: true,
  statsShowHeatmap: true,
  statsShowRanking: true,
  readerTextScale: 100,
  readerCornerQuotes: true,
  noteFont: 'system',
  readerFont: 'system',
  noteBackground: '',
};
export function read<T>(key: string, fallback: T): T {
  const data = localStorage.getItem(key);
  return data === null ? fallback : JSON.parse(data);
}
export function store(key: string, data: unknown) {
  localStorage.setItem(key, JSON.stringify(data));
}
export async function choose(
  ui: Strings,
  extensions = '',
  folder = false,
  multiple = false,
) {
  if (window.desktop)
    return window.desktop.choose(
      folder ? 'folder' : 'file',
      extensions ? extensions.split(' ') : [],
      multiple,
    );
  return (
    window
      .prompt(
        folder
          ? ui.folderPath
          : ui.filePath +
              (multiple ? ui.separatePaths.replace('{sep}', '|') : ''),
      )
      ?.split('|')
      .map(x => x.trim().replace(/^"|"$/g, ''))
      .filter(Boolean) || []
  );
}
export function fileUrl(path: string) {
  if (!window.desktop || !path) return '';
  const slash = path.replaceAll('\\', '/');
  return (
    'file://' +
    (slash.startsWith('/') ? '' : '/') +
    encodeURI(slash).replaceAll('#', '%23').replaceAll('?', '%3F')
  );
}
export function attachment(health: Health | null, id: string, src: string) {
  if (!health) return '';
  try {
    const filename = decodeURIComponent(src);
    if (!/^images\/[^/\\]+\.(?:png|jpe?g|gif|webp|bmp)$/i.test(filename))
      return '';
    return fileUrl(
      health.notesDir + '/' + id.slice(0, id.lastIndexOf('/') + 1) + filename,
    );
  } catch {
    return '';
  }
}
export function record(
  s: Settings,
  kind: 'r' | 'e' | 'o',
  key: string,
  name: string,
  value = 1,
) {
  if (
    s.statsEnabled &&
    (kind === 'r' ? s.statsTrackReading : s.statsTrackDocuments)
  )
    return post('stats/record', {kind, key, name, value}).catch(console.warn);
}
