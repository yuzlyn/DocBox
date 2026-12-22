/**
 * 筆記資料模型。
 *
 * 對應 `data/NoteModel.kt`。
 *
 * 每一欄的手機版語意都保留了，因為它們是「單篇筆記可以蓋掉全域設定」的開關：
 * `null` = 沿用設定裡的預設，有值 = 這篇自己決定。少了這一層，直排／底紙／字型
 * 就只能在設定頁全域切換，跟 App 的行為不一樣。
 */

export type SourceFormat =
  '' | 'markdown' | 'text' | 'docx' | 'pdf' | 'epub' | 'mobi' | 'azw3' | 'html';

export interface Note {
  id: string;
  title: string;
  /** 內容。PWA 版存在 IndexedDB，這欄是唯一的真實來源。 */
  content: string;
  notebookTag: string;
  lastModified: number;
  createdAt: number;
  /** 這篇自己的排版；null 沿用設定預設。 */
  verticalLayout: boolean | null;
  /** 這篇自己的書寫輔助線；null 沿用設定預設。 */
  writingGuide: string | null;
  /** 這篇自己的底紙；null 沿用設定預設。 */
  backgroundPreset: string | null;
  /** 這篇自己的字色；null 沿用設定預設。 */
  backgroundInk: string | null;
  /** 這篇自己的字體檔名；null 沿用設定預設。 */
  noteFont: string | null;
  /** 這次讀檔失敗（不是檔案本來就空）；匯入時要保留既有內容，不能用空字串蓋掉。 */
  contentUnavailable: boolean;
  /** 來源檔案類型；空字串 = 在 App 裡新建。首頁卡片用它顯示徽章。 */
  sourceFormat: SourceFormat;
}

export function createNote(partial: Partial<Note> = {}): Note {
  const now = Date.now();
  return {
    id: partial.id ?? newId(),
    title: partial.title ?? '',
    content: partial.content ?? '',
    notebookTag: partial.notebookTag ?? '',
    lastModified: partial.lastModified ?? now,
    createdAt: partial.createdAt ?? now,
    verticalLayout: partial.verticalLayout ?? null,
    writingGuide: partial.writingGuide ?? null,
    backgroundPreset: partial.backgroundPreset ?? null,
    backgroundInk: partial.backgroundInk ?? null,
    noteFont: partial.noteFont ?? null,
    contentUnavailable: partial.contentUnavailable ?? false,
    sourceFormat: partial.sourceFormat ?? '',
  };
}

export function newId(): string {
  // crypto.randomUUID 在非 https 環境會缺席（例如用區網 IP 測 PWA），退而求其次。
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto)
    return crypto.randomUUID();
  return `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`;
}

/**
 * 由 Markdown 內容推導標題。
 *
 * 規則與 `NoteModel` 的使用端一致：先找第一個非空行，去掉開頭的 `#`，
 * 全部是空行時回空字串（呼叫端再換成「未命名」）。
 */
export function deriveTitle(content: string): string {
  for (const raw of content.split('\n')) {
    const line = raw.trim();
    if (!line) continue;
    return line.replace(/^#{1,6}\s*/, '').trim();
  }
  return '';
}

/**
 * 卡片摘要。取前 `limit` 個字，並把 Markdown 記號與圖片語法清掉 ——
 * 卡片上不該出現 `](https://…` 這種東西。
 */
export function summaryOf(content: string, limit = 80): string {
  const text = content
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]*)\]\([^)]*\)/g, '$1')
    .replace(/^#{1,6}\s*/gm, '')
    .replace(/[*_~`>]/g, '')
    .replace(/\s+/g, ' ')
    .trim();
  return text.length > limit ? text.slice(0, limit) : text;
}

/** 筆記本標籤。設定分類後才出現，所以是從筆記身上歸納出來的，不是另一張表。 */
export function notebookTags(notes: Note[]): string[] {
  const set = new Set<string>();
  for (const n of notes) {
    const tag = n.notebookTag.trim();
    if (tag) set.add(tag);
  }
  return [...set].sort((a, b) => a.localeCompare(b));
}

export function sortNotes(
  notes: Note[],
  sort: 'custom' | 'created' | 'modified',
): Note[] {
  const copy = [...notes];
  if (sort === 'created') return copy.sort((a, b) => b.createdAt - a.createdAt);
  if (sort === 'modified')
    return copy.sort((a, b) => b.lastModified - a.lastModified);
  return copy.sort(
    (a, b) =>
      (a.title || deriveTitle(a.content)).localeCompare(
        b.title || deriveTitle(b.content),
        undefined,
        {sensitivity: 'accent'},
      ) || a.id.localeCompare(b.id),
  );
}
