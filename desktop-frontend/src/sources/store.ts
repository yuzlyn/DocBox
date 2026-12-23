import {chapter, type Listing, type Chapter} from './engine';
import {load, logout, type Source} from './transport';
const db = new Promise<IDBDatabase>((resolve, reject) => {
  const req = indexedDB.open('docbox-online', 1);
  req.onupgradeneeded = () => {
    for (const name of ['rules', 'shelf', 'pages'])
      req.result.createObjectStore(name);
  };
  req.onerror = () => reject(req.error);
  req.onsuccess = () => resolve(req.result);
});
async function transaction<T>(
  name: string,
  write: boolean,
  run: (store: IDBObjectStore) => IDBRequest<T>,
): Promise<T> {
  const database = await db;
  return new Promise((resolve, reject) => {
    const tx = database.transaction(name, write ? 'readwrite' : 'readonly');
    const request = run(tx.objectStore(name));
    tx.oncomplete = () => resolve(request.result);
    tx.onabort = () => reject(tx.error);
  });
}
export const searchLimit = 32;
export async function sources() {
  const list = await transaction<Source[]>('rules', false, s => s.getAll());
  return list.sort(
    (a, b) =>
      Number(b.enabled) - Number(a.enabled) ||
      Number(!!b.priority) - Number(!!a.priority),
  );
}
// Check the limit and write the preference together, including when two PWA tabs are open.
export async function togglePriority(id: string) {
  const database = await db;
  return new Promise<Source>((resolve, reject) => {
    const tx = database.transaction('rules', 'readwrite');
    const store = tx.objectStore('rules');
    let changed: Source | undefined;
    const request = store.getAll();
    request.onsuccess = () => {
      const list: Source[] = request.result;
      const entry = list.find(s => s.id === id);
      if (!entry) {
        reject(Error('DISABLED'));
        return;
      }
      if (
        !entry.priority &&
        list.filter(s => s.priority).length >= searchLimit
      ) {
        reject(Error('PRIORITY_LIMIT'));
        return;
      }
      changed = {...entry, priority: !entry.priority};
      store.put(changed, id);
    };
    tx.oncomplete = () => {
      if (changed) resolve(changed);
    };
    tx.onabort = () => reject(tx.error);
  });
}
export async function saveSources(items: Source[], remove = false) {
  await transaction('rules', true, store => {
    for (const item of items) {
      if (remove) store.delete(item.id);
      else store.put(item, item.id);
    }
    return store.count();
  });
  await Promise.all(items.map(logout));
}
export function mergeRules(before: Source[], items: Source[]) {
  return items.map(s => {
    const old = before.find(o => o.id === s.id);
    return old
      ? {
          ...s,
          enabled: old.enabled,
          priority: old.priority,
          base: s.auth?.userOrigin && old.auth?.userOrigin ? old.base : s.base,
        }
      : s;
  });
}
export const bookKey = (book: Listing) =>
  JSON.stringify([book.hit.sourceId, book.hit.url]);
export const shelf = () =>
  transaction<Listing[]>('shelf', false, s => s.getAll());
export const saveBook = (book: Listing) =>
  transaction('shelf', true, s => s.put(book, bookKey(book)));
export async function removeBook(book: Listing) {
  const database = await db;
  const id = bookKey(book);
  await new Promise<void>((resolve, reject) => {
    const tx = database.transaction(['shelf', 'pages'], 'readwrite');
    tx.objectStore('shelf').delete(id);
    tx.objectStore('pages').delete(IDBKeyRange.bound([id], [id, []]));
    tx.oncomplete = () => resolve();
    tx.onabort = () => reject(tx.error);
  });
  localStorage.removeItem('reading:' + id);
  localStorage.removeItem('docbox:pending-reading:online:' + id);
}
type Content = {text: string; images: string[]};
export async function content(
  book: Listing,
  c: Chapter,
  s: Source | undefined,
  keep: boolean,
  signal: AbortSignal,
) {
  const id = bookKey(book),
    key = [id, 'chapter', c.url];
  const read = <T>(k: string[]) =>
    transaction<T | undefined>('pages', false, store => store.get(k));
  const save = (k: string[], v: Blob | Content) =>
    transaction('pages', true, store => store.put(v, k));
  const cached = await read<Content>(key);
  if (!cached && !s) throw Error('DISABLED');
  const data = cached || (await chapter(s!, c));
  const pictures: Blob[] = [];
  for (const url of data.images) {
    signal.throwIfAborted();
    const k = [id, 'image', url];
    let blob = await read<Blob>(k);
    if (!blob) {
      if (!s) throw Error('DISABLED');
      const res = await load(url, s, 'image');
      if (!/^image\/(jpe?g|png|gif|webp)\b/i.test(res.type))
        throw Error('FILE');
      blob = new Blob([res.bytes], {type: res.type});
      signal.throwIfAborted();
      if (keep) await save(k, blob);
    }
    if (!keep) pictures.push(blob);
  }
  signal.throwIfAborted();
  if (!cached && keep) await save(key, data);
  return {text: data.text, pictures};
}
