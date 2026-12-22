/**
 * 使用者匯入的辭書：解析、儲存與查詢。
 *
 * Android 版把六本大辭書（近 100MB 的 `DXDC01` 包）放進 assets，第一次開啟時才展開；
 * 網頁版沒有那樣的本錢，安裝包不該為了一個功能膨脹近百倍，所以這一層只處理
 * **使用者自己匯入**的辭書。沒有匯入任何辭書時，查詞就老實說「未收錄」並給下一步，
 * 而不是假裝查到了。
 *
 * 為什麼用 localStorage 而不是 IndexedDB：查一個字必須是同步的（面板一開就要有結果），
 * IndexedDB 只能給 Promise；而詞條表是純字串對照表，幾萬條的 JSON 正好在 5MB 配額內。
 *
 * 為什麼是 `Record<string, string>` 而不是詞條陣列：查詞是這份資料唯一的高頻用途，
 * 字典物件就是天然的索引；匯入時才需要陣列，所以解析函式回傳的是陣列，
 * 寫進儲存前才壓成對照表（同形詞條以最後一條為準，與 Android 的行為一致）。
 */

import Papa from 'papaparse';
import {newId} from './note';

const STORAGE_KEY = 'docbox.userDictionaries';

/** 建議詞最多列幾個：面板窄，再多也看不完，掃描本身也要有上限。 */
const MAX_SUGGESTIONS = 8;

/** 太長的查詢沒有意義，也會讓建議詞掃描變慢（對齊 Android 的 MAX_QUERY_CHARS）。 */
const MAX_QUERY_CHARS = 48;

/**
 * 單一辭書的條目上限。
 *
 * Android 放在 25 萬（內建漢英就是那個量級），但網頁版的辭書整本躺在 localStorage 裡，
 * 5MB 配額換算下來大約就是兩萬條。與其讓使用者在 `QuotaExceededError` 面前
 * 一頭霧水，不如在解析時就擋下來並明講。
 */
const MAX_ENTRIES = 20_000;

/** 讀進記憶體的字元上限。JSON 要整份載入，這道牆同時保護低記憶體的手機。 */
const MAX_CHARS = 8 * 1024 * 1024;

// ---------------------------------------------------------------- 型別

/**
 * 詞典的語言方向。
 *
 * `id` 與 Android 的 `DictionaryKind.id` 一致，兩邊做出來的辭書檔案才能互通。
 */
export type DictionaryKind =
  'en-zh' | 'en-en' | 'fr-zh' | 'zh-zh' | 'zh-en' | 'zh-fr';

/** 六檔的固定順序，介面上的分頁與分類選擇都照這個次序。 */
export const DICTIONARY_KINDS: readonly DictionaryKind[] = [
  'en-zh',
  'en-en',
  'fr-zh',
  'zh-zh',
  'zh-en',
  'zh-fr',
];

export interface UserDictionary {
  id: string;
  name: string;
  kind: DictionaryKind;
  /** 來源檔名。只放在匯入清單的說明裡，不參與查詞。 */
  source: string;
  importedAt: number;
  /** 詞頭 → 釋義。查詞直接用它，不必每次重建索引。 */
  entries: Record<string, string>;
}

/** 清單用：不含詞條本體，只帶數量，免得為了畫一列把整本辭書讀進記憶體。 */
export type UserDictionaryMeta = Omit<UserDictionary, 'entries'> & {
  entryCount: number;
};

export interface DictionaryEntry {
  headword: string;
  definition: string;
}

export type DictionaryErrorCode =
  | 'empty'
  | 'unsupported'
  | 'bad-json'
  | 'no-entries'
  | 'too-large'
  | 'unreadable'
  | 'store';

export class DictionaryError extends Error {
  readonly code: DictionaryErrorCode;

  constructor(code: DictionaryErrorCode, message?: string) {
    super(message ?? code);
    this.name = 'DictionaryError';
    this.code = code;
  }
}

// ---------------------------------------------------------------- 方向

/**
 * 認得幾種常見寫法。
 *
 * 辭書是使用者自己做的檔案，`kind` 欄位不可能只有一種拼法：有人寫 `en-zh`、
 * 有人寫 `EN_ZH`、也有人直接寫「英漢」。這裡一次收斂，匯入時就不必為了一個
 * 底線或大小寫而退件。
 */
const KIND_ALIASES: Record<string, DictionaryKind> = {
  'en-zh': 'en-zh',
  en_zh: 'en-zh',
  enzh: 'en-zh',
  'english-chinese': 'en-zh',
  英漢: 'en-zh',
  英汉: 'en-zh',
  'en-en': 'en-en',
  en_en: 'en-en',
  enen: 'en-en',
  'english-english': 'en-en',
  英英: 'en-en',
  'fr-zh': 'fr-zh',
  fr_zh: 'fr-zh',
  frzh: 'fr-zh',
  'french-chinese': 'fr-zh',
  法漢: 'fr-zh',
  法汉: 'fr-zh',
  'zh-zh': 'zh-zh',
  zh_zh: 'zh-zh',
  zhzh: 'zh-zh',
  'chinese-chinese': 'zh-zh',
  漢語: 'zh-zh',
  汉语: 'zh-zh',
  中文: 'zh-zh',
  'zh-en': 'zh-en',
  zh_en: 'zh-en',
  zhen: 'zh-en',
  'chinese-english': 'zh-en',
  漢英: 'zh-en',
  汉英: 'zh-en',
  'zh-fr': 'zh-fr',
  zh_fr: 'zh-fr',
  zhfr: 'zh-fr',
  'chinese-french': 'zh-fr',
  漢法: 'zh-fr',
  汉法: 'zh-fr',
};

/** 把檔案裡寫的方向換成我們的 id；認不出來回 `null`，由呼叫端退回使用者選的。 */
export function kindFromId(raw: unknown): DictionaryKind | null {
  if (typeof raw !== 'string') return null;
  const key = raw.trim().toLowerCase();
  if (!key) return null;
  if (key in KIND_ALIASES) return KIND_ALIASES[key];
  return DICTIONARY_KINDS.find(kind => kind === key) ?? null;
}

// ---------------------------------------------------------------- 正規化

/**
 * 前後要剝掉的標點，與 Android `DictionaryQuery.EDGE_PUNCTUATION` 同一個集合。
 * 只剝兩端：詞中間的連字號與縮寫點（well-being、M.）是詞的一部分。
 *
 * 用 Set 逐字剝而不是組一條正則字元類別：這個集合裡有 `\\`、`]`、`-`、`^`，
 * 塞進 `[]` 要一層層轉義，寫錯一次就會把整個字元類別解讀歪掉，還不容易看出來。
 */
const EDGE_PUNCTUATION = new Set(
  [
    ' ',
    '\t',
    '\r',
    '\n',
    '\u00A0',
    '\u3000',
    '"',
    "'",
    '“',
    '”',
    '‘',
    '’',
    '「',
    '」',
    '『',
    '』',
    '《',
    '》',
    '〈',
    '〉',
    '(',
    ')',
    '（',
    '）',
    '[',
    ']',
    '［',
    '］',
    '{',
    '}',
    '｛',
    '｝',
    '<',
    '>',
    ',',
    '.',
    ';',
    ':',
    '!',
    '?',
    '、',
    '，',
    '。',
    '；',
    '：',
    '！',
    '？',
    '…',
    '—',
    '–',
    '·',
    '~',
    '～',
    '／',
    '/',
    '\\',
    '|',
  ].filter(ch => ch.length > 0),
);

function trimEdges(text: string): string {
  let start = 0;
  let end = text.length;
  while (start < end && EDGE_PUNCTUATION.has(text[start])) start += 1;
  while (end > start && EDGE_PUNCTUATION.has(text[end - 1])) end -= 1;
  return text.slice(start, end);
}

/**
 * 辭書鍵與查詢字共用的正規化；回傳空字串代表這個字不值得查。
 *
 * 三件事都不改變語意，只把外觀差異收斂掉：
 * 1. NFKC：全角英數、相容漢字換成標準形。
 * 2. 大小寫與空白：句首大寫、兩個空格不該讓同一個詞查不到。
 * 3. 前後標點：選取常把句號、引號一起圈進來。
 *
 * 中文沒有空白可分，整串就是鍵；這裡不對 CJK 做任何切詞（切錯就查不到）。
 */
export function normalize(raw: string): string {
  if (typeof raw !== 'string') return '';
  let text = raw.normalize('NFKC');
  text = text.replace(/[\u00AD\uFEFF]/g, ' ');
  text = text.replace(/\s+/g, ' ').trim();
  text = trimEdges(text);
  return text.toLowerCase().slice(0, MAX_QUERY_CHARS);
}

// ---------------------------------------------------------------- 解析

export interface ParsedDictionary {
  /** 檔案自己帶的書名；沒有就回 `null`，由匯入端改用檔名。 */
  name: string | null;
  /** 檔案自己帶的方向；沒有就回 `null`。 */
  kind: DictionaryKind | null;
  entries: DictionaryEntry[];
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/** 釋義可能是字串，也可能是多行陣列；兩種都收。 */
function textOf(value: unknown): string | null {
  if (typeof value === 'string') return value.trim() ? value : null;
  if (Array.isArray(value)) {
    const parts = value.filter(
      (item): item is string => typeof item === 'string' && item.trim() !== '',
    );
    return parts.length > 0 ? parts.join('\n') : null;
  }
  return null;
}

function firstString(
  map: Record<string, unknown>,
  keys: readonly string[],
): string | null {
  for (const key of keys) {
    const value = map[key];
    if (typeof value === 'string' && value.trim() !== '') return value;
  }
  return null;
}

/** 釋義裡的 `\n` 是使用者在單行裡打出來的換行，不是真的換行。 */
function unescape(text: string): string {
  return text.replace(/\\n/g, '\n').replace(/\\t/g, '\t');
}

function pushEntry(
  target: DictionaryEntry[],
  headword: string,
  definition: string,
  limit: number,
  fileName?: string,
): void {
  if (target.length >= limit) throw new DictionaryError('too-large', fileName);
  const head = headword.trim();
  const meaning = unescape(definition.trim());
  if (!head || !meaning) return;
  target.push({headword: head, definition: meaning});
}

/** 單筆 JSON 詞條：物件（`{headword, definition}`）或 `[詞頭, 釋義…]`。 */
function jsonEntry(item: unknown): [string, string] | null {
  if (isRecord(item)) {
    const head = firstString(item, ['headword', 'word', 'w', 'term', 'key']);
    const definition = textOf(
      item.definition ??
        item.def ??
        item.d ??
        item.meaning ??
        item.translation ??
        item.value,
    );
    return head && definition ? [head, definition] : null;
  }
  if (Array.isArray(item)) {
    const head = item.find(
      (value): value is string =>
        typeof value === 'string' && value.trim() !== '',
    );
    const rest = item
      .filter((value): value is string => typeof value === 'string')
      .filter(value => value !== head && value.trim() !== '');
    if (!head || rest.length === 0) return null;
    return [head, rest.join('\n')];
  }
  return null;
}

/**
 * JSON 格式（推薦，能帶書名與方向）：
 * ```json
 * { "name": "我的英漢詞典", "kind": "en-zh",
 *   "entries": [ { "headword": "apple", "definition": "n. 蘋果" } ] }
 * ```
 * `entries` 也接受 `[["apple", "n. 蘋果"]]` 或 `{ "apple": "n. 蘋果" }`。
 */
function parseJson(
  body: string,
  fileName: string | undefined,
  limit: number,
): ParsedDictionary {
  let root: unknown;
  try {
    root = JSON.parse(body) as unknown;
  } catch {
    throw new DictionaryError('bad-json', fileName);
  }

  const map = isRecord(root) ? root : null;
  const name = map
    ? typeof map.name === 'string'
      ? map.name
      : typeof map.title === 'string'
        ? map.title
        : null
    : null;
  const kind = map ? kindFromId(map.kind ?? map.type) : null;
  const raw = map ? (map.entries ?? map.words ?? map.data) : root;
  if (raw === null || raw === undefined)
    throw new DictionaryError('no-entries', fileName);

  const entries: DictionaryEntry[] = [];
  if (Array.isArray(raw)) {
    for (const item of raw) {
      const pair = jsonEntry(item);
      if (pair) pushEntry(entries, pair[0], pair[1], limit, fileName);
    }
  } else if (isRecord(raw)) {
    // `{ "apple": "n. 蘋果" }` 這種「詞頭當鍵」的寫法也很常見。
    for (const [head, value] of Object.entries(raw)) {
      const definition = textOf(value);
      if (definition) pushEntry(entries, head, definition, limit, fileName);
    }
  } else {
    throw new DictionaryError('no-entries', fileName);
  }

  return {name: name?.trim() || null, kind, entries};
}

/**
 * 分隔符偵測。順序與 Android 的 `DictionaryParser.detectDelimiter` 完全相同：
 * TAB > `::` > `=` > 逗號。
 *
 * 逗號排最後而且只切第一個，所以 `apple, n. 蘋果, 蘋果樹` 的整串釋義不會被切散。
 */
function detectDelimiter(line: string): string | null {
  if (line.includes('\t')) return '\t';
  if (line.includes('::')) return '::';
  if (line.includes('=')) return '=';
  if (line.includes(',')) return ',';
  return null;
}

/** 分隔文字：一行一條，第一個分隔符左邊是詞頭、右邊是釋義。`# name:`／`# kind:` 可選。 */
function parseDelimited(
  body: string,
  fileName: string | undefined,
  limit: number,
): ParsedDictionary {
  let name: string | null = null;
  let kind: DictionaryKind | null = null;
  let delimiter: string | null = null;
  const entries: DictionaryEntry[] = [];

  for (const match of body.matchAll(/[^\n]+/g)) {
    const rawLine = match[0];
    const line = rawLine.replace(/\r$/, '');
    if (!line.trim()) continue;

    if (line.startsWith('#')) {
      const header = line.replace(/^#+/, '').trim();
      const at = header.indexOf(':');
      if (at > 0) {
        const key = header.slice(0, at).trim().toLowerCase();
        const value = header.slice(at + 1).trim();
        if (key === 'name' && value) name = value;
        if (key === 'kind') kind = kindFromId(value) ?? kind;
      }
      continue;
    }

    // 分隔符由第一行「資料列」決定，之後整份沿用——同一份檔案混用兩種分隔符
    // 只會出現在手改到一半的檔案，中途換猜法比沿用更難解釋。
    if (!delimiter) {
      delimiter = detectDelimiter(line);
      if (!delimiter) throw new DictionaryError('unsupported', fileName);
      if (delimiter === ',' && body.includes('"')) {
        Papa.parse<string[]>(body.slice(match.index), {
          delimiter,
          comments: '#',
          skipEmptyLines: true,
          step({data, errors}) {
            if (errors.length)
              throw new DictionaryError('unsupported', fileName);
            const [head, ...meaning] = data;
            if (head && meaning.length) {
              pushEntry(entries, head, meaning.join(','), limit, fileName);
            }
          },
        });
        break;
      }
    }

    const at = line.indexOf(delimiter);
    if (at <= 0) continue;
    pushEntry(
      entries,
      line.slice(0, at),
      line.slice(at + delimiter.length),
      limit,
      fileName,
    );
  }

  return {name, kind, entries};
}

/**
 * 把一份辭書文字讀成詞條。
 *
 * 格式判斷只有兩條路：開頭是 `{`／`[` 就走 JSON，其餘走分隔文字。
 * 二進位格式（StarDict、DXDC01）在瀏覽器裡沒有對應的解析器，這一層收不到它們。
 */
export function parseDictionaryText(
  text: string,
  fileName?: string,
  limit: number = MAX_ENTRIES,
): ParsedDictionary {
  const body = text.replace(/^\uFEFF/, '').trim();
  if (!body) throw new DictionaryError('empty', fileName);
  if (body.length > MAX_CHARS) throw new DictionaryError('too-large', fileName);
  if (body.startsWith('{') || body.startsWith('['))
    return parseJson(body, fileName, limit);
  return parseDelimited(body, fileName, limit);
}

// ---------------------------------------------------------------- 儲存

function normalizeStored(raw: unknown): UserDictionary | null {
  if (!isRecord(raw)) return null;
  const entries: Record<string, string> = {};
  if (isRecord(raw.entries)) {
    for (const [head, value] of Object.entries(raw.entries)) {
      if (typeof value === 'string' && value.trim() && head.trim()) {
        entries[normalize(head) || head.trim()] = value;
      }
    }
  }
  const name =
    typeof raw.name === 'string' && raw.name.trim() ? raw.name.trim() : '';
  const id = typeof raw.id === 'string' && raw.id ? raw.id : name;
  if (!id || !name) return null;
  return {
    id,
    name,
    kind: kindFromId(raw.kind) ?? 'en-zh',
    source: typeof raw.source === 'string' ? raw.source : '',
    importedAt: typeof raw.importedAt === 'number' ? raw.importedAt : 0,
    entries,
  };
}

function readStore(): UserDictionary[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed: unknown = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed
      .map(item => normalizeStored(item))
      .filter((item): item is UserDictionary => item !== null);
  } catch {
    // 壞掉的一筆資料不該讓整頁打不開：就當作沒匯入過，使用者可以重新匯入。
    return [];
  }
}

function writeStore(list: UserDictionary[]): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(list));
  } catch {
    // 幾乎一定是配額爆掉（QuotaExceededError）。往上丟是為了讓畫面說「寫不進去」，
    // 而不是安靜地什麼都沒發生。
    throw new DictionaryError('store');
  }
}

/** 讀取使用者匯入的辭書。讀不到、格式壞掉、沒有這個鍵，一律當成「一本都沒有」。 */
export async function loadUserDictionaries(): Promise<UserDictionary[]> {
  return readStore();
}

/** 匯入清單用：只帶中繼資料，不把每本書的詞條本體搬進畫面。 */
export async function listDictionaries(): Promise<UserDictionaryMeta[]> {
  return readStore()
    .map(({entries, ...meta}) => ({
      ...meta,
      entryCount: Object.keys(entries).length,
    }))
    .sort((a, b) => b.importedAt - a.importedAt);
}

/** 檔名去掉副檔名。JSON 沒寫 `name` 時拿它當書名。 */
function stripExtension(fileName: string): string {
  return (
    fileName
      .replace(/^.*[\\/]/, '')
      .replace(/\.[^.]+$/, '')
      .trim() || fileName
  );
}

/**
 * 匯入一個檔案。
 *
 * 同名辭書直接覆蓋：使用者按第二次匯入，要的是「換成新版本」，
 * 不是清單裡多一本同名的書。
 */
export async function importDictionaryFile(
  file: File,
  kindHint: DictionaryKind,
): Promise<UserDictionaryMeta> {
  let text: string;
  try {
    text = await file.text();
  } catch {
    throw new DictionaryError('unreadable', file.name);
  }

  const parsed = parseDictionaryText(text, file.name);
  if (parsed.entries.length === 0)
    throw new DictionaryError('no-entries', file.name);

  const entries: Record<string, string> = {};
  for (const entry of parsed.entries) {
    // 詞頭一律以正規化過的寫法當鍵；查詞端用同一支 normalize，兩邊才對得上。
    const key = normalize(entry.headword) || entry.headword.trim();
    if (key) entries[key] = entry.definition;
  }

  const dictionary: UserDictionary = {
    id: newId(),
    name: parsed.name ?? stripExtension(file.name),
    // 檔案裡寫的方向優先：那是作者的本意，比使用者在對話框裡點的分類可信。
    kind: parsed.kind ?? kindHint,
    source: file.name,
    importedAt: Date.now(),
    entries,
  };

  const list = readStore().filter(item => item.name !== dictionary.name);
  writeStore([...list, dictionary]);

  const {entries: saved, ...meta} = dictionary;
  return {...meta, entryCount: Object.keys(saved).length};
}

export async function deleteDictionary(id: string): Promise<boolean> {
  const list = readStore();
  const next = list.filter(item => item.id !== id);
  if (next.length === list.length) return false;
  writeStore(next);
  return true;
}

/** 刪掉全部匯入的辭書。放在資料層，才不會讓設定頁與查詞面板各寫一份鍵名。 */
export async function clearUserDictionaries(): Promise<void> {
  try {
    localStorage.removeItem(STORAGE_KEY);
  } catch {
    // 清不掉就算了：下一次匯入會整包覆寫。
  }
}

// ---------------------------------------------------------------- 查詢

/**
 * 精確查詢。
 *
 * 回傳陣列而不是單一值，因為兩件事：同一個詞可能同時收在好幾本辭書裡，
 * 而同一本辭書也可能有兩條同形詞條（轉檔常見）——使用者有權看到每一條。
 */
export function lookup(
  dicts: UserDictionary[],
  word: string,
): Array<{dict: string; entry: string}> {
  const key = normalize(word);
  if (!key) return [];
  // 匯入的鍵不一定已經正規化過（有人手改過 JSON），所以原樣再試一次。
  const raw = trimEdges(
    word.normalize('NFKC').replace(/\s+/g, ' '),
  ).toLowerCase();
  const candidates = raw && raw !== key ? [key, raw] : [key];
  const hits: Array<{dict: string; entry: string}> = [];
  for (const dict of dicts) {
    const entries = dict?.entries;
    if (!entries || typeof entries !== 'object') continue;
    for (const candidate of candidates) {
      const entry = entries[candidate];
      if (typeof entry === 'string' && entry.trim()) {
        hits.push({dict: dict.name || dict.id, entry});
        break;
      }
    }
  }
  return hits;
}

/**
 * 相近詞條。
 *
 * 前綴優先（打了 `dict` 想找 `dictionary`），再收錄包含關係（CJK 沒有前綴概念，
 * 「語」要能撈到「漢語」）。收滿 MAX_SUGGESTIONS 就停，十萬條的辭書才不會卡住面板。
 */
export function suggestions(dicts: UserDictionary[], word: string): string[] {
  const key = normalize(word);
  if (!key) return [];
  const out: string[] = [];
  const seen = new Set<string>([key]);
  for (const dict of dicts) {
    const entries = dict?.entries;
    if (!entries || typeof entries !== 'object') continue;
    for (const head of Object.keys(entries)) {
      const normalized = normalize(head);
      if (!normalized || seen.has(normalized)) continue;
      const match =
        normalized.startsWith(key) ||
        (key.length >= 2 && normalized.includes(key));
      if (!match) continue;
      seen.add(normalized);
      out.push(head.trim());
      if (out.length >= MAX_SUGGESTIONS) return out;
    }
  }
  return out;
}

// Android DictionaryPack v2. Offsets are absolute big-endian longs.
// Only decode the strings visited during binary search.
const packs = new Map<string, Promise<ArrayBuffer>>();
async function searchPack(kind: string, key: string) {
  let pack = packs.get(kind);
  if (!pack) {
    pack = fetch('/dictionaries/' + kind + '.bin').then(response => {
      if (!response.ok) throw Error(kind);
      return response.arrayBuffer();
    });
    packs.set(kind, pack);
    pack.catch(() => packs.delete(kind));
  }
  const buffer = await pack;
  const data = new DataView(buffer);
  const decoder = new TextDecoder();
  if (
    decoder.decode(new Uint8Array(buffer, 0, 6)) !== 'DXDC01' ||
    data.getUint32(6) !== 2
  )
    return [];
  const offsets = 22 + data.getUint32(10) + data.getUint32(18);
  const count = data.getUint32(14);
  let pos = 0;
  function read() {
    let n = 0;
    for (let shift = 0; shift < 32; shift += 7) {
      const byte = data.getUint8(pos++);
      n |= (byte & 127) << shift;
      if (byte < 128) break;
    }
    const text = decoder.decode(new Uint8Array(buffer, pos, n));
    pos += n;
    return text;
  }
  function at(index: number) {
    pos = Number(data.getBigUint64(offsets + index * 8));
    return read();
  }
  let lo = 0,
    hi = count;
  while (lo < hi) {
    const mid = (lo + hi) >>> 1;
    if (at(mid) < key) lo = mid + 1;
    else hi = mid;
  }
  const hits = [];
  while (lo < count && at(lo++) === key) {
    const head = read();
    hits.push({dict: kind + ' · ' + head, entry: read()});
  }
  return hits;
}

export async function lookupAll(dicts: UserDictionary[], word: string) {
  const key = normalize(word);
  const kinds = /\p{Script=Han}/u.test(key)
    ? ['zh-zh', 'zh-en', 'zh-fr']
    : ['en-zh', 'en-en', 'fr-zh'];
  const results = await Promise.all(
    kinds.map(kind => searchPack(kind, key).catch(() => [])),
  );
  return [...lookup(dicts, word), ...results.flat()];
}
