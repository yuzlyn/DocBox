import { useEffect, useState, useRef } from "react";
import { useText, Action, Group, Panel, addFile } from "./platform";
import {
  bookKey,
  content,
  saveBook,
  removeBook,
  shelf,
  sources,
  searchLimit,
} from "./store";
import { details, download, search, type Hit, type Listing } from "./engine";
import { fold } from "./parser";
import { status } from "./Manager";
import { explain } from "./labels";
import type { Source } from "./transport";
import "./sources.css";
export function Online({
  query,
  manage,
  showShelf = false,
  submit = 0,
}: {
  query: string;
  manage: () => void;
  showShelf?: boolean;
  submit?: number;
}) {
  const t = useText();
  const [list, setList] = useState<Source[]>([]),
    [books, setBooks] = useState<Listing[]>([]),
    [selected, pick] = useState<string[]>(),
    [choosing, choose] = useState(false),
    [hits, results] = useState<Hit[]>([]),
    [errors, report] = useState<string[]>([]),
    [loading, busy] = useState(false),
    [number, setNumber] = useState(0),
    [opened, open] = useState<Hit[]>(),
    [saved, show] = useState<Listing>();
  const generation = useRef(0);
  const enabled = list.filter((s) => s.enabled);
  const ids = selected ?? enabled.slice(0, searchLimit).map((s) => s.id);
  const refresh = () =>
    shelf()
      .then(setBooks)
      .catch(() => report([t.storage]));
  useEffect(() => {
    sources()
      .then(setList)
      .catch(() => report([t.storage]));
    if (showShelf) void refresh();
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
      if (!enabled.length) manage();
      else choose(true);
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
    if (lastSubmit.current !== submit) {
      lastSubmit.current = submit;
      void run();
    }
  }, [submit]);
  const grouped = new Map<string, Hit[]>();
  for (const h of hits) {
    const key = fold(h.title + "\n" + h.author);
    if (!grouped.has(key)) grouped.set(key, []);
    grouped.get(key)!.push(h);
  }
  const local = books.filter((v) =>
    fold(v.hit.title + " " + v.hit.author).includes(fold(query.trim())),
  );
  const source = (id: string) => list.find((s) => s.id === id);
  if (!query.trim() && !local.length && !errors.length) return null;
  return (
    <section className="src-stack src-online">
      {!!query.trim() && (
        <div className="src-line">
          <Action primary disabled={loading} onClick={() => run()}>
            {t.search}
          </Action>
          <Action onClick={() => choose(true)}>
            {t.choose} ({ids.length})
          </Action>
        </div>
      )}
      {local.length > 0 && (
        <Group
          items={local.map((v) => ({
            title: v.hit.title,
            subtitle: v.hit.author || source(v.hit.sourceId)?.name,
            onClick: () => {
              show(v);
              open([v.hit]);
            },
          }))}
        />
      )}
      {loading && <output>{t.busy}</output>}
      {hits.length > 0 && (
        <Group
          items={[...grouped.values()].map((group) => ({
            title: group[0].title,
            subtitle: [
              group[0].author,
              ...new Set(group.map((h) => source(h.sourceId)?.name)),
            ]
              .filter(Boolean)
              .join(" · "),
            onClick: () => {
              show(undefined);
              open(group);
            },
          }))}
        />
      )}
      {!loading && number > 0 && !hits.length && <output>{t.empty}</output>}
      {!loading &&
        hits.length > 0 &&
        enabled.some(
          (s) =>
            ids.includes(s.id) && /\{\{(page|startIndex)\}\}/.test(s.searchUrl),
        ) && <Action onClick={() => run(number + 1)}>{t.more}</Action>}
      {errors.length > 0 && (
        <details open={!hits.length}>
          <summary>{errors.length}</summary>
          {errors.map((e) => (
            <p key={e}>{e}</p>
          ))}
        </details>
      )}
      {choosing && (
        <Panel title={t.choose} close={() => choose(false)}>
          <div className="src-stack">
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
              <Action primary onClick={() => choose(false)}>
                {t.done}
              </Action>
            </div>
            {enabled.length > searchLimit && <small>{t.scope}</small>}
            {!!enabled.length && (
              <Group
                items={enabled.map((s) => ({
                  title: s.name,
                  subtitle: status(s, t),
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
          saved={saved}
          close={() => {
            open(undefined);
            show(undefined);
            if (showShelf) void refresh();
          }}
        />
      )}
    </section>
  );
}
function BookPanel({
  hits,
  sources,
  saved,
  close,
}: {
  hits: Hit[];
  sources: Source[];
  saved?: Listing;
  close: () => void;
}) {
  const t = useText();
  const [hit, select] = useState(hits[0]),
    [book, setBook] = useState(saved),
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
  const start = Math.min(
    Number(localStorage.getItem(position)) || 0,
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
  useEffect(() => {
    if (reading)
      document
        .querySelector(".src-reader")
        ?.closest(".sheet-body,dialog")
        ?.scrollTo(0, 0);
  }, [reading]);
  const buttons =
    reading && book ? (
      <div className="src-line">
        <Action onClick={() => read(undefined)}>{t.back}</Action>
        <Action
          disabled={!reading.index || busy}
          onClick={() => open(reading.index - 1)}
        >
          {t.prev}
        </Action>
        <Action
          disabled={reading.index + 1 >= book.chapters.length || busy}
          onClick={() => open(reading.index + 1)}
        >
          {t.next}
        </Action>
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
          <article className="src-reader" key={reading.index}>
            {reading.text}
            {reading.pictures.map((blob, i) => (
              <Picture key={i} blob={blob} index={i} />
            ))}
          </article>
        ) : (
          <>
            {hits.length > 1 && (
              <div className="src-line">
                {hits.map((h) => (
                  <Action
                    key={h.sourceId + h.url}
                    primary={hit === h}
                    onClick={() => {
                      mark(false);
                      select(h);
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
                    items={book.files.map((v) => ({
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
                      <Action disabled={busy} onClick={() => ask(true)}>
                        {t.remove}
                      </Action>
                    </>
                  ) : (
                    <Action disabled={busy} onClick={() => run(save)}>
                      {t.save}
                    </Action>
                  )}
                </div>
                {confirm && (
                  <div className="src-line">
                    <Action onClick={() => ask(false)}>{t.cancel}</Action>
                    <Action
                      primary
                      onClick={() =>
                        run(async () => {
                          await removeBook(book);
                          close();
                        })
                      }
                    >
                      {t.remove} · {hit.title}
                    </Action>
                  </div>
                )}
                {book.chapters.map((c, i) => (
                  <div className="src-line" key={c.url}>
                    <Action disabled={busy} onClick={() => open(i)}>
                      {c.title}
                    </Action>
                    <Action disabled={busy} onClick={() => fetchChapters([i])}>
                      {t.download}
                    </Action>
                  </div>
                ))}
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
