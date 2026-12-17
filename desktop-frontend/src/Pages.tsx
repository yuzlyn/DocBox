import { useStrings, format, preference, languages } from "./i18n";
import {
  useEffect,
  useState,
  useRef,
  useLayoutEffect,
  type ReactNode,
} from "react";
import {
  Add20Regular,
  ArrowLeft20Regular,
  ChevronLeft20Regular,
  ChevronRight20Regular,
  Delete20Regular,
  Folder20Regular,
  BookOpen20Regular,
  Search20Regular,
} from "@fluentui/react-icons";
import {
  api,
  base,
  byId,
  query,
  post,
  choose,
  record,
  type Settings,
  type Health,
  type Profile,
} from "./api";
import { Icon, Empty, type Feedback } from "./ui";
import { sanitize } from "./Editor";

type Config = {
  settings: Settings;
  patch: (s: Partial<Settings>) => Promise<void>;
};
function useData<T>(path: string, notify: Feedback["notify"]) {
  const [data, set] = useState<T>();
  const [version, reload] = useState(0);
  useEffect(() => {
    if (!path) return;
    let live = true;
    api<T>(path)
      .then((result) => {
        if (live) set(result);
      })
      .catch((e) => {
        if (live) notify(e.message);
      });
    return () => {
      live = false;
    };
  }, [path, version]);
  return [data, () => reload((v) => v + 1)] as const;
}
function Remove({ name, remove }: { name: string; remove: () => void }) {
  const ui = useStrings();
  return (
    <Icon
      label={format(ui.remove, name)}
      onClick={() => {
        if (confirm(format(ui.confirmRemove, name))) remove();
      }}
    >
      <Delete20Regular />
    </Icon>
  );
}
type Book = { id: string; displayName: string; title: string };
type Shelf = {
  books: Book[];
  folders: { name: string; id: string; path: string }[];
};
type Meta = {
  metadata: { title: string; author: string };
  chapterCount: number;
  toc: { chapter: number; title: string }[];
};
type Position = { chapter: number; fraction: number };
type OpenBook = Meta & Position & { book: Book };
export function Library(props: Feedback & Config) {
  const ui = useStrings();
  const { notify, run } = props;
  const [shelf, reload] = useData<Shelf>("books", notify);
  const [reading, set] = useState<OpenBook>();
  function open(book: Book) {
    run(async () => {
      const [meta, resp] = await Promise.all([
        api<Meta>("books/meta" + byId(book.id)),
        api<{ progress: Position | null }>("books/progress" + byId(book.id)),
      ]);
      set({
        ...meta,
        book,
        chapter: Math.min(resp.progress?.chapter || 0, meta.chapterCount - 1),
        fraction: resp.progress?.fraction || 0,
      });
    });
  }
  function add(folder: boolean) {
    run(async () => {
      const [path] = await choose(
        ui,
        folder ? "" : "epub mobi prc azw3 azw fb2",
        folder,
      );
      if (path) {
        await post("books/" + (folder ? "folder" : "import"), { path });
        reload();
      }
    });
  }
  if (reading)
    return <Reader {...props} data={reading} close={() => set(undefined)} />;
  return (
    <>
      <div className="row">
        <h1 className="grow">{ui.library}</h1>
        <button onClick={() => add(true)}>
          <Folder20Regular />
          {ui.addFolder}
        </button>
        <button className="primary" onClick={() => add(false)}>
          <Add20Regular />
          {ui.importBook}
        </button>
      </div>
      {shelf?.folders.map((f) => (
        <div className="panel row" key={f.id}>
          <Folder20Regular />
          <span className="grow ellipsis">{f.path}</span>
          <Remove
            name={f.name}
            remove={() =>
              run(async () => {
                await api("books/folder" + byId(f.id), "DELETE");
                reload();
              })
            }
          />
        </div>
      ))}
      {!shelf?.books.length ? (
        <Empty>
          <BookOpen20Regular />
          {ui.bookHint}
        </Empty>
      ) : (
        <div className="books">
          {shelf.books.map((b) => (
            <div key={b.id}>
              <button className="book" onClick={() => open(b)}>
                <BookOpen20Regular />
                <strong>{b.title || b.displayName}</strong>
                <img
                  loading="lazy"
                  alt=""
                  src={base + "books/cover" + byId(b.id)}
                  onError={(e) => (e.currentTarget.hidden = true)}
                />
              </button>
              <div className="row">
                <span className="grow ellipsis">{b.displayName}</span>
                <Remove
                  name={b.displayName}
                  remove={() =>
                    run(async () => {
                      await api("books/item" + byId(b.id), "DELETE");
                      reload();
                    })
                  }
                />
              </div>
            </div>
          ))}
        </div>
      )}
    </>
  );
}
function Reader({
  data,
  settings,
  patch,
  notify,
  close,
  run,
}: Feedback & Config & { data: OpenBook; close: () => void }) {
  const ui = useStrings();
  const [index, setIndex] = useState(data.chapter);
  const [chapter, set] = useState<{ index: number; html: string }>();
  const viewport = useRef<HTMLDivElement>(null);
  const { id } = data.book;
  const progress = useRef<Position>({
    chapter: index,
    fraction: data.fraction,
  });
  const queue = useRef(Promise.resolve());
  const timer = useRef<number>(0);
  function save() {
    clearTimeout(timer.current);
    timer.current = 0;
    const pos = progress.current;
    queue.current = queue.current
      .then(async () => {
        await api("books/progress" + byId(id), "PUT", pos);
      })
      .catch((e) => notify(e.message));
    return queue.current;
  }
  useEffect(() => {
    let live = true;
    api<{ html: string }>(
      "books/chapter" +
        query({
          id,
          index: String(index),
          cornerQuotes: String(settings.readerCornerQuotes),
        }),
    )
      .then((r) => {
        if (live)
          set({
            index,
            html: sanitize(r.html, (src) => {
              const token = src.match(/\/reader\/raw\/([\w-]+)/)?.[1];
              if (!token) return "";
              const key = new TextDecoder().decode(
                Uint8Array.from(
                  atob(token.replaceAll("-", "+").replaceAll("_", "/")),
                  (c) => c.charCodeAt(0),
                ),
              );
              return base + "books/resource" + query({ id, key });
            }),
          });
      })
      .catch((e) => notify(e.message));
    return () => {
      live = false;
    };
  }, [index, id, settings.readerCornerQuotes]);
  useLayoutEffect(() => {
    const v = viewport.current;
    if (!v || chapter?.index !== index) return;
    v.scrollTop = (v.scrollHeight - v.clientHeight) * progress.current.fraction;
  }, [chapter, index]);
  useEffect(() => {
    let seconds = 0;
    function flush() {
      if (seconds) {
        record(settings, "r", id, data.metadata.title, seconds);
        seconds = 0;
      }
    }
    const interval = setInterval(() => {
      if (
        document.visibilityState === "visible" &&
        document.hasFocus() &&
        ++seconds >= 30
      )
        flush();
    }, 1000);
    const hide = () => {
      save();
      flush();
    };
    window.addEventListener("pagehide", hide);
    return () => {
      clearInterval(interval);
      clearTimeout(timer.current);
      window.removeEventListener("pagehide", hide);
      if (timer.current) save();
      flush();
    };
  }, [id]);
  function go(chapter: number) {
    progress.current = { chapter, fraction: 0 };
    setIndex(chapter);
    save();
  }
  return (
    <div className="reader">
      <div className="row">
        <Icon
          label={ui.backLibrary}
          onClick={() =>
            run(async () => {
              await save();
              close();
            })
          }
        >
          <ArrowLeft20Regular />
        </Icon>
        <h2 className="grow ellipsis">{data.metadata.title}</h2>
        <select
          aria-label={ui.chapter}
          value={index}
          onChange={(e) => go(Number(e.target.value))}
        >
          {Array.from({ length: data.chapterCount }, (_, i) => (
            <option key={i} value={i}>
              {data.toc.find((t) => t.chapter === i)?.title ||
                format(ui.chapterNumber, i + 1)}
            </option>
          ))}
        </select>
        <select
          aria-label={ui.readerSize}
          value={settings.readerTextScale}
          onChange={(e) =>
            run(() => patch({ readerTextScale: Number(e.target.value) }))
          }
        >
          {[80, 90, 100, 110, 120, 140, 160, 180, 200].map((i) => (
            <option key={i} value={i}>
              {i}%
            </option>
          ))}
        </select>
      </div>
      <div
        ref={viewport}
        key={index}
        className="prose panel"
        style={{ fontSize: settings.readerTextScale * 0.18 }}
        onScroll={(e) => {
          const v = e.currentTarget;
          if (chapter?.index !== index) return;
          progress.current = {
            chapter: index,
            fraction:
              v.scrollTop / Math.max(1, v.scrollHeight - v.clientHeight),
          };
          clearTimeout(timer.current);
          timer.current = window.setTimeout(save, 600);
        }}
        dangerouslySetInnerHTML={{
          __html: chapter?.index === index ? chapter.html : ui.loading,
        }}
      />
      <div className="row center">
        <Icon
          label={ui.previous}
          disabled={!index}
          onClick={() => go(index - 1)}
        >
          <ChevronLeft20Regular />
        </Icon>
        {index + 1} / {data.chapterCount}
        <Icon
          label={ui.next}
          disabled={index + 1 >= data.chapterCount}
          onClick={() => go(index + 1)}
        >
          <ChevronRight20Regular />
        </Icon>
      </div>
    </div>
  );
}
type Pack = { id: string; name: string; kind: string; entryCount: number };
type Lookup = {
  query: string;
  hits: { info: Pack; entries: { headword: string; definition: string }[] }[];
  suggestions: string[];
};
export function Dictionary({ notify, run }: Feedback) {
  const ui = useStrings();
  const directions: Record<string, string> = {
    "en-zh": ui.enZh,
    "en-en": ui.enEn,
    "fr-zh": ui.frZh,
    "zh-zh": ui.zhZh,
    "zh-en": ui.zhEn,
    "zh-fr": ui.zhFr,
  };
  const packName = (p: Pack) =>
    p.name ||
    directions[p.kind.toLowerCase().replace("_", "-")] ||
    ui.dictionary;
  const [packs, reload] = useData<Pack[]>("dictionaries", notify);
  const [kind, setKind] = useState("en-zh"),
    [term, setTerm] = useState(""),
    [result, set] = useState<Lookup>();
  function lookup(word: string) {
    setTerm(word);
    if (word.trim())
      run(async () =>
        set(
          await post<Lookup>("dictionaries/lookup", {
            term: word.trim(),
            kind,
          }),
        ),
      );
  }
  return (
    <>
      <h1>{ui.dictionary}</h1>
      <form
        className="row panel"
        onSubmit={(e) => {
          e.preventDefault();
          lookup(term);
        }}
      >
        <select
          aria-label={ui.direction}
          value={kind}
          onChange={(e) => {
            setKind(e.target.value);
            set(undefined);
          }}
        >
          {Object.entries(directions).map(([k, v]) => (
            <option key={k} value={k}>
              {v}
            </option>
          ))}
        </select>
        <input
          autoFocus
          placeholder={ui.lookupHint}
          className="grow"
          value={term}
          onChange={(e) => setTerm(e.target.value)}
        />
        <button className="primary">
          <Search20Regular />
          {ui.lookup}
        </button>
      </form>
      {result && (
        <div className="panel">
          <h2>{result.query}</h2>
          {!result.hits.length && <p>{ui.noEntries}</p>}
          {result.hits.map((h) => (
            <div key={h.info.id}>
              <small>{packName(h.info)}</small>
              {h.entries.map((e, i) => (
                <p key={i}>
                  <b>{e.headword}</b>
                  {"\n" + e.definition}
                </p>
              ))}
            </div>
          ))}
          {result.suggestions.map((s) => (
            <button key={s} onClick={() => lookup(s)}>
              {s}
            </button>
          ))}
        </div>
      )}
      <div className="row">
        <h2 className="grow">{ui.managePacks}</h2>
        <button
          onClick={() =>
            run(async () => {
              const [path] = await choose(ui, "", true);
              if (path) {
                await post("dictionaries/bundled", { path });
                reload();
              }
            })
          }
        >
          {ui.bundled}
        </button>
        <button
          onClick={() =>
            run(async () => {
              const paths = await choose(ui, "", false, true);
              if (paths.length) {
                await post("dictionaries/import", { paths, kind });
                reload();
              }
            })
          }
        >
          {format(ui.importPack, directions[kind])}
        </button>
      </div>
      {!packs?.length && <p>{ui.packHint}</p>}
      {packs?.map((p) => (
        <div className="row panel" key={p.id}>
          <strong className="grow">{packName(p)}</strong>
          <small>{ui.count(p.entryCount, ui.entry, ui.entries)}</small>
          <Remove
            name={packName(p)}
            remove={() =>
              run(async () => {
                await api("dictionaries/item" + byId(p.id), "DELETE");
                reload();
              })
            }
          />
        </div>
      ))}
    </>
  );
}
type Rank = { key: string; name: string; value: number };
type Report = {
  totals: {
    readSeconds: number;
    booksRead: number;
    docsOpened: number;
    editCount: number;
  };
  rankingRead: Rank[];
  rankingEdit: Rank[];
  activity: { day: string; score: number }[];
};
function dateAgo(n: number) {
  const date = new Date();
  date.setDate(date.getDate() - n);
  return date.toLocaleDateString("sv-SE");
}
export function Stats({
  notify,
  run,
  settings,
}: Feedback & { settings: Settings }) {
  const ui = useStrings();
  const [days, set] = useState(90);
  const [report, reload] = useData<Report>(
    "stats" + query({ from: dateAgo(days - 1), to: dateAgo(0) }),
    notify,
  );
  const t = report?.totals;
  const scores = new Map(report?.activity.map((d) => [d.day, d.score]));
  return (
    <>
      <div className="row">
        <h1 className="grow">{ui.stats}</h1>
        <select
          aria-label={ui.period}
          value={days}
          onChange={(e) => set(Number(e.target.value))}
        >
          {[7, 30, 90, 365].map((n) => (
            <option value={n} key={n}>
              {format(ui.lastDays, n)}
            </option>
          ))}
        </select>
        <button
          onClick={() => {
            if (confirm(ui.clearWarning))
              run(async () => {
                await api("stats", "DELETE");
                reload();
              });
          }}
        >
          {ui.clearStats}
        </button>
      </div>
      {!settings.statsEnabled && <p>{ui.statsOff}</p>}
      {t && report && (
        <>
          <div className="metrics">
            {[ui.minutes, ui.booksRead, ui.opened, ui.saves].map((label, i) => (
              <div className="panel" key={label}>
                <small>{label}</small>
                <h1>
                  {
                    [
                      Math.floor(t.readSeconds / 60),
                      t.booksRead,
                      t.docsOpened,
                      t.editCount,
                    ][i]
                  }
                </h1>
              </div>
            ))}
          </div>
          {settings.statsShowHeatmap && (
            <div className="panel">
              <h2>{ui.heatmap}</h2>
              <div className="heat">
                {Array.from({ length: days }, (_, i) => {
                  const day = dateAgo(days - i - 1),
                    score = scores.get(day) || 0;
                  return (
                    <div
                      key={day}
                      title={
                        new Date(day + "T00:00:00").toLocaleDateString(
                          ui.locale,
                        ) +
                        " · " +
                        score
                      }
                      style={{
                        opacity: score
                          ? Math.min(1, 0.28 + Math.log2(score + 1) / 8)
                          : 0.08,
                      }}
                    />
                  );
                })}
              </div>
            </div>
          )}
          {settings.statsShowRanking &&
            [report.rankingRead, report.rankingEdit].map((list, i) => (
              <div key={i} className="panel">
                <h2>{i ? ui.topNotes : ui.topBooks}</h2>
                {!list.length && <small>{ui.emptyStats}</small>}
                {list.slice(0, 10).map((r, n) => (
                  <p className="row" key={r.key}>
                    {n + 1}
                    <span className="grow">{r.name}</span>
                    {i
                      ? ui.count(r.value, ui.time, ui.times)
                      : ui.count(r.value, ui.seconds, ui.seconds)}
                  </p>
                ))}
              </div>
            ))}
        </>
      )}
    </>
  );
}
type Assets = { fonts: { displayName: string; fileName: string }[] };
function Setting({ name, children }: { name: string; children: ReactNode }) {
  return (
    <div className="row setting">
      <span className="grow">{name}</span>
      {children}
    </div>
  );
}
export function Preferences({
  settings: s,
  patch,
  profile,
  saveProfile,
  health,
  notify,
  run,
}: Feedback &
  Config & {
    profile: Profile;
    health: Health | null;
    saveProfile: (p: Profile) => Promise<void>;
  }) {
  const ui = useStrings();
  const [fonts, refreshFonts] = useData<Assets>(health ? "fonts" : "", notify);
  const [images, refreshImages] = useData<{ files: string[] }>(
    health ? "backgrounds" : "",
    notify,
  );
  function update(k: keyof Settings, value: string | boolean) {
    run(() => patch({ [k]: value }));
  }
  function toggle(k: keyof Settings, name: string) {
    return (
      <Setting name={name} key={k}>
        <input
          type="checkbox"
          role="switch"
          aria-label={name}
          checked={!!s[k]}
          onChange={(e) => update(k, e.target.checked)}
        />
      </Setting>
    );
  }
  const paths =
    images?.files.map((f) =>
      f.startsWith("file:")
        ? decodeURIComponent(new URL(f).pathname)
            .replace(/^\/([A-Z]:)/i, "$1")
            .replace(/^([A-Z]:.*)/i, (v) => v.replaceAll("/", "\\"))
        : f,
    ) || [];
  return (
    <div className="prefs">
      <h1>{ui.settings}</h1>
      <h3>{ui.appearance}</h3>
      <div className="panel">
        <Setting name={ui.language}>
          <select
            aria-label={ui.language}
            value={preference(s.language)}
            onChange={(e) => update("language", e.target.value)}
          >
            <option value="system">{ui.system}</option>
            {Object.entries(languages).map(([tag, name]) => (
              <option lang={tag} value={tag} key={tag}>
                {name}
              </option>
            ))}
          </select>
        </Setting>
        <Setting name={ui.theme}>
          <select
            aria-label={ui.theme}
            value={s.darkMode}
            onChange={(e) => update("darkMode", e.target.value)}
          >
            <option value="FOLLOW_SYSTEM">{ui.system}</option>
            <option value="LIGHT">{ui.light}</option>
            <option value="DARK">{ui.dark}</option>
          </select>
        </Setting>
        {health && (
          <>
            {toggle("statsEnabled", ui.track)}
            {toggle("statsTrackReading", ui.trackReading)}
            {toggle("statsTrackDocuments", ui.trackNotes)}
            {toggle("cardEnabled", ui.card)}
            {s.cardEnabled && (
              <>
                {toggle("cardShowNickname", ui.showNickname)}
                {toggle("cardShowEmail", ui.showEmail)}
                {toggle("cardShowGithub", ui.showGithub)}
              </>
            )}
          </>
        )}
      </div>
      <h3>{ui.profile}</h3>
      <form
        className="panel"
        onSubmit={(e) => {
          e.preventDefault();
          const p = Object.fromEntries(
            new FormData(e.currentTarget),
          ) as Profile;
          run(() => saveProfile(p));
        }}
      >
        {(["nickname", "email", "github"] as const).map((k, i) => (
          <Setting key={k} name={[ui.nickname, ui.email, "GitHub"][i]}>
            <input
              name={k}
              aria-label={[ui.nickname, ui.email, "GitHub"][i]}
              defaultValue={profile[k] || ""}
            />
          </Setting>
        ))}
        <footer>
          <button className="primary">{ui.saveProfile}</button>
        </footer>
      </form>
      {health && (
        <>
          <h3>{ui.assets}</h3>
          <div className="panel">
            {(["noteFont", "readerFont"] as const).map((k, i) => (
              <Setting key={k} name={i ? ui.bookFont : ui.noteFont}>
                <select
                  aria-label={i ? ui.bookFont : ui.noteFont}
                  value={s[k]}
                  onChange={(e) => update(k, e.target.value)}
                >
                  <option value="system">{ui.systemFont}</option>
                  {fonts?.fonts.map((f) => (
                    <option key={f.fileName} value={f.fileName}>
                      {f.displayName}
                    </option>
                  ))}
                </select>
              </Setting>
            ))}
            <Setting name={ui.noteBackground}>
              <select
                aria-label={ui.background}
                value={s.noteBackground || "none"}
                onChange={(e) => update("noteBackground", e.target.value)}
              >
                <option value="none">{ui.noBackground}</option>
                {paths.map((p) => (
                  <option key={p} value={p}>
                    {p.split(/[\\/]/).pop()}
                  </option>
                ))}
              </select>
            </Setting>
            {["fonts", "backgrounds"].map((kind, i) => {
              const reload = i ? refreshImages : refreshFonts;
              return (
                <div key={kind}>
                  <Setting name={i ? ui.backgrounds : ui.fonts}>
                    <button
                      onClick={() =>
                        run(async () => {
                          const [path] = await choose(
                            ui,
                            i ? "png jpg jpeg webp" : "ttf otf",
                          );
                          if (path) {
                            await post(kind + "/import", { path });
                            reload();
                          }
                        })
                      }
                    >
                      {i ? ui.importImage : ui.importFont}
                    </button>
                  </Setting>
                  {(i ? paths : fonts?.fonts.map((f) => f.fileName))?.map(
                    (p) => (
                      <Setting key={p} name={p.split(/[\\/]/).pop()!}>
                        <Remove
                          name={p}
                          remove={() =>
                            run(async () => {
                              if (
                                [
                                  s.readerFont,
                                  s.noteFont,
                                  s.noteBackground,
                                ].includes(p)
                              )
                                throw Error(ui.inUse);
                              await api(
                                kind +
                                  "/item" +
                                  query(i ? { path: p } : { file: p }),
                                "DELETE",
                              );
                              reload();
                            })
                          }
                        />
                      </Setting>
                    ),
                  )}
                </div>
              );
            })}
          </div>
        </>
      )}
    </div>
  );
}
