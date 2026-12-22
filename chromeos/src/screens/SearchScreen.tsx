import {Online} from '../sources/Online';
/**
 * 搜尋頁（`/search`）。
 *
 * 這一頁跟首頁的搜尋框是兩個東西：首頁那顆是「篩選目前清單」，
 * 這裡是全庫搜尋 + 摘要預覽。所以它是獨立路由，回去用瀏覽器上一頁。
 *
 * 摘要有兩個不能省的細節：
 * 1. **從第一個命中處往外開窗**。從頭截 2 行，使用者搜的詞很可能根本看不到。
 * 2. **命中字串要換行符號吃掉再比對**。Markdown 的段落之間是 `\n`，
 *    直接比對會讓「跨行的句子」永遠搜不到。
 */

import {useCallback, useEffect, useMemo, useRef, useState} from 'react';

import {Icon} from '../ui/Icon';
import {loadShelf} from '../data/books';
import {navigate, goBack} from '../shell';
import {notebookTags, type Note} from '../data/note';
import {Constrained, IconButton} from '../ui/components';
import {useApp} from '../state/app';
import './misc.css';

/** 最多幾筆。沒有上限時輸入一個 `e` 就會渲染出全部筆記。 */
const RESULT_LIMIT = 50;
/** 空查詢時顯示的最近筆記數。 */
/** 摘要往前後各留多少字，夠放兩行又不至於把整個段落倒出來。 */
const SNIPPET_BEFORE = 24;
const SNIPPET_AFTER = 90;

export interface Hit {
  note: Note;
  /** 摘要文字（已把換行壓成空白），`null` = 標題命中、內容裡沒有。 */
  snippet: string | null;
  /** 摘要在原文中的起點，換算成 highlight 用。 */
  matchAt: number;
  matchLength: number;
  inTitle: boolean;
}

/**
 * 找出第一個命中位置並切出摘要。
 *
 * 比對一律 `toLowerCase()` 後做 `indexOf`，跟 Android 的 `contains(ignoreCase=true)`
 * 同一個語意（不做正規化，因為使用者的筆記裡本來就有全形英數）。
 */
export function buildHit(note: Note, needle: string): Hit | null {
  const title = note.title || '';
  const content = note.content || '';

  const titleAt = title.toLowerCase().indexOf(needle);
  const contentAt = content.toLowerCase().indexOf(needle);
  if (titleAt < 0 && contentAt < 0) return null;

  if (contentAt < 0) {
    return {note, snippet: null, matchAt: 0, matchLength: 0, inTitle: true};
  }

  // 換行與連續空白壓成單一空格：摘要是一行一行的，留著 \n 會排成一大塊。
  const flattened = content.replace(/\s+/g, ' ');
  // 壓縮後位移會改變，所以重新在壓縮字串上找一次；找不到就退回從頭截。
  const start = Math.max(0, flattened.toLowerCase().indexOf(needle));
  const from = Math.max(0, start - SNIPPET_BEFORE);
  const to = Math.min(flattened.length, start + needle.length + SNIPPET_AFTER);
  const prefix = from > 0 ? '…' : '';
  const suffix = to < flattened.length ? '…' : '';

  return {
    note,
    snippet: `${prefix}${flattened.slice(from, to)}${suffix}`,
    // 摘要前面多了一個省略號，命中位置要跟著平移。
    matchAt: prefix.length + (start - from),
    matchLength: needle.length,
    inTitle: titleAt >= 0,
  };
}

function formatModified(note: Note): string {
  const date = new Date(note.lastModified);
  const y = date.getFullYear();
  const m = `${date.getMonth() + 1}`.padStart(2, '0');
  const d = `${date.getDate()}`.padStart(2, '0');
  return `${y}/${m}/${d}`;
}

export function SearchScreen() {
  const {
    strings: s,
    notes,
    setSelectedTag,
    setSection,
    setHomeSection,
  } = useApp();
  const [global, setGlobal] = useState(false);
  useEffect(() => {
    const media = matchMedia(
      '(min-width:840px) and (min-height:480px),(min-width:600px) and (min-height:600px)',
    );
    const change = () => setGlobal(media.matches);
    change();
    media.addEventListener('change', change);
    return () => media.removeEventListener('change', change);
  }, []);
  const [books, setBooks] = useState(loadShelf);
  useEffect(() => {
    const sync = () => setBooks(loadShelf());
    window.addEventListener('docbox:books-changed', sync);
    return () => window.removeEventListener('docbox:books-changed', sync);
  }, []);
  const placeholder = global ? s.searchEverything : s.searchNotes;
  const [query, setQuery] = useState('');
  const inputRef = useRef<HTMLInputElement | null>(null);

  // 進頁面就把焦點放進輸入框：這一頁的唯一目的就是打字，
  // 少一次點擊，行動端也少一次鍵盤收合。
  useEffect(() => {
    const node = inputRef.current;
    if (!node) return;
    node.focus();
    // iOS 不認得 `focus()` 就會把鍵盤收起來，這裡再補一次 selection。
    node.setSelectionRange(node.value.length, node.value.length);
  }, []);

  const needle = query.trim().toLowerCase();

  const hits = useMemo(() => {
    if (!needle) return [];
    const result: Hit[] = [];
    for (const note of notes) {
      const hit = buildHit(note, needle);
      if (hit) result.push(hit);
      if (result.length >= RESULT_LIMIT) break;
    }
    // 標題命中的排前面：那通常就是使用者要找的那篇。
    result.sort(
      (a, b) =>
        Number(b.inTitle) - Number(a.inTitle) ||
        b.note.lastModified - a.note.lastModified,
    );
    return result;
  }, [notes, needle]);

  const matches = books.filter(book =>
    [book.title, book.author, book.fileName].some(value =>
      value?.toLowerCase().includes(needle),
    ),
  );

  /**
   * 筆記本（分類）命中的部分。
   *
   * 筆記本不是另一張表，而是從筆記的 `notebookTag` 歸納出來的（見 `notebookTags`），
   * 所以這裡比對的是標籤本身，不是任何書籤資料。與 Android 同一個語意：
   * 標籤比對用 `contains(ignoreCase)`，不做正規化。
   */
  const allTags = useMemo(() => notebookTags(notes), [notes]);
  const tagHits = useMemo(() => {
    if (!needle) return [];
    return allTags.filter(tag => tag.toLowerCase().includes(needle));
  }, [allTags, needle]);

  /** 點一個筆記本＝回首頁並把清單篩到那個分類（跟側欄的標籤列同一條路徑）。 */
  const openNotebook = useCallback(
    (tag: string) => {
      setSelectedTag(tag);
      setSection('notes');
      setHomeSection('notes');
      navigate('/');
    },
    [setHomeSection, setSection, setSelectedTag],
  );

  return (
    <div className="misc-page">
      <header className="search-header">
        <IconButton icon="arrow_back" label={s.back} onClick={goBack} />
        <input
          ref={inputRef}
          className="search-input t-body-large"
          type="search"
          value={query}
          placeholder={placeholder}
          aria-label={placeholder}
          autoComplete="off"
          spellCheck={false}
          onChange={event => setQuery(event.target.value)}
          onKeyDown={event => {
            // Esc 清掉查詢而不是離開：使用者按 Esc 多半是打錯了。
            if (event.key === 'Escape') {
              event.preventDefault();
              setQuery('');
            }
          }}
        />
        {query ? (
          <IconButton
            icon="close"
            label={s.clear}
            onClick={() => setQuery('')}
          />
        ) : null}
      </header>

      <div className="misc-scroll search-content">
        <Constrained
          maxWidth={global ? 1120 : 720}
          className={global ? 'search-column global' : 'search-column'}
        >
          <Online query={query} manage={() => navigate('/settings/sources')} />
          {needle ? (
            <>
              <div className="search-pane">
                {/* 筆記本放在筆記前面：使用者打兩個字多半是想找「那一類」而不是
                  某一篇的內文，先給分類入口省一次點擊。整份筆記一份都沒有分類時
                  不畫這個區塊，否則上面會多一條永遠寫著「找不到」的空標題。
                  標籤是使用者自己取的短字串，比對一段就夠，不必拆字做高亮。 */}
                {allTags.length > 0 ? (
                  <section aria-label={s.searchNotebooks}>
                    <div className="t-label-medium search-count">
                      {s.searchNotebooks}
                    </div>
                    {tagHits.length === 0 ? (
                      <div className="t-body-medium search-empty-hint">
                        {s.noMatchNotebooks}
                      </div>
                    ) : (
                      <ul className="search-results">
                        {tagHits.map(tag => (
                          <li key={tag}>
                            <button
                              type="button"
                              className="search-result"
                              onClick={() => openNotebook(tag)}
                            >
                              <span className="t-title-medium search-result-title">
                                <Icon name="folder" size={18} /> {tag}
                              </span>
                              <span className="t-label-small search-result-date">
                                {s.notesCount(
                                  notes.filter(note => note.notebookTag === tag)
                                    .length,
                                )}
                              </span>
                            </button>
                          </li>
                        ))}
                      </ul>
                    )}
                  </section>
                ) : null}

                <div className="t-label-medium search-count">
                  {global
                    ? s.notesSection + ' · ' + hits.length
                    : s.resultsCount(hits.length)}
                </div>
                {hits.length === 0 ? (
                  <div className="search-empty">
                    <div className="t-title-medium">{s.noMatchNotes}</div>
                    <div className="t-body-small search-empty-hint">
                      {s.tryOtherKeywords}
                    </div>
                  </div>
                ) : (
                  <ul className="search-results">
                    {hits.map(hit => (
                      <li key={hit.note.id}>
                        <button
                          type="button"
                          className="search-result"
                          onClick={() => navigate(`/note/${hit.note.id}`)}
                        >
                          <span className="t-title-medium search-result-title">
                            {hit.note.title || s.untitled}
                          </span>
                          {hit.snippet ? (
                            <span className="t-body-medium search-result-snippet">
                              <Highlight
                                text={hit.snippet}
                                at={hit.matchAt}
                                length={hit.matchLength}
                              />
                            </span>
                          ) : null}
                          <span className="t-label-small search-result-date">
                            {s.lastEdited(formatModified(hit.note))}
                          </span>
                        </button>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
              {global && (
                <div className="search-pane">
                  <div className="t-label-medium search-count">
                    {s.statsRankingBooks} · {matches.length}
                  </div>
                  {matches.length === 0 && (
                    <div className="search-empty-hint">{s.libraryNoMatch}</div>
                  )}
                  <ul className="search-results">
                    {matches.map(book => (
                      <li key={book.id}>
                        <button
                          className="search-result"
                          onClick={() => navigate('/reader/' + book.id)}
                        >
                          <span className="t-title-medium">{book.title}</span>
                          <span className="t-body-medium search-result-snippet">
                            {book.author || book.fileName}
                          </span>
                        </button>
                      </li>
                    ))}
                  </ul>
                </div>
              )}
            </>
          ) : (
            <div className="search-empty">{placeholder}</div>
          )}
        </Constrained>
      </div>
    </div>
  );
}

/**
 * 把命中處包進 `<mark>`。
 *
 * 用切片而不是 `dangerouslySetInnerHTML`：筆記內容是使用者自己的 HTML／Markdown，
 * 用字串拼進 DOM 等於把注入點打開。
 */
function Highlight({
  text,
  at,
  length,
}: {
  text: string;
  at: number;
  length: number;
}) {
  if (length <= 0 || at < 0 || at >= text.length) return <>{text}</>;
  const end = Math.min(text.length, at + length);
  return (
    <>
      {text.slice(0, at)}
      <mark className="search-mark">{text.slice(at, end)}</mark>
      {text.slice(end)}
    </>
  );
}
