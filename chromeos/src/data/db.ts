/**
 * 持久化。
 *
 * Android 版筆記是使用者選定的資料夾裡的 `.md` 檔，只有中繼資料進 Room。
 * PWA 沒有「使用者選一個資料夾」這回事（File System Access API 只有 Chromium 支援，
 * 且權限會過期），所以整篇筆記 —— 內容 + 中繼資料 —— 都進 IndexedDB。
 *
 * 為什麼是 IndexedDB 而不是 localStorage：單篇筆記可能幾百 KB，localStorage 的
 * 5MB 配額與「同步阻塞主執行緒」兩個特性都不適合。IndexedDB 是非同步且配額大得多。
 *
 * 這裡刻意不引入 idb 之類的套件：整個包裝只有一個資料庫、兩個 store，自己寫
 * promise 化比多一個依賴更好追。
 */

import {createNote, type Note} from './note';

const DB_NAME = 'docbox';
const DB_VERSION = 1;
const STORE_NOTES = 'notes';
const STORE_BLOBS = 'blobs';

let dbPromise: Promise<IDBDatabase> | null = null;

function openDb(): Promise<IDBDatabase> {
  if (dbPromise) return dbPromise;
  dbPromise = new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_NOTES)) {
        db.createObjectStore(STORE_NOTES, {keyPath: 'id'});
      }
      // 字型、背景圖、頭像都放這裡：key 是自訂名稱，value 是 Blob。
      if (!db.objectStoreNames.contains(STORE_BLOBS)) {
        db.createObjectStore(STORE_BLOBS);
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
  return dbPromise;
}

function tx<T>(
  store: string,
  mode: IDBTransactionMode,
  fn: (s: IDBObjectStore) => IDBRequest<T>,
): Promise<T> {
  return openDb().then(
    db =>
      new Promise<T>((resolve, reject) => {
        const transaction = db.transaction(store, mode);
        const request = fn(transaction.objectStore(store));
        transaction.oncomplete = () => resolve(request.result);
        transaction.onabort = () => reject(transaction.error);
        request.onerror = () => reject(request.error);
      }),
  );
}

// ---------------------------------------------------------------- 筆記

export async function loadAllNotes(): Promise<Note[]> {
  const raw = await tx<Note[]>(
    STORE_NOTES,
    'readonly',
    s => s.getAll() as IDBRequest<Note[]>,
  );
  // 舊版存下來的物件可能缺欄位，統一補齊，避免每個讀取點都要 `?? null`。
  return raw.map(n => createNote(n));
}

export async function saveNote(note: Note): Promise<void> {
  await tx(
    STORE_NOTES,
    'readwrite',
    s => s.put(note) as IDBRequest<IDBValidKey>,
  );
}

export async function deleteNotes(ids: string[]): Promise<void> {
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const transaction = db.transaction(STORE_NOTES, 'readwrite');
    const store = transaction.objectStore(STORE_NOTES);
    for (const id of ids) store.delete(id);
    transaction.oncomplete = () => resolve();
    transaction.onerror = () => reject(transaction.error);
  });
}

export async function getNote(id: string): Promise<Note | undefined> {
  const raw = await tx<Note | undefined>(
    STORE_NOTES,
    'readonly',
    s => s.get(id) as IDBRequest<Note | undefined>,
  );
  return raw ? createNote(raw) : undefined;
}

// ---------------------------------------------------------------- 二進位資料

export async function putBlob(key: string, blob: Blob): Promise<void> {
  await tx(
    STORE_BLOBS,
    'readwrite',
    s => s.put(blob, key) as IDBRequest<IDBValidKey>,
  );
}

export async function getBlob(key: string): Promise<Blob | undefined> {
  return tx<Blob | undefined>(
    STORE_BLOBS,
    'readonly',
    s => s.get(key) as IDBRequest<Blob | undefined>,
  );
}

export async function deleteBlob(key: string): Promise<void> {
  await tx(
    STORE_BLOBS,
    'readwrite',
    s => s.delete(key) as IDBRequest<undefined>,
  );
}

export async function listBlobKeys(): Promise<string[]> {
  const keys = await tx<IDBValidKey[]>(STORE_BLOBS, 'readonly', s =>
    s.getAllKeys(),
  );
  return keys.map(String);
}
