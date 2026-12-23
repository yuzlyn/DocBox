import {navigate} from '../shell';
import type {LoadedBook} from '../data/books';

import {content, bookKey, shelf, sources} from './store';
import type {Listing} from './engine';
import type {Source} from './transport';

// Only the current chapter owns image URLs. Source text is always plain text.
export function onlineChapters(book: Listing, source?: Source) {
  let active: AbortController | undefined;
  let urls: string[] = [];
  function release() {
    urls.forEach(url => URL.revokeObjectURL(url));
    urls = [];
  }
  return {
    dispose() {
      active?.abort();
      release();
    },
    async readChapter(index: number) {
      active?.abort();
      active = new AbortController();
      const {signal} = active;
      const chapter = book.chapters[index];
      const body = await content(book, chapter, source, false, signal);
      signal.throwIfAborted();
      const page = document.createElement('div');
      for (const line of body.text.split(/\r?\n/)) {
        if (!line.trim()) continue;
        const p = document.createElement('p');
        p.textContent = line;
        page.append(p);
      }
      release();
      for (const blob of body.pictures) {
        const image = document.createElement('img');
        image.src = URL.createObjectURL(blob);
        urls.push(image.src);
        image.alt = String(urls.length);
        page.append(image);
      }
      return {title: chapter.title, html: page.innerHTML};
    },
  };
}

// Previewing a search result must not add it to the shelf.
let preview: Listing | undefined;
export function readOnline(book: Listing, index?: number) {
  preview = book;
  const id = bookKey(book);
  if (index !== undefined) {
    localStorage.setItem('reading:' + id, String(index));
    localStorage.removeItem('fraction:' + id);
  }
  navigate('/reader/' + encodeURIComponent('online:' + id));
}
export async function openOnline(id: string): Promise<LoadedBook> {
  const book =
    preview && bookKey(preview) === id
      ? preview
      : (await shelf()).find(b => bookKey(b) === id);
  if (!book?.chapters.length) throw Error('FILE');
  const source = (await sources()).find(s => s.id === book.hit.sourceId);
  return {
    id,
    metadata: {title: book.hit.title, author: book.hit.author, language: ''},
    chapterCount: book.chapters.length,
    toc: book.chapters.map(({title}, chapter) => ({title, chapter})),
    ...onlineChapters(book, source),
    async readResource() {
      throw Error('FILE');
    },
  };
}
