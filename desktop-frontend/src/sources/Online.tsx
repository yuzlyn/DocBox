import { useEffect, useState, useRef } from "react";
import { useText, Action, Group, Panel, addFile, Filter } from "./platform";
import {
  bookKey,
  content,
  saveBook,
  removeBook,
  sources,
  searchLimit,
} from "./store";
import { details, download, search, type Hit, type Listing } from "./engine";
import { fold } from "./parser";
import { status } from "./Manager";
import { explain } from "./labels";
import type { Source } from "./transport";
import {
  ArrowDownload20Regular,
  BookOpen20Regular,
  ChevronLeft20Regular,
  ChevronRight20Regular,
  Globe20Regular,
  CheckmarkCircle20Regular,
} from "@fluentui/react-icons";
import { Icon, Button } from "../ui";
import { useStrings } from "../i18n";
export function Online({
  query,
  manage,
  savedBooks = [],
  refresh,
  hasManageButton = false,
  submit = 0,
}: {
  query: string;
  manage: () => void;
  savedBooks?: Listing[];
  refresh?: () => void;
  hasManageButton?: boolean;
  submit?: number;
}) {
  const t = useText();
  const [list, setList] = useState<Source[]>([]),
    [ready, setReady] = useState(false),
    [filter, setFilter] = useState(""),
    [selected, pick] = useState<string[]>(),
    [choosing, choose] = useState(false),
    [hits, results] = useState<Hit[]>([]),
    [errors, report] = useState<string[]>([]),
    [loading, busy] = useState(false),
    [number, setNumber] = useState(0),
    [opened, open] = useState<Hit[]>();
  const generation = useRef(0);
  const enabled = list.filter((s) => s.enabled);
  const ids = selected ?? enabled.slice(0, searchLimit).map((s) => s.id);
  useEffect(() => {
    sources()
      .then(setList)
      .catch(() => report([t.storage]))
      .finally(() => setReady(true));
  }, []);
  useEffect(() => {
    generation.current++;
    results([]);
    report([]);
    busy(false);
    setNumber(0);
    return () => {
      generation.current++;
    };
  }, [query]);
  async function run(n = 1) {
    if (!query.trim() || loading) return;
    const queue = enabled.filter(
      (s) =>
        ids.includes(s.id) &&
        (n === 1 || /\{\{(page|startIndex)\}\}/.test(s.searchUrl)),
    );
    if (!queue.length) {
      if (!enabled.length) {
        if (list.length) manage();
      } else choose(true);
      return;
    }
    const current = ++generation.current;
    busy(true);
    if (n === 1) results([]);
    report([]);
    const worker = async () => {
      while (queue.length && generation.current === current) {
        const s = queue.shift()!;
        try {
          const found = await search(s, query, n);
          if (generation.current === current)
            results((old) => [
              ...old,
              ...found.filter(
                (h) =>
                  !old.some(
                    (o) => o.sourceId === h.sourceId && o.url === h.url,
                  ),
              ),
            ]);
        } catch (e) {
          if (generation.current === current)
            report((old) => [...old, `${s.name} · ${explain(e, t)}`]);
        }
      }
    };
    await Promise.all(Array.from({ length: 4 }, worker));
    if (generation.current === current) {
      busy(false);
      setNumber(n);
    }
  }
  const lastSubmit = useRef(submit);
  useEffect(() => {
    if (ready && lastSubmit.current !== submit) {
      lastSubmit.current = submit;
      void run();
    }
  }, [submit, ready]);
  if (
    !query.trim() ||
    (ready && !list.length && hasManageButton && !errors.length)
  )
    return null;
  const grouped = new Map<string, Hit[]>();
  const shown = new Set(
    savedBooks
      .filter((b) =>
        fold(`${b.hit.title} ${b.hit.author}`).includes(fold(query.trim())),
      )
      .map(bookKey),
  );
  for (const h of hits) {
    if (shown.has(JSON.stringify([h.sourceId, h.url]))) continue;
    const key = fold(h.title + "\n" + h.author);
    if (!grouped.has(key)) grouped.set(key, []);
    grouped.get(key)!.push(h);
  }
  const source = (id: string) => list.find((s) => s.id === id);
  const filtered = enabled.filter((s) =>
    fold(`${s.name} ${s.base}`).includes(fold(filter.trim())),
  );
  return (
    <section className="src-stack src-online">
      <div className="src-line">
        {ready && !enabled.length ? (
          <>
            <small>{list.length ? t.noEnabled : t.noSources}</small>
            {!hasManageButton && <Action onClick={manage}>{t.manage}</Action>}
          </>
        ) : (
          <>
            <Action disabled={!ready || loading} onClick={() => run()}>
              <Globe20Regular />
              {t.search}
            </Action>
            <Action
              disabled={!ready}
              onClick={() => {
                setFilter("");
                choose(true);
              }}
            >
              {t.choose} ({ids.length})
            </Action>
          </>
        )}
      </div>
      {loading && <output>{t.busy}</output>}
      {grouped.size > 0 && (
        <div className="src-stack src-results">
          <h3>
            {t.onlineResults} <span className="count">{grouped.size}</span>
          </h3>
          <Group
            kind="books"
            items={[...grouped.values()].map((group) => ({
              id: group[0].sourceId + group[0].url,
              title: group[0].title,
              subtitle: [
                group[0].author,
                ...new Set(group.map((h) => source(h.sourceId)?.name)),
              ]
                .filter(Boolean)
                .join(" · "),
              onClick: () => open(group),
            }))}
          />
        </div>
      )}
      {!loading && hits.length > 0 && grouped.size === 0 && (
        <output>{t.saved}</output>
      )}
      {!loading && number > 0 && !hits.length && !errors.length && (
        <output>{t.empty}</output>
      )}
      {!loading &&
        hits.length > 0 &&
        enabled.some(
          (s) =>
            ids.includes(s.id) && /\{\{(page|startIndex)\}\}/.test(s.searchUrl),
        ) && <Action onClick={() => run(number + 1)}>{t.more}</Action>}
      {errors.length > 0 && (
        <details open={!hits.length}>
          <summary>
            {t.failures} ({errors.length})
          </summary>
          {errors.map((e, i) => (
            <p key={i}>{e}</p>
          ))}
        </details>
      )}
      {choosing && (
        <Panel title={t.choose} close={() => choose(false)}>
          <div className="src-stack src-picker">
            {!!enabled.length && <Filter value={filter} change={setFilter} />}
            <div className="src-line">
              <Action onClick={manage}>{t.manage}</Action>
              {!!enabled.length && (
                <Action
                  onClick={() =>
                    pick(
                      ids.length
                        ? []
                        : enabled.slice(0, searchLimit).map((s) => s.id),
                    )
                  }
                >
                  {ids.length
                    ? t.clear
                    : enabled.length > searchLimit
                      ? t.defaults
                      : t.select}
                </Action>
              )}
              <div className="grow" />
              <Action primary onClick={() => choose(false)}>
                {t.done}
              </Action>
            </div>
            {enabled.length > searchLimit && <small>{t.scope}</small>}
            {!filtered.length ? (
              <small>{enabled.length ? t.empty : t.noEnabled}</small>
            ) : (
              <Group
                kind="choose"
                items={filtered.map((s) => ({
                  id: s.id,
                  title: s.name,
                  subtitle: new URL(s.base).hostname,
                  note: status(s, t),
                  disabled: !ids.includes(s.id) && ids.length >= searchLimit,
                  checked: ids.includes(s.id),
                  onClick: () =>
                    pick(
                      ids.includes(s.id)
                        ? ids.filter((id) => id !== s.id)
                        : ids.length < searchLimit
                          ? [...ids, s.id]
                          : ids,
                    ),
                }))}
              />
            )}
          </div>
        </Panel>
      )}
      {opened && (
        <BookPanel
          hits={opened}
          sources={list}
          savedBooks={savedBooks}
          close={() => {
            open(undefined);
            refresh?.();
          }}
        />
      )}
    </section>
  );
}
export function BookPanel({
  hits,
  sources,
  savedBooks,
  close,
}: {
  hits: Hit[];
  sources: Source[];
  savedBooks: Listing[];
  close: () => void;
}) {
  const ui = useStrings();
  const t = useText();
  const [hit, select] = useState(hits[0]);
  const saved = savedBooks.find(
    (b) => b.hit.url === hit.url && b.hit.sourceId === hit.sourceId,
  );
  const [book, setBook] = useState(saved),
    [msg, message] = useState(""),
    [busy, setBusy] = useState(false),
    [added, mark] = useState(!!saved),
    [confirm, ask] = useState(false),
    [reading, read] = useState<{
      index: number;
      text: string;
      pictures: Blob[];
    }>();
  const source = sources.find((s) => s.id === hit.sourceId);
  const op = useRef<AbortController | null>(null);
  const id = book && bookKey(book);
  const position = "reading:" + id;
  const progress = localStorage.getItem(position);
  const start = Math.min(
    Number(progress) || 0,
    (book?.chapters.length || 1) - 1,
  );
  async function run(fn: (signal: AbortSignal) => Promise<void>) {
    op.current?.abort();
    const controller = new AbortController();
    op.current = controller;
    setBusy(true);
    message("");
    try {
      await fn(controller.signal);
    } catch (e) {
      if (!controller.signal.aborted) message(explain(e, t));
    } finally {
      if (!controller.signal.aborted) setBusy(false);
    }
  }
  function update() {
    void run(async (signal) => {
      if (!source) throw Error("DISABLED");
      const b = await details(source, hit);
      signal.throwIfAborted();
      if (added) await saveBook(b);
      setBook(b);
    });
  }
  useEffect(() => {
    if (!saved) {
      setBook(undefined);
      update();
    } else {
      setBook(saved);
      mark(true);
      setBusy(false);
      message("");
    }
    return () => op.current?.abort();
  }, [hit]);
  async function save() {
    if (book) {
      await saveBook(book);
      mark(true);
    }
  }
  function fetchChapters(indices: number[]) {
    void run(async (signal) => {
      if (!book) return;
      await save();
      let i = 0;
      for (const index of indices) {
        signal.throwIfAborted();
        message(`${++i} / ${indices.length}`);
        await content(book, book.chapters[index], source, true, signal);
      }
      message(t.done);
    });
  }
  function open(index: number) {
    void run(async (signal) => {
      if (!book) return;
      const body = await content(
        book,
        book.chapters[index],
        source,
        false,
        signal,
      );
      signal.throwIfAborted();
      localStorage.setItem(position, String(index));
      read({ ...body, index });
    });
  }
  function files(items: Hit[]) {
    void run(async (signal) => {
      if (!source) throw Error("DISABLED");
      let i = 0;
      for (const file of items) {
        signal.throwIfAborted();
        message(`${++i} / ${items.length}`);
        const bytes = await download(source, file);
        signal.throwIfAborted();
        await addFile(file.title, file.format!, bytes);
      }
      message(t.saved);
    });
  }
  const bodyRef = useRef<HTMLElement>(null);
  useEffect(() => {
    bodyRef.current?.focus({ preventScroll: true });
    bodyRef.current?.scrollTo(0, 0);
  }, [reading]);
  const chapters = book?.chapters ?? [];
  const single = chapters.length === 1 && chapters[0].title === hit.title;
  const buttons =
    reading && book ? (
      <div className="src-line src-paging">
        <Action
          disabled={busy}
          onClick={() => {
            read(undefined);
            requestAnimationFrame(() =>
              document
                .querySelector<HTMLElement>(".src-chapter [aria-current]")
                ?.focus(),
            );
          }}
        >
          <ChevronLeft20Regular />
          {t.back}
        </Action>
        <div className="grow" />
        <Icon
          label={t.prev}
          disabled={!reading.index || busy}
          onClick={() => open(reading.index - 1)}
        >
          <ChevronLeft20Regular />
        </Icon>
        <span>
          {reading.index + 1} / {chapters.length}
        </span>
        <Icon
          label={t.next}
          disabled={reading.index + 1 >= chapters.length || busy}
          onClick={() => open(reading.index + 1)}
        >
          <ChevronRight20Regular />
        </Icon>
      </div>
    ) : null;
  return (
    <Panel
      title={reading && book ? book.chapters[reading.index].title : hit.title}
      close={close}
    >
      <div className="src-stack">
        {buttons}
        {(busy || msg) && <output>{msg || t.busy}</output>}
        {reading ? (
          <article
            className="src-reader"
            tabIndex={0}
            ref={bodyRef}
            key={reading.index}
          >
            {reading.text}
            {reading.pictures.map((blob, i) => (
              <Picture key={i} blob={blob} index={i} />
            ))}
          </article>
        ) : (
          <>
            <div className="src-byline">
              {[
                hit.author,
                hits.length === 1 ? source?.name : "",
                added ? t.saved : "",
              ]
                .filter(Boolean)
                .join(" · ")}
            </div>
            {!busy && !book && msg && (
              <Action onClick={update}>{t.retry}</Action>
            )}
            {hits.length > 1 && (
              <div className="src-line">
                {hits.map((h) => (
                  <Action
                    key={h.sourceId + h.url}
                    primary={hit === h}
                    disabled={busy && !!book}
                    onClick={() => {
                      if (hit !== h) {
                        ask(false);
                        mark(false);
                        setBook(undefined);
                        select(h);
                      }
                    }}
                  >
                    {sources.find((s) => s.id === h.sourceId)?.name}
                  </Action>
                ))}
              </div>
            )}
            {book?.hit.intro && <p>{book.hit.intro}</p>}
            {book && !!book.files.length && (
              <>
                <div className="src-line">
                  <Action
                    primary
                    disabled={busy}
                    onClick={() => files(book.files)}
                  >
                    {book.files.length > 1
                      ? t.all
                      : `${t.download} ${book.files[0].format?.toUpperCase()}`}
                  </Action>
                </div>
                {book.files.length > 1 && (
                  <Group
                    kind="files"
                    items={book.files.map((v) => ({
                      id: v.url,
                      disabled: busy,
                      title: v.title,
                      subtitle: v.format,
                      onClick: () => {
                        if (!busy) files([v]);
                      },
                    }))}
                  />
                )}
              </>
            )}
            {book && !!book.chapters.length && (
              <>
                <div className="src-line">
                  <Action primary disabled={busy} onClick={() => open(start)}>
                    <BookOpen20Regular />
                    {t.read}
                  </Action>
                  <Action
                    disabled={busy}
                    onClick={() =>
                      fetchChapters(book.chapters.map((_, i) => i))
                    }
                  >
                    {t.all}
                  </Action>
                  {added ? (
                    <>
                      <Action disabled={busy} onClick={update}>
                        {t.refresh}
                      </Action>
                      <Button
                        className="flat src-remove"
                        disabled={busy}
                        onClick={() => ask(true)}
                      >
                        {t.remove}
                      </Button>
                    </>
                  ) : (
                    <Action disabled={busy} onClick={() => run(save)}>
                      {t.save}
                    </Action>
                  )}
                </div>
                {confirm && (
                  <div className="src-line src-confirm">
                    <span className="grow">{t.deleteOffline}</span>
                    <Action onClick={() => ask(false)}>{t.cancel}</Action>
                    <Action
                      danger
                      disabled={busy}
                      onClick={() =>
                        run(async () => {
                          await removeBook(book);
                          close();
                        })
                      }
                    >
                      {t.remove}
                    </Action>
                  </div>
                )}
                {!single && (
                  <>
                    <h3>
                      {ui.contents}{" "}
                      <span className="count">{chapters.length}</span>
                    </h3>
                    <div className="src-chapters">
                      {chapters.map((c, i) => (
                        <div key={c.url} className="src-chapter row">
                          <Button
                            className="flat"
                            disabled={busy}
                            aria-current={
                              progress !== null && start === i
                                ? "location"
                                : undefined
                            }
                            onClick={() => open(i)}
                          >
                            {progress !== null && start === i && (
                              <CheckmarkCircle20Regular />
                            )}
                            {c.title}
                          </Button>
                          <Icon
                            label={`${t.download} · ${c.title}`}
                            disabled={busy}
                            onClick={() => fetchChapters([i])}
                          >
                            <ArrowDownload20Regular />
                          </Icon>
                        </div>
                      ))}
                    </div>
                  </>
                )}
              </>
            )}
          </>
        )}
      </div>
    </Panel>
  );
}
function Picture({ blob, index }: { blob: Blob; index: number }) {
  const [url, set] = useState("");
  useEffect(() => {
    const src = URL.createObjectURL(blob);
    set(src);
    return () => URL.revokeObjectURL(src);
  }, [blob]);
  return url ? <img loading="lazy" src={url} alt={`${index + 1}`} /> : null;
}
