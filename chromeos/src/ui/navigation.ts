import {flushSync} from 'react-dom';
import type {Route} from '../shell';

const offsets = new Map<string, number>();
let active: ViewTransition | undefined;

function sourceCard(route: Route) {
  const key = route.noteId
    ? 'note:' + route.noteId
    : route.bookId
      ? 'book:' + route.bookId
      : '';
  return key
    ? document.querySelector<HTMLElement>(
        '[data-source="' + CSS.escape(key) + '"]',
      )
    : null;
}

// 兩種排列分開記位置，開書、開筆記後回到原本的卡片。
function saveList() {
  const list = document.querySelector<HTMLElement>(
    '.home-content,.library-scroll',
  );
  if (list)
    offsets.set(
      list.className + layout(list) + (list.dataset.shelf ?? ''),
      list.scrollTop,
    );
}
function layout(el: HTMLElement) {
  return el.querySelector('.masonry.list,.book-card.list') ? 'list' : 'masonry';
}
function restoreList() {
  const list = document.querySelector<HTMLElement>(
    '.home-content,.library-scroll',
  );
  if (list)
    list.scrollTop =
      offsets.get(list.className + layout(list) + (list.dataset.shelf ?? '')) ??
      0;
}

export function changeScreen(from: Route, to: Route, commit: () => void) {
  active?.skipTransition();
  saveList();
  const card = sourceCard(to);
  const back =
    (from.noteId && to.path === '/') || (from.bookId && to.path === '/library');
  const target = back
    ? document.querySelector<HTMLElement>('.app-shell-page')
    : card;
  const simple =
    !target ||
    !document.startViewTransition ||
    document.querySelector('.with-sidebar') ||
    matchMedia('(prefers-reduced-motion: reduce)').matches;
  if (simple) {
    commit();
    if (back) requestAnimationFrame(restoreList);
    return;
  }
  const destination = location.hash;
  target.style.viewTransitionName = 'document-card';
  let next: HTMLElement | null = null;
  const transition = document.startViewTransition(async () => {
    if (destination !== location.hash) return;
    flushSync(commit);
    // lazy 畫面載入時只等待真正的目的頁，不截取載入指示器。
    const end = performance.now() + 250;
    do {
      const page = document.querySelector<HTMLElement>(
        '.app-shell-page[data-path="' + to.path + '"]',
      );
      if (page) {
        if (back) restoreList();
        next = back ? sourceCard(from) : page;
        if (next) {
          next.style.viewTransitionName = 'document-card';
          page.getAnimations().forEach(a => a.finish());
          next.getAnimations().forEach(a => a.finish());
        }
        break;
      }
      await new Promise(resolve => setTimeout(resolve, 12));
    } while (performance.now() < end && destination === location.hash);
  });
  active = transition;
  transition.finished.finally(() => {
    if (active !== transition) return;
    target.style.viewTransitionName = '';
    if (next) next.style.viewTransitionName = '';
    active = undefined;
  });
}
