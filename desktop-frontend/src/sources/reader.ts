import {content} from './store';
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
    async readChapter(index: number, cornerQuotes = false) {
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
        p.textContent =
          cornerQuotes && /[\p{Script=Han}ぁ-ヿ]/u.test(line)
            ? line.replaceAll('“', '「').replaceAll('”', '」')
            : line;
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
