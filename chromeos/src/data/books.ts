/**
 * 書櫃。
 *
 * 有目錄授權的 MOBI / AZW3 使用原始檔，其餘書籍保留本機副本。
 * - 書的位元組放 IndexedDB 的 `blobs`（key = `book:<id>`），跟筆記共用同一個資料庫。
 * - 書的**中介資料**（書名、作者、大小…）放 localStorage。
 *
 * EPUB 的中央目錄由 JSZip 讀取。匯入只讀封裝資訊，開書時才解壓各章節與圖片。
 */

import type {MobiLink} from 'foliate-js/mobi.js';
import {bookFolderKey, getHandle, ensurePermission} from './folder';
import type JSZip from 'jszip';
import {deleteBlob, getBlob, putBlob} from './db';

export type BookFormat =
  'mobi' | 'azw3' | 'epub' | 'fb2' | 'txt' | 'md' | 'pdf';

export interface ShelfBook {
  /** PDF 另含來源資料夾，避免不同系列的同名卷互相覆蓋。同一本書重複匯入會落在同一個 id，不會長出兩份。 */
  id: string;
  fileName: string;
  title: string;
  author: string;
  format: BookFormat;
  size: number;
  addedAt: number;
  lastOpenedAt: number;
  /** 只有連結的書需要從目錄控制代碼還原路徑。 */
  sourcePath?: string[];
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
  metadata: {title: string; author: string; language: string};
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
  return (
    typeof b.id === 'string' &&
    typeof b.fileName === 'string' &&
    typeof b.title === 'string'
  );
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
export async function rescanLibrary(): Promise<{added: number}> {
  return {added: 0};
}

/**
 * 穩定 id：檔名 + 大小的 40 位十六進位。
 * 不用 async 的 SubtleCrypto —— id 會在匯入的同步路徑上用到，而且這裡只要
 * 「同一份檔案得到同一個字串」，不是密碼學雜湊。
 */
function bookId(seed: string): string {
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
  return (
    hex(h1) +
    hex(h2) +
    hex(h1 ^ h2) +
    hex(Math.imul(h1, h2)) +
    hex(h1 + h2)
  ).slice(0, 40);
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
async function inspectBook(
  fileName: string,
  bytes: Uint8Array,
): Promise<
  | {format: 'epub'; zip: JSZip}
  | {format: Exclude<BookFormat, 'epub'>; zip?: never}
> {
  const ext = extensionOf(fileName);
  const isZip = startsWithBytes(bytes, [0x50, 0x4b, 0x03, 0x04]);
  const head = asciiAt(bytes, 0, Math.min(bytes.length, 512));
  if (ext === 'pdf') {
    if (!asciiAt(bytes, 0, Math.min(bytes.length, 1024)).includes('%PDF-'))
      throw new BookError('corrupt', fileName);
    return {format: 'pdf'};
  }
  const looksXml = /^\s*(<\?xml|<FictionBook)/.test(head);
  const looksFb2 = /<FictionBook/i.test(
    asciiAt(bytes, 0, Math.min(bytes.length, 4096)),
  );
  const palmType = asciiAt(bytes, 60, 8);

  if (ext === 'epub' || ext === 'zip') {
    // 這裡只擋容器格式：3 個字的購物清單 .txt 仍然是合法的書，不能一起擋掉。
    if (bytes.length < MIN_ZIP_BYTES)
      throw new BookError('fileTooSmall', `${bytes.length} B`);
    if (!isZip) throw new BookError('notEpub', fileName);
  }
  if (isZip) {
    const zip = await readZipDirectory(bytes);
    if (zip.file('META-INF/container.xml')) return {format: 'epub', zip};
    if (ext === 'epub' || ext === 'zip')
      throw new BookError('notEpub', 'META-INF/container.xml');
  }

  if (ext === 'fb2') {
    // FictionBook 的根元素一定在檔頭；找不到就是別的 XML（或根本不是書）。
    if (!looksFb2) throw new BookError('notFb2', fileName);
    return {format: 'fb2'};
  }
  if (looksFb2) return {format: 'fb2'};

  if (MOBI_EXTENSIONS.has(ext)) {
    if (bytes.length < PALMDB_HEADER_BYTES) {
      throw new BookError('fileTooSmall', `${bytes.length} B`);
    }
    if (palmType !== 'BOOKMOBI' && palmType !== 'TEXtREAd') {
      throw new BookError('notMobi', fileName);
    }
    return {format: ext === 'azw3' ? 'azw3' : 'mobi'};
  }

  if ((ext === 'txt' || ext === 'text' || ext === 'log') && !isZip)
    return {format: 'txt'};
  if ((ext === 'md' || ext === 'markdown') && !isZip) return {format: 'md'};
  // 沒有副檔名的檔案（README、LICENSE）多半是純文字，但二進位檔要擋掉，
  // 否則一個沒有副檔名的 PDF 會被當成 txt 丟進閱讀器顯示成一堆亂碼。
  if (ext === '' && !isZip && !looksXml && isProbablyText(bytes))
    return {format: 'txt'};
  throw new BookError('unknownFormat', ext ? `.${ext}` : 'no extension');
}

export async function detectFormat(
  fileName: string,
  bytes: Uint8Array,
): Promise<BookFormat> {
  return (await inspectBook(fileName, bytes)).format;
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

/** JSZip reads the central directory once and inflates entries on demand. */
export async function readZipDirectory(bytes: Uint8Array): Promise<JSZip> {
  const {default: Zip} = await import('jszip');
  try {
    return await Zip.loadAsync(bytes);
  } catch (error) {
    if (
      error instanceof Error &&
      /compression method|compression unknown/i.test(error.message)
    ) {
      throw new BookError('compression');
    }
    throw new BookError('notEpub', 'META-INF/container.xml');
  }
}

async function readPackage(zip: JSZip) {
  const container = zip.file('META-INF/container.xml');
  if (!container) throw new BookError('notEpub', 'META-INF/container.xml');
  const path = parseContainer(await container.async('string'));
  const entry = zip.file(path);
  if (!entry) throw new BookError('epubPackage', path);
  const xml = await entry.async('string');
  return {book: parseOpf(xml, path), xml};
}

// ---------------------------------------------------------------- 編碼工具

function decodeUtf8(bytes: Uint8Array): string {
  return new TextDecoder('utf-8', {fatal: false}).decode(bytes);
}

function decodeText(bytes: Uint8Array): string {
  // BOM / 宣告的編碼幾乎都是 UTF-8；GB18030 之類的舊檔會變亂碼，但這裡不猜。
  if (startsWithBytes(bytes, [0xef, 0xbb, 0xbf]))
    return decodeUtf8(bytes.subarray(3));
  return decodeUtf8(bytes);
}

function parseXml(text: string): Document {
  const doc = new DOMParser().parseFromString(text, 'application/xml');
  if (doc.getElementsByTagName('parsererror').length > 0)
    throw new BookError('parse');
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
  metadata: {title: string; author: string; language: string};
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

  return {opfPath, opfDir, metadata, spine, manifest, toc: []};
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
    navs.find(
      nav =>
        (nav.getAttribute('epub:type') ?? nav.getAttribute('type') ?? '') ===
        'toc',
    ) ?? navs[0];
  if (!tocNav) return out;

  const walk = (ol: Element, depth: number) => {
    for (const li of Array.from(ol.children)) {
      if (li.tagName.toLowerCase() !== 'li') continue;
      const anchor = Array.from(li.children).find(
        child => child.tagName.toLowerCase() === 'a',
      );
      const label = (
        anchor?.textContent ??
        Array.from(li.children)[0]?.textContent ??
        ''
      ).trim();
      const href = anchor?.getAttribute('href') ?? '';
      if (label) out.push({title: label, path: resolvePath(dir, href), depth});
      const sub = Array.from(li.children).find(
        child => child.tagName.toLowerCase() === 'ol',
      );
      if (sub) walk(sub, depth + 1);
    }
  };

  const first = Array.from(tocNav.children).find(
    child => child.tagName.toLowerCase() === 'ol',
  );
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
      const label = (
        point.getElementsByTagName('text')[0]?.textContent ?? ''
      ).trim();
      const src =
        point.getElementsByTagName('content')[0]?.getAttribute('src') ?? '';
      if (label) out.push({title: label, path: resolvePath(dir, src), depth});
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
function sanitizeChapter(
  rawHtml: string,
  resolve: (path: string) => {chapter: number} | null,
): string {
  const doc = new DOMParser().parseFromString(rawHtml, 'text/html');
  const body = doc.body;
  if (!body) return '';

  const dropTags = new Set([
    'SCRIPT',
    'STYLE',
    'IFRAME',
    'OBJECT',
    'EMBED',
    'LINK',
    'META',
    'BASE',
    'FORM',
    'INPUT',
    'BUTTON',
    'TEXTAREA',
    'SELECT',
    'NOSCRIPT',
    'TEMPLATE',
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
        const isUrl =
          /^(href|src|xlink:href|srcset|action|formaction|poster|data)$/.test(
            name,
          );
        const dangerous =
          isUrl && /^\s*(javascript|vbscript|data:text\/html)/i.test(value);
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

function rewriteAnchor(
  el: Element,
  resolve: (path: string) => {chapter: number} | null,
): void {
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

async function loadEpub(zip: JSZip): Promise<LoadedBook> {
  const {book} = await readPackage(zip);

  // 目錄：先找 EPUB3 的 nav（manifest properties 有 `nav`），再退回 EPUB2 的 ncx。
  let rawToc: RawTocLink[] = [];
  const navItem = [...book.manifest.values()].find(item =>
    item.properties.split(/\s+/).includes('nav'),
  );
  if (navItem) {
    const entry = zip.file(navItem.href);
    if (entry) rawToc = parseNavDoc(await entry.async('string'), navItem.href);
  }
  if (rawToc.length === 0) {
    const ncxItem =
      [...book.manifest.values()].find(item =>
        item.mediaType.includes('dtbncx'),
      ) ??
      [...book.manifest.values()].find(item =>
        item.href.toLowerCase().endsWith('.ncx'),
      );
    if (ncxItem) {
      const entry = zip.file(ncxItem.href);
      if (entry) rawToc = parseNcx(await entry.async('string'), ncxItem.href);
    }
  }

  const spineIndexByPath = new Map<string, number>();
  book.spine.forEach((item, index) => {
    if (!spineIndexByPath.has(item.href))
      spineIndexByPath.set(item.href, index);
  });

  const toc: TocEntry[] = [];
  for (const link of rawToc) {
    const chapter = spineIndexByPath.get(link.path);
    if (chapter === undefined) continue;
    // 同一章有多個目錄節點是正常的（分節標題），全部保留，靠 depth 縮排。
    toc.push({title: link.title, chapter, depth: link.depth});
  }
  if (toc.length === 0) {
    book.spine.forEach((item, index) =>
      toc.push({title: baseName(item.href), chapter: index, depth: 0}),
    );
  }

  const blobUrls: string[] = [];
  const chapterTitles = indexTitles(toc);

  const resolveInside = (base: string, href: string) => {
    const path = resolvePath(dirName(base), href);
    const chapter = spineIndexByPath.get(path);
    return chapter === undefined ? null : {chapter};
  };

  const readResource = async (key: string): Promise<Blob> => {
    const path = resolvePath(book.opfDir, key);
    const entry = zip.file(path);
    if (!entry) throw new BookError('chapterUnreadable', path);
    const data = await entry.async('arraybuffer');
    return new Blob([data], {type: mimeOf(path)});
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

      const entry = zip.file(item.href);
      if (!entry) throw new BookError('chapterMissing', item.href);
      const html = await entry.async('string');
      const clean = sanitizeChapter(html, href =>
        resolveInside(item.href, href),
      );

      // 淨化完的片段要塞進真正的 document 才能取用 data-resource / data-chapter。
      const holder = document.createElement('div');
      holder.innerHTML = clean;
      for (const img of Array.from(holder.querySelectorAll('img'))) {
        const key = img.getAttribute('data-resource') ?? '';
        img.removeAttribute('data-resource');
        const target = resolvePath(dirName(item.href), key);
        const blobEntry = zip.file(target);
        if (!blobEntry) continue;
        const data = await blobEntry.async('arraybuffer');
        const url = URL.createObjectURL(
          new Blob([data], {type: mimeOf(target)}),
        );
        blobUrls.push(url);
        img.setAttribute('src', url);
        img.setAttribute('loading', 'lazy');
      }

      let title = chapterTitles.get(index) ?? '';
      if (!title) {
        const heading = holder.querySelector('h1, h2, h3');
        title = heading?.textContent?.trim() || `第 ${index + 1} 章`;
        chapterTitles.set(index, title);
      }
      return {html: holder.innerHTML, title};
    },
    readResource,
    dispose() {
      for (const url of blobUrls) URL.revokeObjectURL(url);
      blobUrls.length = 0;
    },
  };
}

/** Nested headings can point to the same chapter. Keep the first as its title. */
function indexTitles(toc: readonly TocEntry[]): Map<number, string> {
  const titles = new Map<number, string>();
  for (const {chapter, title} of toc) {
    if (!titles.has(chapter)) titles.set(chapter, title);
  }
  return titles;
}

// ---------------------------------------------------------------- FB2

function fb2Text(el: Element | undefined): string {
  return (el?.textContent ?? '').replace(/\s+/g, ' ').trim();
}

function fb2ChildrenToHtml(
  source: Element,
  images: Map<string, string>,
): string {
  const parts: string[] = [];
  for (const child of Array.from(source.children)) {
    const tag = child.tagName.toLowerCase();
    if (tag === 'title') {
      parts.push(
        `<div class="fb2-title">${fb2ChildrenToHtml(child, images)}</div>`,
      );
    } else if (tag === 'p') {
      parts.push(`<p class="fb2-p">${escapeForHtml(child)}</p>`);
    } else if (tag === 'image') {
      const href =
        child.getAttribute('l:href') ??
        child.getAttributeNS('http://www.w3.org/1999/xlink', 'href') ??
        '';
      const id = href.replace(/^#/, '');
      const url = images.get(id);
      if (url)
        parts.push(
          `<img class="fb2-image" src="${url}" loading="lazy" alt="" />`,
        );
    } else if (tag === 'empty-line') {
      parts.push('<br />');
    } else if (tag === 'epigraph') {
      parts.push(
        `<div class="fb2-epigraph">${fb2ChildrenToHtml(child, images)}</div>`,
      );
    } else if (tag === 'poem' || tag === 'cite' || tag === 'annotation') {
      parts.push(
        `<div class="fb2-${tag}">${fb2ChildrenToHtml(child, images)}</div>`,
      );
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
  for (const tag of [
    'emphasis',
    'strong',
    'strikethrough',
    'sub',
    'sup',
    'code',
  ]) {
    for (const node of Array.from(clone.getElementsByTagName(tag))) {
      const replacement = document.createElement(
        tag === 'emphasis'
          ? 'em'
          : tag === 'strong'
            ? 'strong'
            : tag === 'strikethrough'
              ? 's'
              : tag,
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
    author: [
      fb2Text(titleInfo?.getElementsByTagName('first-name')[0]),
      fb2Text(titleInfo?.getElementsByTagName('last-name')[0]),
    ]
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
    const blob = new Blob([data], {type: mime});
    binaries.set(id, blob);
    images.set(id, URL.createObjectURL(blob));
  }

  const body = doc.getElementsByTagName('body')[0];
  const topSections = body
    ? Array.from(body.children).filter(
        c => c.tagName.toLowerCase() === 'section',
      )
    : [];

  const chapters: string[] = [];
  const toc: TocEntry[] = [];

  const collectToc = (section: Element, index: number, depth: number) => {
    const subtitle = fb2Text(section.getElementsByTagName('title')[0]);
    toc.push({title: subtitle || `第 ${index + 1} 章`, chapter: index, depth});
    for (const child of Array.from(section.children)) {
      if (child.tagName.toLowerCase() === 'section')
        collectToc(child, index, depth + 1);
    }
  };

  if (topSections.length > 0) {
    topSections.forEach((section, index) => {
      chapters.push(fb2ChildrenToHtml(section, images));
      collectToc(section, index, 0);
    });
  } else if (body) {
    chapters.push(fb2ChildrenToHtml(body, images));
    toc.push({title: metadata.title || '第 1 章', chapter: 0, depth: 0});
  }
  if (chapters.length === 0) throw new BookError('noContent', 'empty body');
  const titles = indexTitles(toc);

  return {
    id: '',
    metadata,
    chapterCount: chapters.length,
    toc,
    async readChapter(index: number): Promise<BookChapter> {
      const html = chapters[index];
      if (html === undefined)
        throw new BookError('chapterMissing', String(index));
      return {html, title: titles.get(index) ?? `第 ${index + 1} 章`};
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
    const atBlank =
      line.trim() === '' &&
      i + 1 < lines.length &&
      (lines[i + 1] ?? '').trim() !== '';
    if (size >= CHAPTER_TARGET && atBlank) flush();
  }
  flush();
  return chapters.length > 0 ? chapters : [''];
}

function plainTitle(text: string, fallback: string): string {
  const firstLine = text.trim().split('\n')[0] ?? '';
  const heading = /^#{1,6}\s+(.+)$/.exec(firstLine);
  if (heading?.[1]) return heading[1].trim();
  if (firstLine && firstLine.length <= 40 && !/[。！？.!?]$/.test(firstLine))
    return firstLine.trim();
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
  if (firstLine)
    return firstLine.length > 24 ? `${firstLine.slice(0, 24)}…` : firstLine;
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
    metadata: {title, author: '', language: ''},
    chapterCount: parts.length,
    toc: parts.map((part, index) => ({
      title: chapterLabel(part, index),
      chapter: index,
      depth: 0,
    })),
    async readChapter(index: number): Promise<BookChapter> {
      const source = parts[index];
      if (source === undefined)
        throw new BookError('chapterMissing', String(index));
      if (markdown) {
        // Markdown 章節交給呼叫端用共用的 MarkdownRenderer 渲染，這裡只給原文；
        // 包成 <pre> 會讓富文字全變成純文字，反而比不渲染更糟。
        return {html: source, title: chapterLabel(source, index)};
      }
      const escaped = source
        .split(/\n{2,}/)
        .map(
          para =>
            `<p>${para.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/\n/g, '<br />')}</p>`,
        )
        .join('\n');
      return {html: escaped, title: chapterLabel(source, index)};
    },
    async readResource(): Promise<Blob> {
      throw new BookError('chapterUnreadable', 'plain text');
    },
  };
}

// ---------------------------------------------------------------- 對外 API

/** 整批只更新一次書架，避免每卷觸發重新排序及封面讀取。 */
export function linkPalmBooks<T extends {file: File; path?: string[]}>(
  files: T[],
  folderId: string,
  fallback: string,
) {
  const shelf = readRawShelf();
  const existing = new Map(shelf.map(book => [book.id, book]));
  const copies = new Set(
    shelf
      .filter(book => book.folderId === folderId && !book.sourcePath)
      .map(book => book.fileName),
  );
  const links: ShelfBook[] = [];
  const remaining: T[] = [];
  for (const entry of files) {
    const {file, path} = entry;
    const ext = extensionOf(file.name);
    if (!path || !MOBI_EXTENSIONS.has(ext) || !file.size) {
      remaining.push(entry);
      continue;
    }
    const id = bookId(`mobi\u0000${folderId}\u0000${path.join('/')}`);
    if (copies.has(file.name) || existing.has(id)) continue;
    links.push({
      id,
      folderId,
      sourcePath: path,
      fileName: file.name,
      title: titleFromFileName(file.name, fallback),
      author: '',
      format: ext === 'azw3' || ext === 'azw' ? 'azw3' : 'mobi',
      size: file.size,
      addedAt: Date.now(),
      lastOpenedAt: 0,
    });
  }
  if (links.length) writeRawShelf([...links, ...shelf]);
  return {added: links.length, remaining};
}

async function sourceOf(book: ShelfBook, prompt = false) {
  if (!book.sourcePath) return getBlob(BLOB_PREFIX + book.id);
  const root = await getHandle(bookFolderKey(book.folderId));
  if (!root) throw new BookError('fileNotFound', book.fileName);
  try {
    if (prompt && !(await ensurePermission(root, 'read')))
      throw new BookError('fileUnreadable', book.fileName);
    let dir = root;
    for (const name of book.sourcePath.slice(0, -1))
      dir = await dir.getDirectoryHandle(name);
    return await (await dir.getFileHandle(book.fileName)).getFile();
  } catch {
    throw new BookError('fileUnreadable', book.fileName);
  }
}

async function readFileBytes(file: File): Promise<Uint8Array> {
  let buffer: ArrayBuffer;
  try {
    // 整套漫畫可能有數 GB，辨識 PDF 只需要檔頭。
    buffer = await (
      extensionOf(file.name) === 'pdf' ||
      MOBI_EXTENSIONS.has(extensionOf(file.name))
        ? file.slice(0, 1024)
        : file
    ).arrayBuffer();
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
 * 資料夾內的 PDF 以資料夾和檔名識別，單獨匯入則沿用檔名和大小。
 */
export async function importBook(
  file: File,
  folderId = '',
  fallbackTitle = UNTITLED,
): Promise<ShelfBook> {
  if (!file.name.trim()) throw new BookError('invalidPath');
  if (file.size === 0) throw new BookError('fileEmpty', file.name);

  const bytes = await readFileBytes(file);
  const {format, zip} = await inspectBook(file.name, bytes);

  // 先解析一次中介資料：書櫃卡片要顯示書名與作者，不能等到開書才知道。
  let title = titleFromFileName(file.name, fallbackTitle);
  let author = '';
  try {
    if (format === 'mobi' || format === 'azw3') {
      const parsed = await palm(file);
      try {
        const metadata = parsed.metadata;
        title = metadata.title || title;
        author = metadata.author?.join(', ') ?? '';
      } finally {
        parsed.destroy();
      }
    } else if (format === 'epub') {
      const {book: parsed} = await readPackage(zip);
      title = parsed.metadata.title || title;
      author = parsed.metadata.author;
    } else if (format === 'fb2') {
      const doc = parseXml(decodeText(bytes));
      const info = doc
        .getElementsByTagName('description')[0]
        ?.getElementsByTagName('title-info')[0];
      title = fb2Text(info?.getElementsByTagName('book-title')[0]) || title;
      author =
        [
          fb2Text(info?.getElementsByTagName('first-name')[0]),
          fb2Text(info?.getElementsByTagName('last-name')[0]),
        ]
          .filter(Boolean)
          .join(' ') || '';
    } else if (format !== 'pdf') {
      title = plainTitle(decodeText(bytes), title) || title;
    }
  } catch (error) {
    // 中介資料讀不出來有兩種情況，要分清楚：
    // 1. 書的**結構**壞了（沒有 rootfile／manifest／spine）——那本書永遠開不了，
    //    現在就報錯，比收進書櫃、等使用者點開才失敗誠實。
    // 2. 只是書名解析不到——那不是匯入失敗，書名退回檔名就好。
    if (error instanceof BookError) throw error;
  }

  const id =
    format === 'pdf' && folderId
      ? bookId(`pdf\u0000${folderId}\u0000${file.name}`)
      : bookId(`${file.name}\u0000${file.size}`);
  const now = Date.now();
  // 直接儲存 File.slice() 可能保留外部檔案的參照。串流複製 PDF，確保來源搬走後仍可閱讀。
  const copy =
    format === 'pdf' || format === 'mobi' || format === 'azw3'
      ? await new Response(file.stream(), {
          headers: {
            'Content-Type':
              format === 'pdf' ? 'application/pdf' : mimeOf(file.name),
          },
        }).blob()
      : file.slice(0, file.size, mimeOf(file.name));
  await putBlob(`${BLOB_PREFIX}${id}`, copy);

  const shelf = readRawShelf();
  const existing = shelf.find(b => b.id === id);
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
  const next = [record, ...shelf.filter(b => b.id !== id)];
  writeRawShelf(next);
  return record;
}

/** `HomeScreen` 匯入 PDF／電子書時用的名字，語意與 `importBook` 相同。 */
export const addBook = importBook;

export async function removeBook(id: string): Promise<void> {
  const shelf = readRawShelf();
  writeRawShelf(shelf.filter(b => b.id !== id));
  try {
    await deleteBlob(`${BLOB_PREFIX}${id}`);
  } catch {
    // 位元組本來就不在（例如匯入途中失敗）不算錯。
  }
}

/** 解除連結時只保留本機副本，來源檔案不受影響。 */
export function detachBooksFromFolder(folderId: string): number {
  if (!folderId) return 0;
  const shelf = readRawShelf();
  const affected = shelf.filter(b => b.folderId === folderId);
  if (affected.length === 0) return 0;
  writeRawShelf(
    shelf
      .filter(b => b.folderId !== folderId || !b.sourcePath)
      .map(b => (b.folderId === folderId ? {...b, folderId: ''} : b)),
  );
  return affected.length;
}

export async function openShelfPdf(book: ShelfBook) {
  const blob = await getBlob(BLOB_PREFIX + book.id);
  if (!blob || book.format !== 'pdf')
    throw new BookError('fileNotFound', book.fileName);
  touchBook(book.id);
  return blob;
}

export async function openBook(id: string): Promise<LoadedBook> {
  const shelf = readRawShelf();
  const record = shelf.find(b => b.id === id);
  if (!record) throw new BookError('fileNotFound', id);
  if (record.format === 'pdf')
    throw new BookError('unknownFormat', record.fileName);

  const blob = await sourceOf(record, true);
  if (!blob) throw new BookError('fileNotFound', record.fileName);

  const file = new File([blob], record.fileName);
  const bytes = await readFileBytes(file);
  const {format, zip} = await inspectBook(record.fileName, bytes);

  let loaded: LoadedBook;
  try {
    if (format === 'epub') loaded = await loadEpub(zip);
    else if (format === 'fb2') loaded = await loadFb2(bytes);
    else if (format === 'mobi' || format === 'azw3')
      loaded = await loadPalm(file);
    else if (format === 'pdf')
      throw new BookError('unknownFormat', record.fileName);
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
  touchBook(id);
  return book;
}

/** 讓閱讀器可以回寫進度相關的欄位（目前只有 lastOpenedAt 會在 openBook 更新）。 */
export function touchBook(id: string): void {
  const shelf = readRawShelf();
  const now = Date.now();
  writeRawShelf(shelf.map(b => (b.id === id ? {...b, lastOpenedAt: now} : b)));
}

// Resolve EPUB 3 and EPUB 2 covers from the original local copy, including old imports.
export async function readCover(book: ShelfBook): Promise<Blob | undefined> {
  const source = await sourceOf(book);
  if (!source) return;
  if (book.format === 'pdf') return (await import('./pdf')).pdfCover(source);
  if (book.format === 'mobi' || book.format === 'azw3') {
    const parsed = await palm(source);
    try {
      return await parsed.getCover();
    } finally {
      parsed.destroy();
    }
  }
  if (book.format === 'fb2') {
    const doc = parseXml(
      decodeText(new Uint8Array(await source.arrayBuffer())),
    );
    const image = doc.querySelector('coverpage image');
    const id = image
      ?.getAttributeNS('http://www.w3.org/1999/xlink', 'href')
      ?.slice(1);
    const binary = id ? doc.getElementById(id) : null;
    if (binary?.textContent)
      return new Blob(
        [Uint8Array.from(atob(binary.textContent), c => c.charCodeAt(0))],
        {type: binary.getAttribute('content-type') || 'image/jpeg'},
      );
    return;
  }
  const bytes = new Uint8Array(await source.arrayBuffer());
  const zip = await readZipDirectory(bytes);
  if (!zip.file('META-INF/container.xml')) return;
  const {
    book: {manifest},
    xml,
  } = await readPackage(zip);
  const id = parseXml(xml)
    .querySelector('meta[name="cover"]')
    ?.getAttribute('content');
  const items = Array.from(manifest.values());
  const cover =
    items.find(item => item.properties.split(/\s+/).includes('cover-image')) ??
    manifest.get(id || 'cover') ??
    items.find(item => /cover\.(jpg|jpeg|png|webp)$/i.test(item.href));
  if (!cover?.mediaType.startsWith('image/')) return;
  const file = zip.file(cover.href) ?? zip.file(decodeURIComponent(cover.href));
  if (file)
    return new Blob([await file.async('arraybuffer')], {type: cover.mediaType});
}

// Foliate reads records with Blob.slice and selects the KF8 section in dual-format MOBI files.
async function palm(file: Blob) {
  const [{MOBI}, {unzlibSync}] = await Promise.all([
    import('foliate-js/mobi.js'),
    import('fflate'),
  ]);
  return new MOBI({unzlib: unzlibSync}).open(file);
}

async function loadPalm(file: File): Promise<LoadedBook> {
  const parsed = await palm(file);
  const spine: (() => Promise<string>)[] = [];
  const positions = new Map<number, number>();
  parsed.sections.forEach(({load}, index) => {
    if (!load) return;
    positions.set(index, spine.length);
    spine.push(load);
  });
  if (!spine.length) {
    parsed.destroy();
    throw new BookError('open', file.name);
  }
  const resolve = (href: string) => {
    if (!/^(filepos:|kindle:pos:)/.test(href)) return null;
    try {
      const chapter = positions.get(parsed.splitTOCHref(href)[0]);
      return chapter === undefined ? null : {chapter};
    } catch {
      return null;
    }
  };
  const toc: TocEntry[] = [];
  function add(items: MobiLink[], depth = 0) {
    for (const item of items) {
      const target = resolve(item.href);
      if (target) toc.push({...target, title: item.label, depth});
      if (item.subitems) add(item.subitems, depth + 1);
    }
  }
  add(parsed.toc ?? []);
  const titles = indexTitles(toc);
  const meta = parsed.metadata;
  return {
    id: '',
    metadata: {
      title: meta.title ?? '',
      author: meta.author?.join(', ') ?? '',
      language: meta.language ?? '',
    },
    chapterCount: spine.length,
    toc,
    dispose: () => parsed.destroy(),
    async readChapter(index) {
      const url = await spine[index]();
      const html = await (await fetch(url)).text();
      return {
        html: sanitizeChapter(html, resolve),
        title: titles.get(index) ?? meta.title ?? file.name,
      };
    },
    async readResource() {
      throw new BookError('fileNotFound');
    },
  };
}
