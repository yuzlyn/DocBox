/**
 * 筆記資料夾。
 *
 * Android 版用 SAF（`OpenDocumentTree`）取得一個真的資料夾，筆記就是裡面
 * 一個個 `.md` 檔案。瀏覽器沒有 SAF，但有 File System Access API
 * （`showDirectoryPicker`），能力其實對得上：
 * 拿到的 handle 可以存進 IndexedDB 並在下次開啟時重新要求權限。
 *
 * 三種模式，依序降級：
 * 1. `native` — Chrome/Edge 桌機，真的讀寫使用者選的資料夾，筆記就是 `.md`
 * 2. `opfs`   — 其他環境，用站台自己的私有檔案系統（Origin Private File System），
 *               仍然是「真的檔案」，只是放在瀏覽器的沙箱裡
 * 3. `idb`    — 最後手段，維持原本的 IndexedDB 儲存
 *
 * 降級不是偷懶：Safari 與 Firefox 都沒有 `showDirectoryPicker`，
 * 沒得選。但對「我的筆記要能備份／用別的編輯器開」這件事，
 * 前兩種模式都能做到，差別只在資料夾在哪。
 */

export const bookFolderKey = (id: string) => 'book-folder:' + id;
const HANDLE_KEY = 'docbox.folderHandle';
const DB_NAME = 'docbox-fs';
const STORE = 'handles';

export type FolderMode = 'native' | 'opfs' | 'idb';

export interface FolderInfo {
  mode: FolderMode;
  /** 顯示給使用者看的位置描述。 */
  label: string;
  /** 是否已經取得讀寫權限（native 模式重新開啟後可能要再授權一次）。 */
  writable: boolean;
}

/** 這個瀏覽器有沒有真正的資料夾選擇器。 */
export function hasDirectoryPicker(): boolean {
  // 只在 secure context 有；`http://127.0.0.1` 算 secure，一般 `http://` 不算。
  return (
    typeof window !== 'undefined' &&
    typeof window.showDirectoryPicker === 'function'
  );
}

export function hasOpfs(): boolean {
  return typeof navigator !== 'undefined' && !!navigator.storage?.getDirectory;
}

// ---------------------------------------------------------------- handle 存放

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, 1);
    req.onupgradeneeded = () => {
      if (!req.result.objectStoreNames.contains(STORE))
        req.result.createObjectStore(STORE);
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

export async function putHandle(
  name: string,
  handle: FileSystemDirectoryHandle,
): Promise<void> {
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE, 'readwrite');
    tx.objectStore(STORE).put(handle, name);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
  db.close();
}

export async function getHandle(
  name: string,
): Promise<FileSystemDirectoryHandle | null> {
  const db = await openDb();
  const out = await new Promise<FileSystemDirectoryHandle | null>(
    (resolve, reject) => {
      const tx = db.transaction(STORE, 'readonly');
      const req = tx.objectStore(STORE).get(name);
      req.onsuccess = () =>
        resolve((req.result as FileSystemDirectoryHandle) ?? null);
      req.onerror = () => reject(req.error);
    },
  );
  db.close();
  return out;
}

export async function delHandle(name: string): Promise<void> {
  const db = await openDb();
  await new Promise<void>(resolve => {
    const tx = db.transaction(STORE, 'readwrite');
    tx.objectStore(STORE).delete(name);
    tx.oncomplete = () => resolve();
  });
  db.close();
}

// ---------------------------------------------------------------- 權限

/**
 * 重新要求權限。
 *
 * 必須在使用者手勢裡呼叫（點按事件內）——瀏覽器只認手勢。
 * 這就是為什麼 App 啟動時不會自動問，而是在使用者點「開啟資料夾」時問。
 */
export async function ensurePermission(
  handle: FileSystemDirectoryHandle,
  mode: 'read' | 'readwrite' = 'readwrite',
): Promise<boolean> {
  const opts = {mode};
  if ((await handle.queryPermission(opts)) === 'granted') return true;
  return (await handle.requestPermission(opts)) === 'granted';
}

// ---------------------------------------------------------------- 對外 API

/** 目前選定的資料夾（重開 App 後要重新驗權限）。 */
export async function currentFolder(): Promise<FolderInfo | null> {
  if (hasDirectoryPicker()) {
    const handle = await getHandle(HANDLE_KEY);
    if (handle) {
      const perm = await handle.queryPermission({mode: 'readwrite'});
      return {mode: 'native', label: handle.name, writable: perm === 'granted'};
    }
  }
  if (hasOpfs()) return {mode: 'opfs', label: 'App 專用資料夾', writable: true};
  return null;
}

/** 讓使用者挑一個資料夾。必須在使用者手勢中呼叫。 */
export async function chooseFolder(): Promise<FolderInfo | null> {
  if (!hasDirectoryPicker()) return currentFolder();
  const handle = await window.showDirectoryPicker({
    mode: 'readwrite',
    id: 'docbox-notes',
  });
  // id 讓瀏覽器記住上次的位置，下次開啟時直接停在那個資料夾。
  await putHandle(HANDLE_KEY, handle);
  return {mode: 'native', label: handle.name, writable: true};
}

/** 取回可讀寫的根目錄 handle（native 或 OPFS）。 */
export async function notesRoot(): Promise<FileSystemDirectoryHandle | null> {
  if (hasDirectoryPicker()) {
    const handle = await getHandle(HANDLE_KEY);
    if (handle) {
      if (await ensurePermission(handle)) return handle;
      return null;
    }
  }
  if (hasOpfs()) return navigator.storage.getDirectory();
  return null;
}

export async function forgetFolder(): Promise<void> {
  await delHandle(HANDLE_KEY);
}

// ---------------------------------------------------------------- 讀寫

export interface FolderFile {
  name: string;
  text: string;
  lastModified: number;
}

const NOTE_EXT = /\.(md|markdown|txt)$/i;

/** 把資料夾裡所有筆記檔讀出來。 */
export async function readFolderNotes(): Promise<FolderFile[]> {
  const root = await notesRoot();
  if (!root) return [];
  const out: FolderFile[] = [];
  for await (const [name, entry] of root) {
    if (entry.kind !== 'file' || !NOTE_EXT.test(name)) continue;
    try {
      const file = await (entry as FileSystemFileHandle).getFile();
      out.push({
        name,
        text: await file.text(),
        lastModified: file.lastModified,
      });
    } catch {
      // 單一檔案讀不到不該讓整批失敗（可能是權限或正在被別處寫入）。
    }
  }
  return out;
}

/** 寫一個筆記檔。檔名用標題，衝突時自動加序號。 */
export async function writeFolderNote(
  name: string,
  text: string,
): Promise<void> {
  const root = await notesRoot();
  if (!root) throw Error('Folder unavailable');
  const base = safeName(name).slice(0, -3);
  let candidate = base + '.md';
  for (let i = 2; ; i++) {
    try {
      await root.getFileHandle(candidate);
    } catch (error) {
      if (error instanceof DOMException && error.name === 'NotFoundError')
        break;
      throw error;
    }
    candidate = base + ' (' + i + ').md';
  }
  const file = await root.getFileHandle(candidate, {create: true});
  const w = await file.createWritable();
  await w.write(text);
  await w.close();
}

export async function deleteFolderNote(name: string): Promise<void> {
  const root = await notesRoot();
  if (!root) throw Error('Folder unavailable');
  await root.removeEntry(safeName(name)).catch(() => undefined);
}

/**
 * 檔名清洗。
 *
 * 跟 Android `BookLibrary.sanitize()` 同一組規則：拿掉路徑分隔與控制字元，
 * 長度上限 96——大多數檔案系統的單一檔名上限是 255 bytes，
 * 而一個中文字在 UTF-8 下是 3 bytes，96 字剛好留安全邊界。
 */
export function safeName(title: string): string {
  const base = title
    .replace(/[/\\:*?"<>|]/g, '')
    .replace(/[\u0000-\u001f]/g, '')
    .trim()
    .slice(0, 96);
  return `${base || '未命名'}.md`;
}
