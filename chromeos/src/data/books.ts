/**
 * 書櫃。
 *
 * 對應 Android 版的 `data/book/**`：匯入的書會**複製**進 App 自己的儲存空間，
 * 重開 App 之後還在，原檔被刪掉也不影響。PWA 版用同樣的心智模型：
 *
 * - 書的位元組放 IndexedDB 的 `blobs`（key = `book:<id>`），跟筆記共用同一個資料庫。
 * - 書的**中介資料**（書名、作者、大小…）放 localStorage。
 *
 * 為什麼中介資料不進 IndexedDB：`db.ts` 只開了 `notes` / `blobs` 兩個 store，
 * 而這次的任務規定不能改既有檔案。中介資料只有幾百位元組，localStorage 的
 * 同步讀取反而讓書櫃首屏不用等非同步，沒有壞處。
 *
 * 另外一個刻意的取捨：**沒有外部 zip 函式庫**。EPUB 就是 ZIP，但我們只需要
 * 「讀中央目錄 → 逐檔解壓」這一段，用瀏覽器內建的 `DecompressionStream`
 * 就夠，不必為了 3KB 的邏輯多背一個依賴。
 */

import { deleteBlob, getBlob, putBlob } from './db';

export type BookFormat = 'mobi' | 'azw3' | 'epub' | 'fb2' | 'txt' | 'md';

export interface ShelfBook {
  /** 檔名 + 大小的雜湊；同一本書重複匯入會落在同一個 id，不會長出兩份。 */
  id: string;
  fileName: string;
  title: string;
  author: string;
  format: BookFormat;
  size: number;
  addedAt: number;
  lastOpenedAt: number;
  /**
   * 來源資料夾；空字串＝「本機書庫」。
   *
   * 書的位元組一律複製進 IndexedDB，所以資料夾被移除、授權過期都不影響已匯入的書
   * ——與 Android 版 `removeFolder(removeBooks = false)` 同一個語意。
   */
  folderId: string;
}

export interface TocEntry {
  title: string;
  chapter: number;
  depth?: number;
}

export interface BookChapter {
  html: string;
  title: string;
}

export interface LoadedBook {
  dispose?: () => void;
  id: string;
  metadata: { title: string; author: string; language: string };
  chapterCount: number;
  toc: TocEntry[];
  readChapter(index: number): Promise<BookChapter>;
  readResource(key: string): Promise<Blob>;
}

const SHELF_KEY = 'docbox.books';
const BLOB_PREFIX = 'book:';
const UNTITLED = '未命名書籍';

/**
 * 開書／匯書失敗的種類。
 *
 * 對應 Android 的 `BookError`：資料層只負責說「哪一種錯」，句子由介面按語言組
 * （見 `LibraryScreen` 的 `bookErrorMessage`）。以前這裡把中文句子往下丟，
 * 介面直接顯示 `error.message`，切成英文法文時那幾句就是整個畫面唯一的殘留中文。
 */
export type BookErrorCode =
  | 'unknownFormat'
  | 'invalidPath'
  | 'fileNotFound'
  | 'fileUnreadable'
  | 'fileEmpty'
  | 'fileTooSmall'
  | 'notEpub'
  | 'notMobi'
  | 'notFb2'
  | 'epubRootfile'
  | 'epubPackage'
  | 'noContent'
  | 'chapterMissing'
  | 'chapterUnreadable'
  | 'corrupt'
  | 'compression'
  | 'parse'
  | 'open';

/**
 * 給 `message` 用的預設句子。
 *
 * 這段中文**不是介面文字**：`ReaderScreen`（不在這次改動範圍內）仍然直接顯示
 * `error.message`，所以訊息得維持原本的繁中句子，否則英文介面的閱讀器會退化成
 * 一串錯誤碼。書櫃那邊走 `error.code` 拿真正的四語翻譯。
 */
const CODE_TEXT: Record<BookErrorCode, string> = {
  unknownFormat: '認不出這個檔案的格式',
  invalidPath: '檔案路徑無效',
  fileNotFound: '找不到這個檔案',
  fileUnreadable: '讀不到這個檔案，授權可能已失效',
  fileEmpty: '這個檔案是空的',
  fileTooSmall: '檔案太小，不像完整的電子書',
  notEpub: '這個檔案不是 EPUB',
  notMobi: '這個檔案不是有效的 MOBI／AZW3',
  notFb2: '這個檔案不是 FB2 電子書',
  epubRootfile: 'EPUB 的 container.xml 沒指定內容清單',
  epubPackage: 'EPUB 的內容清單讀不出來',
  noContent: '這本書沒有可讀的章節',
  chapterMissing: '這個章節不存在',
  chapterUnreadable: '章節檔案讀不出來',
  corrupt: '檔案結構不完整，可能下載不完整',
  compression: '不支援這種壓縮方式',
  parse: '這本書解析失敗',
  open: '無法開啟這個檔案',
};

/**
 * 帶錯誤碼的例外。
 *
 * `detail` 只放語言中立的技術細節（檔名、章節序號、壓縮編號），介面會把它放在
 * 括號裡接在譯文後面 —— 同一個約定在 Android 的 `BookException` 也是這樣。
 */
export class BookError extends Error {
  readonly code: BookErrorCode;
  readonly detail: string;

  constructor(code: BookErrorCode, detail = '') {
    super(detail ? `${CODE_TEXT[code]}（${detail}）` : CODE_TEXT[code]);
    this.name = 'BookError';
    this.code = code;
    this.detail = detail;
  }
}

/** 不是 `BookError` 的例外（IO、OOM…）一律收尾成同一個碼，介面才有句子可顯示。 */
function asBookError(error: unknown, detail = ''): BookError {
  return error instanceof BookError ? error : new BookError('open', detail);
}

// ---------------------------------------------------------------- 書櫃持久化

function readRawShelf(): ShelfBook[] {
  try {
    const raw = localStorage.getItem(SHELF_KEY);
    if (!raw) return [];
    const parsed: unknown = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    // 使用者可能手改 localStorage，也可能留著舊版格式；逐筆驗證比整體信任安全。
    return parsed.filter(isShelfBook);
  } catch {
    return [];
  }
}

function isShelfBook(value: unknown): value is ShelfBook {
  if (!value || typeof value !== 'object') return false;
  const b = value as Partial<ShelfBook>;
  return typeof b.id === 'string' && typeof b.fileName === 'string' && typeof b.title === 'string';
}

function writeRawShelf(books: ShelfBook[]): void {
  localStorage.setItem(SHELF_KEY, JSON.stringify(books));
  window.dispatchEvent(new CustomEvent('docbox:books-changed'));
}

/** 書櫃排序：最近開過的排前面，沒開過的用匯入時間。 */
function byRecency(a: ShelfBook, b: ShelfBook): number {
  const ta = a.lastOpenedAt || a.addedAt;
  const tb = b.lastOpenedAt || b.addedAt;
  return tb - ta;
}

export function loadShelf(): ShelfBook[] {
  return readRawShelf().sort(byRecency);
}

export function formatSize(bytes: number): string {
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  if (bytes >= 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${bytes} B`;
}

/** 書櫃是事件驅動的（只有匯入／刪除會變動），沒有「掃描資料夾」這種事。 */
export async function rescanLibrary(): Promise<{ added: number }> {
  return { added: 0 };
}

/**
 * 穩定 id：檔名 + 大小的 40 位十六進位。
 * 不用 async 的 SubtleCrypto —— id 會在匯入的同步路徑上用到，而且這裡只要
 * 「同一份檔案得到同一個字串」，不是密碼學雜湊。
 */
function bookId(fileName: string, size: number): string {
  const seed = `${fileName}\u0000${size}`;
  let h1 = 0x811c9dc5;
  let h2 = 0x01000193;
  for (let i = 0; i < seed.length; i += 1) {
    const c = seed.charCodeAt(i);
    h1 = (h1 ^ c) >>> 0;
    h1 = Math.imul(h1, 0x01000193) >>> 0;
    h2 = (h2 + c * (i + 7)) >>> 0;
    h2 = Math.imul(h2, 0x85ebca6b) >>> 0;
  }
  const hex = (n: number) => (n >>> 0).toString(16).padStart(8, '0');
  return (hex(h1) + hex(h2) + hex(h1 ^ h2) + hex(Math.imul(h1, h2)) + hex(h1 + h2)).slice(0, 40);
}

// ---------------------------------------------------------------- 格式偵測

function extensionOf(fileName: string): string {
  const dot = fileName.lastIndexOf('.');
  return dot < 0 ? '' : fileName.slice(dot + 1).toLowerCase();
}

function startsWithBytes(bytes: Uint8Array, head: number[]): boolean {
  if (bytes.length < head.length) return false;
  return head.every((byte, i) => bytes[i] === byte);
}

function asciiAt(bytes: Uint8Array, offset: number, length: number): string {
  let out = '';
  for (let i = 0; i < length; i += 1) {
    const byte = bytes[offset + i];
    if (byte === undefined) return out;
    out += String.fromCharCode(byte);
  }
  return out;
}

/** PalmDB 標頭長度：`BookFormat.sniff`／`MobiCodec` 都先讀到這裡才判斷得了容器。 */
const PALMDB_HEADER_BYTES = 78;

/** ZIP 的 EOCD 至少要 22 bytes；比這更短的「EPUB」不可能是完整的壓縮檔。 */
const MIN_ZIP_BYTES = 22;

const MOBI_EXTENSIONS = new Set(['mobi', 'prc', 'azw3', 'azw']);

/**
 * 副檔名 + 魔術位元組都要看。
 *
 * 只看副檔名會被「重新命名的 epub.txt」騙過去，只看魔術位元組則分不出
 * 純文字的 .md 與 .txt（兩者都是普通文字）。兩邊都符合才給答案。
 *
 * 這裡也是**匯入錯誤碼**的第一道關卡：檔案明明叫 .epub 卻不是 EPUB、
 * .mobi 短到放不下 PalmDB 標頭，都在這一刻說清楚，不要等使用者點開才報錯。
 */
export function detectFormat(fileName: string, bytes: Uint8Array): BookFormat {
  const ext = extensionOf(fileName);
  const isZip = startsWithBytes(bytes, [0x50, 0x4b, 0x03, 0x04]);
  const head = asciiAt(bytes, 0, Math.min(bytes.length, 512));
  const looksXml = /^\s*(<\?xml|<FictionBook)/.test(head);
  const looksFb2 = /<FictionBook/i.test(asciiAt(bytes, 0, Math.min(bytes.length, 4096)));
  const palmType = asciiAt(bytes, 60, 8);

  if (ext === 'epub' || ext === 'zip') {
    // 這裡只擋容器格式：3 個字的購物清單 .txt 仍然是合法的書，不能一起擋掉。
    if (bytes.length < MIN_ZIP_BYTES) throw new BookError('fileTooSmall', `${bytes.length} B`);
    if (!isZip) throw new BookError('notEpub', fileName);
    // ZIP 不一定是 EPUB。Android 的 EpubBook 也是靠 container.xml 分辨的。
    if (!looksZipLikeEpub(bytes)) throw new BookError('notEpub', 'META-INF/container.xml');
    return 'epub';
  }
  if (isZip && looksZipLikeEpub(bytes)) return 'epub';

  if (ext === 'fb2') {
    // FictionBook 的根元素一定在檔頭；找不到就是別的 XML（或根本不是書）。
    if (!looksFb2) throw new BookError('notFb2', fileName);
    return 'fb2';
  }
  if (looksFb2) return 'fb2';

  if (MOBI_EXTENSIONS.has(ext)) {
    if (bytes.length < PALMDB_HEADER_BYTES) {
      throw new BookError('fileTooSmall', `${bytes.length} B`);
    }
    if (palmType !== 'BOOKMOBI' && palmType !== 'TEXtREAd') {
      throw new BookError('notMobi', fileName);
    }
    return ext === 'azw3' ? 'azw3' : 'mobi';
  }

  if ((ext === 'txt' || ext === 'text' || ext === 'log') && !isZip) return 'txt';
  if ((ext === 'md' || ext === 'markdown') && !isZip) return 'md';
  // 沒有副檔名的檔案（README、LICENSE）多半是純文字，但二進位檔要擋掉，
  // 否則一個沒有副檔名的 PDF 會被當成 txt 丟進閱讀器顯示成一堆亂碼。
  if (ext === '' && !isZip && !looksXml && isProbablyText(bytes)) return 'txt';
  throw new BookError('unknownFormat', ext ? `.${ext}` : 'no extension');
}

/** 純文字判斷：前 512 位元組不能有 NUL 或 C0 控制字元（\t\n\r 除外）。 */
function isProbablyText(bytes: Uint8Array): boolean {
  const head = bytes.subarray(0, Math.min(bytes.length, 512));
  for (const byte of head) {
    if (byte === 0) return false;
    if (byte < 0x09 || (byte > 0x0d && byte < 0x20)) return false;
  }
  return true;
}

/** ZIP 裡有 `META-INF/container.xml` 才算 EPUB。副檔名不明時靠這招認出來。 */
function looksZipLikeEpub(bytes: Uint8Array): boolean {
  const names = safeEntryNames(bytes);
  return names.includes('META-INF/container.xml');
}

function safeEntryNames(bytes: Uint8Array): string[] {
  try {
    return [...readZipDirectory(bytes).keys()];
  } catch {
    return [];
  }
}

// ---------------------------------------------------------------- 極簡 ZIP

interface ZipEntry {
  /** 中央目錄記錄的**資料**起點（不是本地標頭起點），解壓直接從這裡切。 */
  dataOffset: number;
  method: number;
  compressedSize: number;
  uncompressedSize: number;
}

const SIG_EOCD = 0x06054b50;
const SIG_CDIR = 0x02014b50;
const SIG_LOCAL = 0x04034b50;

function u16(view: DataView, at: number): number {
  return view.getUint16(at, true);
}

function u32(view: DataView, at: number): number {
  return view.getUint32(at, true);
}

/**
 * 讀中央目錄。
 *
 * 關鍵細節：**壓縮大小要取中央目錄的**，不是本地標頭的。串流式壓縮
 * （EPUB 產生器很常用）會把本地標頭的 compressedSize 寫成 0，
 * 真正的值放在資料後面的 data descriptor 裡；用本地標頭會解出空檔案。
 */
export function readZipDirectory(bytes: Uint8Array): Map<string, ZipEntry> {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  const entries = new Map<string, ZipEntry>();

  // EOCD 在檔尾，註解最長 65535，所以要往後找到 -22-65535。
  let eocd = -1;
  const floor = Math.max(0, bytes.length - 22 - 0xffff);
  for (let i = bytes.length - 22; i >= floor; i -= 1) {
    if (u32(view, i) === SIG_EOCD) {
      eocd = i;
      break;
    }
  }
  if (eocd < 0) throw new BookError('corrupt', 'no end-of-central-directory');

  const count = u16(view, eocd + 10);
  const cdOffset = u32(view, eocd + 16);
  if (count === 0xffff || cdOffset === 0xffffffff) throw new BookError('corrupt', 'zip64');

  let cursor = cdOffset;
  for (let i = 0; i < count; i += 1) {
    if (cursor + 46 > bytes.length || u32(view, cursor) !== SIG_CDIR) break;
    const method = u16(view, cursor + 10);
    const compressedSize = u32(view, cursor + 20);
    const uncompressedSize = u32(view, cursor + 24);
    const nameLen = u16(view, cursor + 28);
    const extraLen = u16(view, cursor + 30);
    const commentLen = u16(view, cursor + 32);
    const localOffset = u32(view, cursor + 42);
    const name = decodeUtf8(bytes.subarray(cursor + 46, cursor + 46 + nameLen));

    // 本地標頭長度可變（name/extra），所以要真的跳一次才知道資料在哪。
    if (localOffset + 30 <= bytes.length && u32(view, localOffset) === SIG_LOCAL) {
      const localNameLen = u16(view, localOffset + 26);
      const localExtraLen = u16(view, localOffset + 28);
      entries.set(name, {
        dataOffset: localOffset + 30 + localNameLen + localExtraLen,
        method,
        compressedSize,
        uncompressedSize,
      });
    }
    cursor += 46 + nameLen + extraLen + commentLen;
  }

  if (entries.size === 0) throw new BookError('corrupt', 'empty central directory');
  return entries;
}

/**
 * `Uint8Array` → `ArrayBuffer`。
 *
 * TS 5.7 之後 `Uint8Array` 帶了 buffer 的泛型參數，`Uint8Array<ArrayBufferLike>`
 * 不能直接丟進 `Blob`（可能指向 SharedArrayBuffer）。複製一份成真正的 ArrayBuffer
 * 是最省事又不會出錯的解法；單章的圖片也就幾百 KB，複製成本可忽略。
 */
function toBuffer(data: Uint8Array): ArrayBuffer {
  const copy = new Uint8Array(data.byteLength);
  copy.set(data);
  return copy.buffer;
}

async function inflateRaw(data: Uint8Array): Promise<Uint8Array> {
  // 沒有 DecompressionStream 時 ZIP 根本解不開，只能當成「結構讀不出來」。
  if (typeof DecompressionStream === 'undefined') throw new BookError('corrupt', 'no DecompressionStream');
  const stream = new Blob([toBuffer(data)]).stream().pipeThrough(new DecompressionStream('deflate-raw'));
  const buffer = await new Response(stream).arrayBuffer();
  return new Uint8Array(buffer);
}

async function readZipEntry(bytes: Uint8Array, entry: ZipEntry): Promise<Uint8Array> {
  const raw = bytes.subarray(entry.dataOffset, entry.dataOffset + entry.compressedSize);
  if (entry.method === 0) return raw;
  if (entry.method === 8) return inflateRaw(raw);
  throw new BookError('compression', `method ${entry.method}`);
}

// ---------------------------------------------------------------- 編碼工具

function decodeUtf8(bytes: Uint8Array): string {
  return new TextDecoder('utf-8', { fatal: false }).decode(bytes);
}

function decodeText(bytes: Uint8Array): string {
  // BOM / 宣告的編碼幾乎都是 UTF-8；GB18030 之類的舊檔會變亂碼，但這裡不猜。
  if (startsWithBytes(bytes, [0xef, 0xbb, 0xbf])) return decodeUtf8(bytes.subarray(3));
  return decodeUtf8(bytes);
}

function parseXml(text: string): Document {
  const doc = new DOMParser().parseFromString(text, 'application/xml');
  if (doc.getElementsByTagName('parsererror').length > 0) throw new BookError('parse');
  return doc;
}

/** 路徑正規化：處理 `../` 與前導 `/`，再把 `%20` 之類的解回來。 */
export function resolvePath(baseDir: string, href: string): string {
  let decoded = href;
  try {
    decoded = decodeURIComponent(href);
  } catch {
    decoded = href;
  }
  const clean = decoded.split('#')[0] ?? '';
  if (clean === '') return '';
  const parts = clean.startsWith('/') ? [] : baseDir.split('/').filter(Boolean);
  for (const segment of clean.split('/')) {
    if (segment === '' || segment === '.') continue;
    if (segment === '..') parts.pop();
    else parts.push(segment);
  }
  return parts.join('/');
}

function dirName(path: string): string {
  const slash = path.lastIndexOf('/');
  return slash < 0 ? '' : path.slice(0, slash);
}

function baseName(path: string): string {
  const slash = path.lastIndexOf('/');
  return slash < 0 ? path : path.slice(slash + 1);
}

function mimeOf(path: string): string {
  const ext = extensionOf(path);
  const map: Record<string, string> = {
    jpg: 'image/jpeg',
    jpeg: 'image/jpeg',
    png: 'image/png',
    gif: 'image/gif',
    webp: 'image/webp',
    svg: 'image/svg+xml',
    css: 'text/css',
    js: 'text/javascript',
    ttf: 'font/ttf',
    otf: 'font/otf',
    woff: 'font/woff',
    woff2: 'font/woff2',
    mp3: 'audio/mpeg',
    mp4: 'video/mp4',
  };
  return map[ext] ?? 'application/octet-stream';
}

// ---------------------------------------------------------------- EPUB

interface ManifestItem {
  id: string;
  href: string;
  mediaType: string;
  properties: string;
}

interface EpubDocument {
  opfPath: string;
  opfDir: string;
  metadata: { title: string; author: string; language: string };
  spine: ManifestItem[];
  manifest: Map<string, ManifestItem>;
  toc: TocEntry[];
}

function firstText(doc: Document, tag: string): string {
  const el = doc.getElementsByTagName(tag)[0];
  return (el?.textContent ?? '').trim();
}

function parseContainer(containerXml: string): string {
  const doc = parseXml(containerXml);
  const rootfile = doc.getElementsByTagName('rootfile')[0];
  const path = rootfile?.getAttribute('full-path') ?? '';
  if (!path) throw new BookError('epubRootfile', 'container.xml');
  return resolvePath('', path);
}

function parseOpf(opfText: string, opfPath: string): EpubDocument {
  const doc = parseXml(opfText);
  const opfDir = dirName(opfPath);

  const manifest = new Map<string, ManifestItem>();
  for (const item of Array.from(doc.getElementsByTagName('item'))) {
    const id = item.getAttribute('id') ?? '';
    const href = item.getAttribute('href') ?? '';
    if (!id || !href) continue;
    manifest.set(id, {
      id,
      href: resolvePath(opfDir, href),
      mediaType: item.getAttribute('media-type') ?? '',
      properties: item.getAttribute('properties') ?? '',
    });
  }
  if (manifest.size === 0) throw new BookError('epubPackage', opfPath);

  const spineEl = doc.getElementsByTagName('spine')[0];
  const spine: ManifestItem[] = [];
  for (const ref of Array.from(doc.getElementsByTagName('itemref'))) {
    if (ref.getAttribute('linear') === 'no') continue;
    const item = manifest.get(ref.getAttribute('idref') ?? '');
    if (item) spine.push(item);
  }
  if (spine.length === 0) throw new BookError('noContent', 'empty spine');

  const metadata = {
    title: firstText(doc, 'dc:title') || firstText(doc, 'title'),
    author: firstText(doc, 'dc:creator') || firstText(doc, 'creator'),
    language: firstText(doc, 'dc:language') || firstText(doc, 'language'),
  };

  return { opfPath, opfDir, metadata, spine, manifest, toc: [] };
}

interface RawTocLink {
  title: string;
  /** 解析後、去掉 #fragment 的檔名；對不到 spine 時是空字串。 */
  path: string;
  depth: number;
}

/** EPUB3 導覽文件：`nav[epub:type=toc]` 裡的巢狀 `<ol>`。 */
function parseNavDoc(navText: string, navPath: string): RawTocLink[] {
  const out: RawTocLink[] = [];
  const dir = dirName(navPath);
  let doc: Document;
  try {
    doc = new DOMParser().parseFromString(navText, 'text/html');
  } catch {
    return out;
  }
  const navs = Array.from(doc.getElementsByTagName('nav'));
  const tocNav =
    navs.find((nav) => (nav.getAttribute('epub:type') ?? nav.getAttribute('type') ?? '') === 'toc') ??
    navs[0];
  if (!tocNav) return out;

  const walk = (ol: Element, depth: number) => {
    for (const li of Array.from(ol.children)) {
      if (li.tagName.toLowerCase() !== 'li') continue;
      const anchor = Array.from(li.children).find((child) => child.tagName.toLowerCase() === 'a');
      const label = (anchor?.textContent ?? Array.from(li.children)[0]?.textContent ?? '').trim();
      const href = anchor?.getAttribute('href') ?? '';
      if (label) out.push({ title: label, path: resolvePath(dir, href), depth });
      const sub = Array.from(li.children).find((child) => child.tagName.toLowerCase() === 'ol');
      if (sub) walk(sub, depth + 1);
    }
  };

  const first = Array.from(tocNav.children).find((child) => child.tagName.toLowerCase() === 'ol');
  if (first) walk(first, 0);
  return out;
}

/** EPUB2 `toc.ncx`：`navMap` 裡的巢狀 `navPoint`。 */
function parseNcx(ncxText: string, ncxPath: string): RawTocLink[] {
  const out: RawTocLink[] = [];
  const dir = dirName(ncxPath);
  let doc: Document;
  try {
    doc = parseXml(ncxText);
  } catch {
    return out;
  }
  const walk = (parent: Element, depth: number) => {
    for (const point of Array.from(parent.children)) {
      if (point.tagName.toLowerCase() !== 'navpoint') continue;
      const label = (point.getElementsByTagName('text')[0]?.textContent ?? '').trim();
      const src = point.getElementsByTagName('content')[0]?.getAttribute('src') ?? '';
      if (label) out.push({ title: label, path: resolvePath(dir, src), depth });
      walk(point, depth + 1);
    }
  };
  const navMap = doc.getElementsByTagName('navMap')[0];
  if (navMap) walk(navMap, 0);
  return out;
}

/**
 * XHTML → 安全的 HTML 片段。
 *
 * 為什麼一定要淨化：章節內容來自使用者自己的檔案，`innerHTML` 會照單全收，
 * 一個 `<img onerror>` 就能把整個書櫃的 localStorage 讀走。這裡只留白名單標籤，
 * 其餘剝掉；連結與圖片改寫成書內的 blob URL 或章節索引。
 */
function sanitizeChapter(rawHtml: string, resolve: (path: string) => { chapter: number } | null): string {
  const doc = new DOMParser().parseFromString(rawHtml, 'text/html');
  const body = doc.body;
  if (!body) return '';

  const dropTags = new Set([
    'SCRIPT', 'STYLE', 'IFRAME', 'OBJECT', 'EMBED', 'LINK', 'META', 'BASE', 'FORM', 'INPUT',
    'BUTTON', 'TEXTAREA', 'SELECT', 'NOSCRIPT', 'TEMPLATE',
  ]);
  const walker = doc.createTreeWalker(body, NodeFilter.SHOW_ELEMENT, null);
  const doomed: Element[] = [];
  let node: Node | null = walker.nextNode();
  while (node) {
    const el = node as Element;
    const tag = el.tagName.toUpperCase();
    if (dropTags.has(tag)) {
      doomed.push(el);
    } else {
      for (const attr of Array.from(el.attributes)) {
        const name = attr.name.toLowerCase();
        const value = attr.value.trim();
        const isUrl = /^(href|src|xlink:href|srcset|action|formaction|poster|data)$/.test(name);
        const dangerous = isUrl && /^\s*(javascript|vbscript|data:text\/html)/i.test(value);
        // `on*` 事件屬性是 XHTML 內嵌腳本的主要途徑，一律不留。
        if (name.startsWith('on') || dangerous) el.removeAttribute(attr.name);
      }
      if (tag === 'A') rewriteAnchor(el, resolve);
      if (tag === 'IMG') rewriteImage(el);
    }
    node = walker.nextNode();
  }
  for (const el of doomed) el.remove();

  return body.innerHTML;
}

function rewriteAnchor(el: Element, resolve: (path: string) => { chapter: number } | null): void {
  const href = el.getAttribute('href');
  if (!href) return;
  if (href.startsWith('#')) return; // 章節內錨點留著，瀏覽器自己會跳。
  const target = resolve(href);
  // 書內連結改寫成章節索引（data-chapter），由閱讀器攔下來翻章；
  // 直接給 href 會讓 iframe 外的整頁導航走，書就沒了。
  el.removeAttribute('href');
  if (target) el.setAttribute('data-chapter', String(target.chapter));
}

function rewriteImage(el: Element): void {
  const src = el.getAttribute('src');
  if (!src || src.startsWith('blob:')) return;
  // 真正的 blob URL 在 readChapter 裡填；這裡先標記成待解析。
  el.setAttribute('data-resource', src);
  el.removeAttribute('src');
}

async function loadEpub(bytes: Uint8Array): Promise<LoadedBook> {
  const zip = readZipDirectory(bytes);
  const containerEntry = zip.get('META-INF/container.xml');
  if (!containerEntry) throw new BookError('notEpub', 'META-INF/container.xml');
  const containerXml = decodeText(await readZipEntry(bytes, containerEntry));
  const opfPath = parseContainer(containerXml);

  const opfEntry = zip.get(opfPath);
  if (!opfEntry) throw new BookError('epubPackage', opfPath);
  const book = parseOpf(decodeText(await readZipEntry(bytes, opfEntry)), opfPath);

  // 目錄：先找 EPUB3 的 nav（manifest properties 有 `nav`），再退回 EPUB2 的 ncx。
  let rawToc: RawTocLink[] = [];
  const navItem = [...book.manifest.values()].find((item) => item.properties.split(/\s+/).includes('nav'));
  if (navItem) {
    const entry = zip.get(navItem.href);
    if (entry) rawToc = parseNavDoc(decodeText(await readZipEntry(bytes, entry)), navItem.href);
  }
  if (rawToc.length === 0) {
    const ncxItem =
      [...book.manifest.values()].find((item) => item.mediaType.includes('dtbncx')) ??
      [...book.manifest.values()].find((item) => item.href.toLowerCase().endsWith('.ncx'));
    if (ncxItem) {
      const entry = zip.get(ncxItem.href);
      if (entry) rawToc = parseNcx(decodeText(await readZipEntry(bytes, entry)), ncxItem.href);
    }
  }

  const spineIndexByPath = new Map<string, number>();
  book.spine.forEach((item, index) => {
    if (!spineIndexByPath.has(item.href)) spineIndexByPath.set(item.href, index);
  });

  const toc: TocEntry[] = [];
  for (const link of rawToc) {
    const chapter = spineIndexByPath.get(link.path);
    if (chapter === undefined) continue;
    // 同一章有多個目錄節點是正常的（分節標題），全部保留，靠 depth 縮排。
    toc.push({ title: link.title, chapter, depth: link.depth });
  }
  if (toc.length === 0) {
    book.spine.forEach((item, index) => toc.push({ title: baseName(item.href), chapter: index, depth: 0 }));
  }

  const blobUrls: string[] = [];
  const chapterTitles = new Map<number, string>();

  const resolveInside = (base: string, href: string) => {
    const path = resolvePath(dirName(base), href);
    const chapter = spineIndexByPath.get(path);
    return chapter === undefined ? null : { chapter };
  };

  const readResource = async (key: string): Promise<Blob> => {
    const path = resolvePath(book.opfDir, key);
    const entry = zip.get(path);
    if (!entry) throw new BookError('chapterUnreadable', path);
    const data = await readZipEntry(bytes, entry);
    return new Blob([toBuffer(data)], { type: mimeOf(path) });
  };

  return {
    id: '',
    metadata: book.metadata,
    chapterCount: book.spine.length,
    toc,
    async readChapter(index: number): Promise<BookChapter> {
      const item = book.spine[index];
      if (!item) throw new BookError('chapterMissing', String(index));

      // 上一章用過的 blob URL 在這裡回收，否則長篇小說會把圖片全留在記憶體裡。
      while (blobUrls.length > 0) URL.revokeObjectURL(blobUrls.pop() ?? '');

      const entry = zip.get(item.href);
      if (!entry) throw new BookError('chapterMissing', item.href);
      const html = decodeText(await readZipEntry(bytes, entry));
      const clean = sanitizeChapter(html, (href) => resolveInside(item.href, href));

      // 淨化完的片段要塞進真正的 document 才能取用 data-resource / data-chapter。
      const holder = document.createElement('div');
      holder.innerHTML = clean;
      for (const img of Array.from(holder.querySelectorAll('img'))) {
        const key = img.getAttribute('data-resource') ?? '';
        img.removeAttribute('data-resource');
        const target = resolvePath(dirName(item.href), key);
        const blobEntry = zip.get(target);
        if (!blobEntry) continue;
        const data = await readZipEntry(bytes, blobEntry);
        const url = URL.createObjectURL(new Blob([toBuffer(data)], { type: mimeOf(target) }));
        blobUrls.push(url);
        img.setAttribute('src', url);
        img.setAttribute('loading', 'lazy');
      }
      for (const link of Array.from(holder.querySelectorAll('a[data-chapter]'))) {
        link.setAttribute('data-chapter', link.getAttribute('data-chapter') ?? '');
      }

      let title = chapterTitles.get(index) ?? '';
      if (!title) {
        const fromToc = toc.find((entry2) => entry2.chapter === index);
        const heading = holder.querySelector('h1, h2, h3');
        title = fromToc?.title || heading?.textContent?.trim() || `第 ${index + 1} 章`;
        chapterTitles.set(index, title);
      }
      return { html: holder.innerHTML, title };
    },
    readResource,
  };
}

// ---------------------------------------------------------------- FB2

interface Fb2Document {
  metadata: { title: string; author: string; language: string };
  chapters: string[];
  toc: TocEntry[];
  binaries: Map<string, Blob>;
}

function fb2Text(el: Element | undefined): string {
  return (el?.textContent ?? '').replace(/\s+/g, ' ').trim();
}

function fb2ChildrenToHtml(source: Element, images: Map<string, string>): string {
  const parts: string[] = [];
  for (const child of Array.from(source.children)) {
    const tag = child.tagName.toLowerCase();
    if (tag === 'title') {
      parts.push(`<div class="fb2-title">${fb2ChildrenToHtml(child, images)}</div>`);
    } else if (tag === 'p') {
      parts.push(`<p class="fb2-p">${escapeForHtml(child)}</p>`);
    } else if (tag === 'image') {
      const href = child.getAttribute('l:href') ?? child.getAttributeNS('http://www.w3.org/1999/xlink', 'href') ?? '';
      const id = href.replace(/^#/, '');
      const url = images.get(id);
      if (url) parts.push(`<img class="fb2-image" src="${url}" loading="lazy" alt="" />`);
    } else if (tag === 'empty-line') {
      parts.push('<br />');
    } else if (tag === 'epigraph') {
      parts.push(`<div class="fb2-epigraph">${fb2ChildrenToHtml(child, images)}</div>`);
    } else if (tag === 'poem' || tag === 'cite' || tag === 'annotation') {
      parts.push(`<div class="fb2-${tag}">${fb2ChildrenToHtml(child, images)}</div>`);
    } else if (tag === 'section') {
      parts.push(`<section>${fb2ChildrenToHtml(child, images)}</section>`);
    } else if (child.children.length > 0) {
      parts.push(fb2ChildrenToHtml(child, images));
    }
  }
  return parts.join('');
}

/** 把一個元素序列化成純文字再跳脫；FB2 的段落內可能有 `<emphasis>` 之類的內嵌標記。 */
function escapeForHtml(el: Element): string {
  const clone = el.cloneNode(true) as Element;
  // 只留下粗體／斜體這兩個安全又常用的內嵌樣式。
  for (const tag of ['emphasis', 'strong', 'strikethrough', 'sub', 'sup', 'code']) {
    for (const node of Array.from(clone.getElementsByTagName(tag))) {
      const replacement = document.createElement(
        tag === 'emphasis' ? 'em' : tag === 'strong' ? 'strong' : tag === 'strikethrough' ? 's' : tag,
      );
      replacement.textContent = node.textContent ?? '';
      node.parentNode?.replaceChild(replacement, node);
    }
  }
  for (const node of Array.from(clone.querySelectorAll('*'))) {
    if (!['EM', 'STRONG', 'S', 'SUB', 'SUP', 'CODE'].includes(node.tagName)) {
      node.replaceWith(document.createTextNode(node.textContent ?? ''));
    }
  }
  return clone.innerHTML;
}

async function loadFb2(bytes: Uint8Array): Promise<LoadedBook> {
  const doc = parseXml(decodeText(bytes));
  const description = doc.getElementsByTagName('description')[0];
  const titleInfo = description?.getElementsByTagName('title-info')[0];
  const metadata = {
    title: fb2Text(titleInfo?.getElementsByTagName('book-title')[0]),
    author: [fb2Text(titleInfo?.getElementsByTagName('first-name')[0]), fb2Text(titleInfo?.getElementsByTagName('last-name')[0])]
      .filter(Boolean)
      .join(' '),
    language: fb2Text(titleInfo?.getElementsByTagName('lang')[0]),
  };

  const binaries = new Map<string, Blob>();
  const images = new Map<string, string>();
  for (const binary of Array.from(doc.getElementsByTagName('binary'))) {
    const id = binary.getAttribute('id') ?? '';
    if (!id) continue;
    const mime = binary.getAttribute('content-type') ?? 'image/jpeg';
    const base64 = (binary.textContent ?? '').replace(/\s+/g, '');
    if (!base64) continue;
    // atob 只吃 latin1，先轉成 byte 陣列再包 Blob。
    const raw = atob(base64);
    const data = new Uint8Array(raw.length);
    for (let i = 0; i < raw.length; i += 1) data[i] = raw.charCodeAt(i);
    const blob = new Blob([data], { type: mime });
    binaries.set(id, blob);
    images.set(id, URL.createObjectURL(blob));
  }

  const body = doc.getElementsByTagName('body')[0];
  const topSections = body ? Array.from(body.children).filter((c) => c.tagName.toLowerCase() === 'section') : [];

  const chapters: string[] = [];
  const toc: TocEntry[] = [];

  const collectToc = (section: Element, index: number, depth: number) => {
    const subtitle = fb2Text(section.getElementsByTagName('title')[0]);
    toc.push({ title: subtitle || `第 ${index + 1} 章`, chapter: index, depth });
    for (const child of Array.from(section.children)) {
      if (child.tagName.toLowerCase() === 'section') collectToc(child, index, depth + 1);
    }
  };

  if (topSections.length > 0) {
    topSections.forEach((section, index) => {
      chapters.push(fb2ChildrenToHtml(section, images));
      collectToc(section, index, 0);
    });
  } else if (body) {
    chapters.push(fb2ChildrenToHtml(body, images));
    toc.push({ title: metadata.title || '第 1 章', chapter: 0, depth: 0 });
  }
  if (chapters.length === 0) throw new BookError('noContent', 'empty body');

  return {
    id: '',
    metadata,
    chapterCount: chapters.length,
    toc,
    async readChapter(index: number): Promise<BookChapter> {
      const html = chapters[index];
      if (html === undefined) throw new BookError('chapterMissing', String(index));
      const entry = toc.find((e) => e.chapter === index);
      return { html, title: entry?.title ?? `第 ${index + 1} 章` };
    },
    async readResource(key: string): Promise<Blob> {
      const id = key.replace(/^#/, '');
      const blob = binaries.get(id);
      if (!blob) throw new BookError('chapterUnreadable', id);
      return blob;
    },
  };
}

// ---------------------------------------------------------------- TXT / MD

const CHAPTER_TARGET = 3000;

/**
 * 純文字切章。
 *
 * Android 版是「先找空行分段，累積到約 3000 字就切」。3000 這個數字不是
 * 隨便挑的：它大約是一頁 16px 正文的兩三倍，翻頁時剛好不會覺得章節碎，
 * 又不會大到單章渲染超過一帧。
 */
function splitPlainText(text: string, markdown: boolean): string[] {
  const lines = text.replace(/\r\n?/g, '\n').split('\n');
  const chapters: string[] = [];
  let buffer: string[] = [];
  let size = 0;

  const flush = () => {
    const bodyText = buffer.join('\n').trim();
    if (bodyText) chapters.push(bodyText);
    buffer = [];
    size = 0;
  };

  for (let i = 0; i < lines.length; i += 1) {
    const line = lines[i] ?? '';
    // Markdown 的 `## ` 是作者自己標的章節邊界，比字數更可信。
    const headingBreak = markdown && /^##\s+/.test(line) && size > 0;
    if (headingBreak) flush();
    buffer.push(line);
    size += line.length + 1;
    const atBlank = line.trim() === '' && i + 1 < lines.length && (lines[i + 1] ?? '').trim() !== '';
    if (size >= CHAPTER_TARGET && atBlank) flush();
  }
  flush();
  return chapters.length > 0 ? chapters : [''];
}

function plainTitle(text: string, fallback: string): string {
  const firstLine = text.trim().split('\n')[0] ?? '';
  const heading = /^#{1,6}\s+(.+)$/.exec(firstLine);
  if (heading?.[1]) return heading[1].trim();
  if (firstLine && firstLine.length <= 40 && !/[。！？.!?]$/.test(firstLine)) return firstLine.trim();
  return fallback;
}

/**
 * 目錄用的章節標籤。純文字書沒有標題，退回第一行遠比「1」「2」「3」好用；
 * 但書名不能這樣取（書名要有意義），所以這裡另外一支。
 */
function chapterLabel(source: string, index: number): string {
  const firstLine = (source.trim().split('\n')[0] ?? '').trim();
  const heading = /^#{1,6}\s+(.+)$/.exec(firstLine);
  if (heading?.[1]) return heading[1].trim();
  if (firstLine) return firstLine.length > 24 ? `${firstLine.slice(0, 24)}…` : firstLine;
  return `${index + 1}`;
}

async function loadPlainText(
  bytes: Uint8Array,
  format: 'txt' | 'md',
  fallbackTitle: string,
): Promise<LoadedBook> {
  const text = decodeText(bytes);
  const markdown = format === 'md';
  const parts = splitPlainText(text, markdown);
  const title = plainTitle(text, fallbackTitle);

  return {
    id: '',
    metadata: { title, author: '', language: '' },
    chapterCount: parts.length,
    toc: parts.map((part, index) => ({
      title: chapterLabel(part, index),
      chapter: index,
      depth: 0,
    })),
    async readChapter(index: number): Promise<BookChapter> {
      const source = parts[index];
      if (source === undefined) throw new BookError('chapterMissing', String(index));
      if (markdown) {
        // Markdown 章節交給呼叫端用共用的 MarkdownRenderer 渲染，這裡只給原文；
        // 包成 <pre> 會讓富文字全變成純文字，反而比不渲染更糟。
        return { html: source, title: chapterLabel(source, index) };
      }
      const escaped = source
        .split(/\n{2,}/)
        .map((para) => `<p>${para.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/\n/g, '<br />')}</p>`)
        .join('\n');
      return { html: escaped, title: chapterLabel(source, index) };
    },
    async readResource(): Promise<Blob> {
      throw new BookError('chapterUnreadable', 'plain text');
    },
  };
}

// ---------------------------------------------------------------- 對外 API

async function readFileBytes(file: File): Promise<Uint8Array> {
  let buffer: ArrayBuffer;
  try {
    buffer = await file.arrayBuffer();
  } catch {
    // 檔案被別的程式搬走／刪掉，或沙箱授權在讀的途中失效。
    throw new BookError('fileUnreadable', file.name);
  }
  if (buffer.byteLength === 0) throw new BookError('fileEmpty', file.name);
  return new Uint8Array(buffer);
}

/**
 * 檔名 → 書名。
 *
 * 檔名可能完全取不出名字（`.epub`、只有副檔名的殘檔），那時用呼叫端給的
 * `fallback`（介面傳 `libraryUntitledBook`，四語都翻好）；再不行才用資料層
 * 自己的最後手段，至少清單上不會出現一格空白。
 */
function titleFromFileName(fileName: string, fallback = UNTITLED): string {
  const stripped = fileName.replace(/\.[^.]+$/, '').trim();
  return stripped || fallback;
}

/**
 * 匯入一本書：複製位元組進 IndexedDB，中介資料寫進 localStorage。
 *
 * 「複製」是刻意的，不是偷懶：Android 版匯入後就算原檔刪掉也讀得到，
 * 使用者的心智模型是「書進了我的書櫃」。PWA 版若只存 File 控制代碼
 * （`showOpenFilePicker` 的 handle），重整頁面就得重新要授權，那就不是書櫃了。
 *
 * `folderId` 是「這本書從哪個資料夾收進來的」；空字串代表直接匯入。
 * 同一本書（同檔名、同大小）從資料夾再收到一次時，只補上來源，不動位元組。
 */
export async function importBook(file: File, folderId = '', fallbackTitle = UNTITLED): Promise<ShelfBook> {
  if (!file.name.trim()) throw new BookError('invalidPath');
  if (file.size === 0) throw new BookError('fileEmpty', file.name);

  const bytes = await readFileBytes(file);
  const format = detectFormat(file.name, bytes);

  // 先解析一次中介資料：書櫃卡片要顯示書名與作者，不能等到開書才知道。
  let title = titleFromFileName(file.name, fallbackTitle);
  let author = '';
  try {
    if (format==='mobi' || format==='azw3') {
      const parsed = await palm(file,format);
      try {
        const metadata = parsed.getMetadata();
        title = metadata.title || title;
        author = metadata.author.join(', ');
      } finally { parsed.destroy(); }
    } else
    if (format === 'epub') {
      const zip = readZipDirectory(bytes);
      const container = zip.get('META-INF/container.xml');
      // container.xml 是 EPUB 的定義本身：沒有它就不是 EPUB，detectFormat 已經擋過
      // 一次，這裡再確認是因為「zip 裡有 container.xml」與「那句話讀得出來」是兩件事。
      if (!container) throw new BookError('notEpub', 'META-INF/container.xml');
      const opfPath = parseContainer(decodeText(await readZipEntry(bytes, container)));
      const opf = zip.get(opfPath);
      if (!opf) throw new BookError('epubPackage', opfPath);
      const parsed = parseOpf(decodeText(await readZipEntry(bytes, opf)), opfPath);
      title = parsed.metadata.title || title;
      author = parsed.metadata.author;
    } else if (format === 'fb2') {
      const doc = parseXml(decodeText(bytes));
      const info = doc.getElementsByTagName('description')[0]?.getElementsByTagName('title-info')[0];
      title = fb2Text(info?.getElementsByTagName('book-title')[0]) || title;
      author =
        [fb2Text(info?.getElementsByTagName('first-name')[0]), fb2Text(info?.getElementsByTagName('last-name')[0])]
          .filter(Boolean)
          .join(' ') || '';
    } else {
      title = plainTitle(decodeText(bytes), title) || title;
    }
  } catch (error) {
    // 中介資料讀不出來有兩種情況，要分清楚：
    // 1. 書的**結構**壞了（沒有 rootfile／manifest／spine）——那本書永遠開不了，
    //    現在就報錯，比收進書櫃、等使用者點開才失敗誠實。
    // 2. 只是書名解析不到——那不是匯入失敗，書名退回檔名就好。
    if (error instanceof BookError) throw error;
  }

  const id = bookId(file.name, file.size);
  const now = Date.now();
  const shelf = readRawShelf();
  const existing = shelf.find((b) => b.id === id);

  await putBlob(`${BLOB_PREFIX}${id}`, new Blob([toBuffer(bytes)], { type: mimeOf(file.name) }));

  const record: ShelfBook = {
    id,
    fileName: file.name,
    title: title || fallbackTitle,
    author,
    format,
    size: file.size,
    addedAt: existing?.addedAt ?? now,
    lastOpenedAt: existing?.lastOpenedAt ?? 0,
    // 使用者主動匯入的檔案沒有資料夾；只有掃描資料夾時才帶 folderId。
    folderId: existing?.folderId || folderId,
  };
  const next = [record, ...shelf.filter((b) => b.id !== id)];
  writeRawShelf(next);
  return record;
}

/** `HomeScreen` 匯入 PDF／電子書時用的名字，語意與 `importBook` 相同。 */
export const addBook = importBook;

export async function removeBook(id: string): Promise<void> {
  const shelf = readRawShelf();
  writeRawShelf(shelf.filter((b) => b.id !== id));
  try {
    await deleteBlob(`${BLOB_PREFIX}${id}`);
  } catch {
    // 位元組本來就不在（例如匯入途中失敗）不算錯。
  }
}

/**
 * 「只移除資料夾登記」。
 *
 * 與 Android 的 `removeFolder(removeBooks = false)` 同一個語意：書留著，
 * 只是不再是「這個資料夾來的」，於是它們回到本機書庫（`folderId` = 空字串），
 * 不會因為使用者移除了一個資料夾就無聲無息地少掉幾十本。
 */
export function detachBooksFromFolder(folderId: string): number {
  if (!folderId) return 0;
  const shelf = readRawShelf();
  const affected = shelf.filter((b) => b.folderId === folderId);
  if (affected.length === 0) return 0;
  writeRawShelf(shelf.map((b) => (b.folderId === folderId ? { ...b, folderId: '' } : b)));
  return affected.length;
}

export async function openBook(id: string): Promise<LoadedBook> {
  const shelf = readRawShelf();
  const record = shelf.find((b) => b.id === id);
  if (!record) throw new BookError('fileNotFound', id);

  const blob = await getBlob(`${BLOB_PREFIX}${id}`);
  if (!blob) throw new BookError('fileNotFound', record.fileName);

  const bytes = new Uint8Array(await blob.arrayBuffer());
  const format = detectFormat(record.fileName, bytes);

  let loaded: LoadedBook;
  try {
    if (format === 'epub') loaded = await loadEpub(bytes);
    else if (format === 'fb2') loaded = await loadFb2(bytes);
    else if (format==='mobi' || format==='azw3') loaded = await loadPalm(new File([blob],record.fileName),format);
    else loaded = await loadPlainText(bytes, format, record.title);
  } catch (error) {
    // 解析器偶爾會丟出不是我們自己發的例外（DOMParser、TextDecoder、記憶體）。
    // 那些沒有碼可翻，統一收成 open，介面才有一句人話。
    throw asBookError(error, record.fileName);
  }

  const book: LoadedBook = {
    ...loaded,
    id,
    metadata: {
      title: loaded.metadata.title || record.title,
      author: loaded.metadata.author || record.author,
      language: loaded.metadata.language,
    },
  };

  // 開書就更新「最近開啟」，書櫃首屏才排得對。
  const now = Date.now();
  writeRawShelf(shelf.map((b) => (b.id === id ? { ...b, lastOpenedAt: now } : b)));
  return book;
}

/** 讓閱讀器可以回寫進度相關的欄位（目前只有 lastOpenedAt 會在 openBook 更新）。 */
export function touchBook(id: string): void {
  const shelf = readRawShelf();
  const now = Date.now();
  writeRawShelf(shelf.map((b) => (b.id === id ? { ...b, lastOpenedAt: now } : b)));
}

// Resolve EPUB 3 and EPUB 2 covers from the original local copy, including old imports.
export async function readCover(book: ShelfBook): Promise<Blob | undefined> {
  const source = await getBlob(BLOB_PREFIX + book.id);
  if (!source) return;
  if (book.format==='mobi' || book.format==='azw3') {
    const parsed = await palm(new File([source],book.fileName),book.format);
    try {
      const url = parsed.getCoverImage();
      if (url?.startsWith('blob:')) return await (await fetch(url)).blob();
    } finally { parsed.destroy(); }
    return;
  }
  if (book.format === 'fb2') {
    const doc = parseXml(decodeText(new Uint8Array(await source.arrayBuffer())));
    const image = doc.querySelector('coverpage image');
    const id = image?.getAttributeNS('http://www.w3.org/1999/xlink','href')?.slice(1);
    const binary = id ? doc.getElementById(id) : null;
    if (binary?.textContent) return new Blob([Uint8Array.from(atob(binary.textContent), c=>c.charCodeAt(0))],{type:binary.getAttribute('content-type') || 'image/jpeg'});
    return;
  }
  const bytes = new Uint8Array(await source.arrayBuffer());
  const zip = readZipDirectory(bytes);
  const container = zip.get('META-INF/container.xml');
  if (!container) return;
  const path = parseContainer(decodeText(await readZipEntry(bytes,container)));
  const entry = zip.get(path);
  if (!entry) return;
  const xml = decodeText(await readZipEntry(bytes,entry));
  const manifest = parseOpf(xml,path).manifest;
  const id = parseXml(xml).querySelector('meta[name="cover"]')?.getAttribute('content');
  const items = Array.from(manifest.values());
  const cover = items.find(item=>item.properties.split(/\s+/).includes('cover-image'))
    ?? manifest.get(id || 'cover') ?? items.find(item=>/cover\.(jpg|jpeg|png|webp)$/i.test(item.href));
  if (!cover?.mediaType.startsWith('image/')) return;
  const file = zip.get(cover.href) ?? zip.get(decodeURIComponent(cover.href));
  if (file) return new Blob([new Uint8Array(await readZipEntry(bytes,file))],{type:cover.mediaType});
}

async function palm(file: File, format: 'mobi'|'azw3') {
  const {initMobiFile,initKf8File} = await import('@lingo-reader/mobi-parser');
  return format==='azw3' ? initKf8File(file) : initMobiFile(file);
}

async function loadPalm(file: File,format: 'mobi'|'azw3'):Promise<LoadedBook> {
  const parsed = await palm(file,format);
  const spine = parsed.getSpine();
  const meta = parsed.getMetadata();
  const resolve = (href:string) => {
    const id = parsed.resolveHref(href)?.id;
    const chapter = spine.findIndex(item=>item.id===id);
    return chapter<0 ? null : {chapter};
  };
  const toc:TocEntry[] = [];
  function add(items:MobiLink[],depth=0) {
    for (const item of items) {
      const target = resolve(item.href);
      if (target) toc.push({...target,title:item.label,depth});
      if (item.children) add(item.children,depth+1);
    }
  }
  add(parsed.getToc() ?? []);
  return {
    id:'', metadata:{title:meta.title,author:meta.author.join(', '),language:meta.language},
    chapterCount:spine.length, toc, dispose:()=>parsed.destroy(),
    async readChapter(index) {
      const item = parsed.loadChapter(spine[index].id);
      if (!item) throw new BookError('open',file.name);
      return {html:sanitizeChapter(item.html,resolve),title:toc.find(t=>t.chapter===index)?.title ?? meta.title};
    },
    async readResource() { throw new BookError('fileNotFound'); },
  };
}
interface MobiLink {href:string;label:string;children?:MobiLink[]}
