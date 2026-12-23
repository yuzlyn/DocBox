/**
 * 書庫資料夾。
 *
 * 對應 Android 的 `BookLibrary` 資料夾那一段（`ShelfFolder`／`addFolder`／
 * `scanFolder`／`removeFolder`）：資料夾**只登記**，裡面的書在掃描時收進書櫃，
 * 而書的位元組一律複製進 App 自己的儲存空間（見 `books.ts` 的 `importBook`）。
 * 所以資料夾被移除、授權過期、原檔被搬走，已經收進來的書都還在——這正是
 * Android 版 `removeFolder(removeBooks = false)` 的語意。
 *
 * 瀏覽器沒有 SAF，但有 File System Access API（`showDirectoryPicker`）：
 * 拿到的 handle 存進 IndexedDB，下次開啟時重新要一次讀取權限。
 *
 * **handle 存放刻意沿用 `folder.ts` 已經開好的 `docbox-fs` / `handles`**：
 * 那是筆記資料夾在用的 store，另外開一個只會讓「哪個 handle 在哪裡」變成
 * 兩份真相。`folder.ts` 沒有匯出它的 put/get（而且不在這次改動範圍內），
 * 所以這裡照它的形狀重寫一次——**共用的是 store，不是另一份資料**。
 */

import {detachBooksFromFolder, importBook, loadShelf} from './books';

/** 書庫資料夾的中介資料。位元組與書目都在別的地方，這裡只記「有哪些資料夾」。 */
export interface ShelfFolder {
  /** 資料夾名稱推導出來的穩定 id；handle 的 key 是 `book-folder:<id>`。 */
  id: string;
  /** 顯示名稱。取不到時是空字串，由介面換成 `libraryFolderFallback`。 */
  name: string;
  addedAt: number;
  lastScanAt: number;
  /**
   * `true`＝真的存了目錄 handle，之後可以重掃。
   * `false`＝用 `<input webkitdirectory>` 建的（Firefox／Safari 沒有目錄選擇器），
   * 只有當次拿到的檔案，重掃不了——標起來才不會讓「掃描」按了沒反應。
   */
  persistent: boolean;
}

/** 資料夾出問題的兩種情況，介面各自有不同的句子。 */
export type FolderErrorCode = 'denied' | 'missing';

export class FolderError extends Error {
  readonly code: FolderErrorCode;

  constructor(code: FolderErrorCode) {
    super(code);
    this.name = 'FolderError';
    this.code = code;
  }
}

const FOLDERS_KEY = 'docbox.bookFolders';
const HANDLE_PREFIX = 'book-folder:';

/** 與 `folder.ts` 同一個資料庫與 store（見檔頭說明）。 */
const DB_NAME = 'docbox-fs';
const DB_VERSION = 1;
const STORE = 'handles';

/** 電子書與 PDF 均由書庫匯入，筆記匯入流程另行處理。 */
const SCAN_EXT = /\.(epub|fb2|mobi|azw3|azw|prc|txt|md|markdown|pdf)$/i;

/** 深度與數量上限，與 Android `BookLibrary` 同一組：再深多半是誤選了整個磁碟。 */
const MAX_DEPTH = 4;
const MAX_FILES = 3000;

// ---------------------------------------------------------------- handle 存放

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      // 與 folder.ts 的升級路徑一致：不管誰先開這個資料庫，store 都會被建好。
      if (!req.result.objectStoreNames.contains(STORE))
        req.result.createObjectStore(STORE);
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

async function putHandle(
  key: string,
  handle: FileSystemDirectoryHandle,
): Promise<void> {
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE, 'readwrite');
    tx.objectStore(STORE).put(handle, key);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
  db.close();
}

async function getHandle(
  key: string,
): Promise<FileSystemDirectoryHandle | null> {
  const db = await openDb();
  const out = await new Promise<FileSystemDirectoryHandle | null>(
    (resolve, reject) => {
      const tx = db.transaction(STORE, 'readonly');
      const req = tx.objectStore(STORE).get(key);
      req.onsuccess = () =>
        resolve((req.result as FileSystemDirectoryHandle) ?? null);
      req.onerror = () => reject(req.error);
    },
  );
  db.close();
  return out;
}

async function deleteHandle(key: string): Promise<void> {
  const db = await openDb();
  await new Promise<void>(resolve => {
    const tx = db.transaction(STORE, 'readwrite');
    tx.objectStore(STORE).delete(key);
    tx.oncomplete = () => resolve();
    tx.onerror = () => resolve();
  });
  db.close();
}

// ---------------------------------------------------------------- 資料夾清單

function readFolders(): ShelfFolder[] {
  try {
    const raw = localStorage.getItem(FOLDERS_KEY);
    if (!raw) return [];
    const parsed: unknown = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    // 使用者手改 localStorage、或留著舊版格式；逐筆驗證比整體信任安全。
    return parsed.filter(isShelfFolder);
  } catch {
    return [];
  }
}

function isShelfFolder(value: unknown): value is ShelfFolder {
  if (!value || typeof value !== 'object') return false;
  const folder = value as Partial<ShelfFolder>;
  return typeof folder.id === 'string' && typeof folder.name === 'string';
}

function writeFolders(folders: ShelfFolder[]): void {
  localStorage.setItem(FOLDERS_KEY, JSON.stringify(folders));
  // 與 `docbox:books-changed` 同一套事件：書櫃畫面只訂閱、不輪詢。
  window.dispatchEvent(new CustomEvent('docbox:folders-changed'));
}

export function listFolders(): ShelfFolder[] {
  return readFolders().sort((a, b) => a.addedAt - b.addedAt);
}

export function findFolder(id: string): ShelfFolder | null {
  return readFolders().find(folder => folder.id === id) ?? null;
}

/** 每個資料夾收了幾本（書目只有一份，卡片上的本數由這裡算，不另外存）。 */
export function folderBookCounts(): Record<string, number> {
  const counts: Record<string, number> = {};
  for (const book of loadShelf()) {
    if (!book.folderId) continue;
    counts[book.folderId] = (counts[book.folderId] ?? 0) + 1;
  }
  return counts;
}

/**
 * 資料夾 id。
 *
 * Android 用樹 Uri 做 SHA-1；瀏覽器給的 handle 沒有字串識別碼，名稱又可能重複
 * （兩個不同的「小說」資料夾），所以把名稱與加入時間一起湊。同名資料夾會各自
 * 得到自己的 id，書才不會被記到錯的那一個。
 */
function folderId(name: string, addedAt: number): string {
  const seed = `${name}\u0000${addedAt}`;
  let hash = 0x811c9dc5;
  for (let i = 0; i < seed.length; i += 1) {
    hash = (hash ^ seed.charCodeAt(i)) >>> 0;
    hash = Math.imul(hash, 0x01000193) >>> 0;
  }
  return `f${hash.toString(16).padStart(8, '0')}`;
}

function upsertFolder(folder: ShelfFolder): void {
  writeFolders([
    ...readFolders().filter(item => item.id !== folder.id),
    folder,
  ]);
}

function touchScan(id: string): void {
  const now = Date.now();
  writeFolders(
    readFolders().map(item =>
      item.id === id ? {...item, lastScanAt: now} : item,
    ),
  );
}

// ---------------------------------------------------------------- 權限

/** 讀取權限。必須在使用者手勢裡呼叫——瀏覽器只認手勢。 */
async function ensureReadPermission(
  handle: FileSystemDirectoryHandle,
): Promise<boolean> {
  const options = {mode: 'read' as const};
  try {
    if ((await handle.queryPermission(options)) === 'granted') return true;
    return (await handle.requestPermission(options)) === 'granted';
  } catch {
    return false;
  }
}

/**
 * 只查、不問。
 *
 * 書櫃卡片上要標「授權失效」，那是渲染時做的事，不能順便跳一個權限對話框
 * （沒有手勢的 requestPermission 會被瀏覽器直接拒絕，卡片就會誤標成失效）。
 */
export type FolderPermission = 'granted' | 'denied' | 'missing';

export async function folderPermission(id: string): Promise<FolderPermission> {
  const folder = findFolder(id);
  if (!folder || !folder.persistent) return 'missing';
  const handle = await getHandle(`${HANDLE_PREFIX}${id}`);
  if (!handle) return 'missing';
  try {
    return (await handle.queryPermission({mode: 'read'})) === 'granted'
      ? 'granted'
      : 'denied';
  } catch {
    return 'denied';
  }
}

// ---------------------------------------------------------------- 掃描

interface ScannedFile {
  name: string;
  file: File;
}

/** 遞迴收集書檔。深度與數量都封頂，選到雲端硬碟根目錄也不會把整頁拖住。 */
async function collectFiles(
  dir: FileSystemDirectoryHandle,
  out: ScannedFile[],
  depth: number,
): Promise<void> {
  if (depth > MAX_DEPTH || out.length >= MAX_FILES) return;
  for await (const [, entry] of dir) {
    if (out.length >= MAX_FILES) return;
    if (entry.kind === 'directory') {
      await collectFiles(entry as FileSystemDirectoryHandle, out, depth + 1);
      continue;
    }
    const fileHandle = entry as FileSystemFileHandle;
    if (!SCAN_EXT.test(fileHandle.name)) continue;
    try {
      out.push({name: fileHandle.name, file: await fileHandle.getFile()});
    } catch {
      // 單一檔案讀不到（權限、被別處寫入）不該讓整批失敗。
    }
  }
}

/** 匯入結果。`folder` 的名稱可能是空的，介面要換成 `libraryFolderFallback`。 */
interface ImportTally {
  added: number;
  failed: number;
  /** 第一個失敗的原因。使用者只修得動一個問題，列一整排只是噪音。 */
  firstError: unknown;
}

/**
 * 把一批檔案收進書櫃。
 *
 * 逐檔 try/catch：一個壞檔（下載中斷的 EPUB、PDF）不該讓同一個資料夾裡另外
 * 二十本好書全部進不來——Android 的 `scanFolder` 也是 `runCatching` 逐檔包。
 */
async function importScanned(
  files: ScannedFile[],
  folderIdValue: string,
  /** 匯入時取不到書名要用的名字（`libraryUntitledBook`）；由畫面傳進來才跟得上語言。 */
  fallbackTitle: string,
): Promise<ImportTally> {
  const tally: ImportTally = {added: 0, failed: 0, firstError: null};
  const shelf = loadShelf();
  const known = new Set(shelf.map(book => book.id));
  // 漫畫單卷可能有數百 MB，重掃只收新卷，避免重寫整套書。
  const volumes = new Set(
    shelf
      .filter(book => book.folderId === folderIdValue && book.format === 'pdf')
      .map(book => book.fileName),
  );
  for (const item of files) {
    if (volumes.has(item.name)) continue;
    try {
      const book = await importBook(item.file, folderIdValue, fallbackTitle);
      if (!known.has(book.id)) tally.added += 1;
      known.add(book.id);
      if (book.format === 'pdf') volumes.add(item.name);
    } catch (error) {
      tally.failed += 1;
      if (!tally.firstError) tally.firstError = error;
    }
  }
  return tally;
}

/**
 * 重掃一個已登記的資料夾。
 *
 * 授權失效時丟 `FolderError('denied')`，介面才能說「請重新新增」而不是
 * 「掃描失敗」——前者使用者修得動，後者只會讓人不知道要按哪裡。
 */
export async function scanFolder(
  id: string,
  fallbackTitle: string,
): Promise<ImportTally> {
  const folder = findFolder(id);
  if (!folder?.persistent) throw new FolderError('missing');
  const handle = await getHandle(`${HANDLE_PREFIX}${id}`);
  if (!handle) throw new FolderError('missing');
  if (!(await ensureReadPermission(handle))) throw new FolderError('denied');

  const found: ScannedFile[] = [];
  await collectFiles(handle, found, 0);
  const tally = await importScanned(found, id, fallbackTitle);
  touchScan(id);
  return tally;
}

/** 重新掃過所有（可以重掃的）資料夾，回傳新收進來的本數。 */
export async function scanAllFolders(fallbackTitle: string): Promise<number> {
  let added = 0;
  for (const folder of listFolders()) {
    if (!folder.persistent) continue;
    try {
      added += (await scanFolder(folder.id, fallbackTitle)).added;
    } catch {
      // 授權過期的資料夾跳過就好：設定頁的「掃描」不該因為一個舊資料夾整個失敗。
    }
  }
  return added;
}

// ---------------------------------------------------------------- 匯入資料夾

export interface FolderImport {
  folder: ShelfFolder;
  tally: ImportTally;
}

/** 這個瀏覽器有沒有真正的目錄選擇器（`http://127.0.0.1` 算 secure context）。 */
export function hasDirectoryPicker(): boolean {
  return (
    typeof window !== 'undefined' &&
    typeof window.showDirectoryPicker === 'function'
  );
}

/**
 * 讓使用者挑一個資料夾並把它收進書櫃。
 *
 * 必須在使用者手勢裡呼叫（點按事件內）。使用者按取消時回 `null`——那不是錯誤，
 * 不該跳提示。
 */
export async function importFolder(
  fallbackTitle: string,
): Promise<FolderImport | null> {
  if (hasDirectoryPicker()) return importFolderNative(fallbackTitle);
  const files = await pickFolderFiles();
  if (files.length === 0) return null;
  return importFolderFromFiles(files, fallbackTitle);
}

async function importFolderNative(
  fallbackTitle: string,
): Promise<FolderImport | null> {
  let handle: FileSystemDirectoryHandle;
  try {
    // `mode: 'read'`：書庫只讀不寫，要求讀寫權限會讓 Chrome 跳出更嚇人的提示。
    handle = await window.showDirectoryPicker({
      mode: 'read',
      id: 'docbox-books',
    });
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError')
      return null;
    throw new FolderError('denied');
  }
  // 使用者按下選擇的那一瞬間就是手勢，這裡順勢把權限要下來（Chrome 會在
  // showDirectoryPicker 之後直接給 granted）。
  if (!(await ensureReadPermission(handle))) throw new FolderError('denied');
  for (const folder of listFolders()) {
    if (!folder.persistent || folder.name !== handle.name) continue;
    const previous = await getHandle(HANDLE_PREFIX + folder.id);
    if (previous && (await handle.isSameEntry(previous))) {
      await putHandle(HANDLE_PREFIX + folder.id, handle);
      return {folder, tally: await scanFolder(folder.id, fallbackTitle)};
    }
  }

  const now = Date.now();
  const folder: ShelfFolder = {
    id: folderId(handle.name, now),
    name: handle.name,
    addedAt: now,
    lastScanAt: 0,
    persistent: true,
  };
  await putHandle(`${HANDLE_PREFIX}${folder.id}`, handle);
  upsertFolder(folder);

  const found: ScannedFile[] = [];
  await collectFiles(handle, found, 0);
  const tally = await importScanned(found, folder.id, fallbackTitle);
  touchScan(folder.id);
  return {folder, tally};
}

/**
 * 沒有 `showDirectoryPicker` 時的退路：`<input webkitdirectory>`。
 *
 * 這個輸入只給得到**當下**的檔案，拿不到資料夾控制代碼，之後重掃不了；
 * 所以登記的資料夾標成 `persistent: false`，介面才不會給一個按了沒反應的掃描。
 */
function pickFolderFiles(): Promise<File[]> {
  return new Promise(resolve => {
    const input = document.createElement('input');
    input.type = 'file';
    input.multiple = true;
    // React 的型別裡沒有這個非標準屬性，直接寫在 DOM 元素上。
    input.setAttribute('webkitdirectory', '');
    input.setAttribute('directory', '');
    let settled = false;
    const finish = (files: File[]) => {
      if (settled) return;
      settled = true;
      resolve(files);
    };
    input.addEventListener('change', () => finish([...(input.files ?? [])]));
    // 新版瀏覽器在取消選擇時會發 cancel；舊的只會靜靜地不發事件，那就等下一次手勢。
    input.addEventListener('cancel', () => finish([]));
    input.click();
  });
}

function importFolderFromFiles(
  files: File[],
  fallbackTitle: string,
): Promise<FolderImport> {
  // `webkitRelativePath` 的第一段就是使用者選的那個資料夾名稱。
  const relative =
    files.find(file => file.webkitRelativePath)?.webkitRelativePath ?? '';
  const name = relative.split('/')[0] ?? '';
  const now = Date.now();
  const folder: ShelfFolder = {
    id: folderId(name, now),
    name,
    addedAt: now,
    lastScanAt: now,
    // 沒有控制代碼就沒有下一次；掃描鈕要據此變灰，不能給一個按了沒反應的入口。
    persistent: false,
  };
  upsertFolder(folder);
  const books = files.filter(file => SCAN_EXT.test(file.name));
  return importScanned(
    books.map(file => ({name: file.name, file})),
    folder.id,
    fallbackTitle,
  ).then(tally => ({folder, tally}));
}

// ---------------------------------------------------------------- 移除

/**
 * 移除資料夾登記。
 *
 * 書**留著**，只是回到本機書庫（`folderId` 清空）——這就是 Android
 * `removeFolder(removeBooks = false)` 的行為，也是介面上那句
 * 「只移除資料夾登記，書仍留在書庫裡」的依據。真刪書要走書櫃的多選刪除。
 */
export async function removeFolder(id: string): Promise<number> {
  writeFolders(readFolders().filter(folder => folder.id !== id));
  await deleteHandle(`${HANDLE_PREFIX}${id}`);
  const detached = detachBooksFromFolder(id);
  return detached;
}
