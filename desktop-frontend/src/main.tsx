import { sampleKey, samples, localizeSamples } from "./samples";
import { Language, useLanguage, useStrings, format } from "./i18n";
import { useEffect, useState, useRef, useDeferredValue } from "react";
import { flushSync } from "react-dom";
import { createRoot } from "react-dom/client";
import {
  Add20Regular,
  Navigation20Regular,
  Search20Regular,
  DocumentMultiple20Regular,
  Star20Regular,
  Star20Filled,
  Library20Regular,
  BookLetter20Regular,
  DataTrending20Regular,
  Settings20Regular,
  Notebook20Filled,
  ArrowImport20Regular,
  ArrowSync20Regular,
  Grid20Regular,
  TextBulletListLtr20Regular,
  Delete20Regular,
  Checkmark16Regular,
  MoreHorizontal20Regular,
  CloudOff20Regular,
  CheckmarkCircle20Regular,
  Person20Regular,
  Dismiss20Regular,
  ArrowSort20Regular,
  ChevronDown16Regular,
} from "@fluentui/react-icons";
import {
  attachment,
  fileUrl,
  api,
  byId,
  post,
  read,
  store,
  defaults,
  defaultTag,
  choose,
  record,
  type Note,
  type Profile,
  type Health,
  type Settings,
} from "./api";
import { Logo, Cover } from "./Art";
import { Icon, Modal, Empty } from "./ui";
import { Editor } from "./Editor";
import { Library, Dictionary, Stats, Preferences } from "./Pages";
import "./style.css";

const pages = [
  "notes",
  "favorites",
  "library",
  "dictionary",
  "stats",
  "settings",
] as const;
type Page = (typeof pages)[number];
const icons = [
  DocumentMultiple20Regular,
  Star20Regular,
  Library20Regular,
  BookLetter20Regular,
  DataTrending20Regular,
  Settings20Regular,
];
const palette = [
  "#418be7",
  "#9964da",
  "#26a69b",
  "#e49635",
  "#e36d86",
  "#788293",
];
function Summary({ note, image }: { note: Note; image: string }) {
  const ui = useStrings();
  if (image) return <img className="cover" src={image} alt="" loading="lazy" />;
  if (note.cover) return <Cover name={note.cover} />;
  const text = note.content.slice(0, 420);
  if (/^[-*] \[[ xX]\]/.test(text))
    return (
      <div className="tasks">
        {text
          .split("\n")
          .slice(0, 4)
          .map((line, i) => (
            <div key={i} className={/^..\[x\]/i.test(line) ? "done" : ""}>
              <span>
                <Checkmark16Regular />
              </span>
              {line.slice(6)}
            </div>
          ))}
      </div>
    );
  return (
    <div className="summary">
      {text
        .replace(/!\[([^\]]*)\]\([^)]+\)/g, "$1")
        .replace(/[#*`>_]/g, "")
        .trim() || ui.emptyNote}
    </div>
  );
}
function App() {
  const [health, setHealth] = useState<Health | null>(null);
  const [ready, setReady] = useState(false),
    [busy, setBusy] = useState(false);
  const [page, setPage] = useState<Page>("notes"),
    [tag, setTag] = useState("");
  const [storedNotes, setNotes] = useState<Note[]>([]),
    [stars, setStars] = useState<string[]>([]);
  const [settings, setSettings] = useState(defaults),
    [profile, setProfile] = useState<Profile>({
      nickname: "",
      email: "",
      github: "",
    });
  const ui = useLanguage(settings.language);
  const [edit, setEdit] = useState<Note>(),
    [draft, setDraft] = useState<Note>();
  const [search, setSearch] = useState(""),
    [compact, setCompact] = useState(false);
  const [dialog, setDialog] = useState<
    "create" | "remove" | "connection" | "sort" | "more" | ""
  >("");
  const [target, setTarget] = useState<Note>();
  const toast = useRef<HTMLDivElement>(null);
  const [message, notify] = useState(""),
    [systemDark, setSystemDark] = useState(
      matchMedia("(prefers-color-scheme:dark)").matches,
    );
  const field = useRef<HTMLInputElement>(null);
  const [narrow, setNarrow] = useState(innerWidth < 1008);
  const online = !!health,
    scope = online ? "local:" + health.notesDir : "sample";
  const dark =
    settings.darkMode === "DARK" ||
    (settings.darkMode === "FOLLOW_SYSTEM" && systemDark);
  const notes = online ? storedNotes : localizeSamples(storedNotes, ui.locale);
  const counts = new Map<string, number>();
  for (const n of notes)
    counts.set(n.notebookTag, (counts.get(n.notebookTag) || 0) + 1);
  const tags = [...counts.keys()].sort((a, b) =>
    ui.tag(a).localeCompare(ui.tag(b), ui.locale),
  );
  const color = (t: string) => palette[tags.indexOf(t) % palette.length];
  const indices = new Map(notes.map((n, i) => [n.id, i]));
  const filter = useDeferredValue(search).trim().toLowerCase();
  const starred = page === "favorites";
  const list = settings.noteLayout === "LIST";
  const visible = notes
    .filter(
      (n) =>
        (!tag || n.notebookTag === tag) &&
        (!starred || stars.includes(n.id)) &&
        (!filter ||
          n.title.toLowerCase().includes(filter) ||
          n.content.toLowerCase().includes(filter)),
    )
    .sort((a, b) =>
      settings.noteSort === "CREATED"
        ? b.createdAt - a.createdAt
        : b.lastModified - a.lastModified,
    );
  const isNotes = page === "notes" || starred;
  const working = useRef(false);
  async function run(action: () => Promise<void>) {
    if (working.current) return;
    working.current = true;
    setBusy(true);
    try {
      await action();
    } catch (e) {
      notify(e instanceof Error ? e.message : String(e));
    } finally {
      working.current = false;
      setBusy(false);
    }
  }
  async function connect() {
    let h: Health;
    try {
      h = await api<Health>("health");
    } catch {
      if (ready) throw Error(ui.offlineError);
      const local = samples();
      store(sampleKey, local);
      setNotes(local);
      setStars(read("sample:stars", ["example-0", "example-2"]));
      setProfile(
        read("sample:profile", { nickname: "", email: "", github: "" }),
      );
      setSettings({
        ...defaults,
        ...read<Partial<Settings>>("sample:settings", {}),
      });
      setReady(true);
      return;
    }
    const [items, s, p] = await Promise.all([
      api<Note[]>("notes?sort=modified"),
      api<Settings>("settings"),
      api<Profile>("profile"),
    ]);
    setHealth(h);
    setNotes(items);
    setSettings({ ...defaults, ...s });
    setProfile(p);
    setStars(read("local:" + h.notesDir + ":stars", []));
    setReady(true);
    navigate("notes");
  }
  useEffect(() => {
    run(connect);
    const scheme = matchMedia("(prefers-color-scheme:dark)");
    const change = () => setSystemDark(scheme.matches),
      resize = () => setNarrow(innerWidth < 1008);
    scheme.addEventListener("change", change);
    window.addEventListener("resize", resize);
    return () => {
      scheme.removeEventListener("change", change);
      window.removeEventListener("resize", resize);
    };
  }, []);
  useEffect(() => {
    document.documentElement.classList.toggle("dark", dark);
    window.desktop?.appearance(dark).then((c) => {
      if (c) document.documentElement.style.setProperty("--indicator", "#" + c);
    });
  }, [dark]);
  useEffect(() => {
    if (!health || !window.desktop) return;
    const loaded: FontFace[] = [];
    let live = true;
    for (const [name, file] of [
      ["NoteFont", settings.noteFont],
      ["ReaderFont", settings.readerFont],
    ]) {
      if (file && file !== "system" && /^[^/\\]+\.(ttf|otf)$/i.test(file)) {
        const font = new FontFace(
          name,
          'url("' + fileUrl(health.dataDir + "/fonts/" + file) + '")',
        );
        font
          .load()
          .then(() => {
            if (live) {
              document.fonts.add(font);
              loaded.push(font);
            }
          })
          .catch(() => notify(ui.fontError));
      }
    }
    return () => {
      live = false;
      loaded.forEach((f) => document.fonts.delete(f));
    };
  }, [health, settings.noteFont, settings.readerFont]);
  useEffect(() => {
    if (message) {
      toast.current?.showPopover();
      const id = setTimeout(() => notify(""), 4300);
      return () => clearTimeout(id);
    }
  }, [message]);
  useEffect(() => {
    const key = (e: KeyboardEvent) => {
      if (dialog || edit || busy || !ready || !e.ctrlKey) return;
      if (e.key === "n" && isNotes) {
        e.preventDefault();
        setDialog("create");
      }
      if (e.key === "k") {
        e.preventDefault();
        if (!isNotes) navigate("notes");
        requestAnimationFrame(() => field.current?.focus());
      }
    };
    window.addEventListener("keydown", key);
    return () => window.removeEventListener("keydown", key);
  });
  function navigate(p: Page, t = "") {
    setTag(t);
    setPage(p);
    setSearch("");
    setDialog("");
    if (narrow) setCompact(false);
  }
  function replace(items: Note[]) {
    if (!online) store(sampleKey, items);
    setNotes(items);
  }
  function favorite(id: string) {
    const next = stars.includes(id)
      ? stars.filter((x) => x !== id)
      : [...stars, id];
    store(scope + ":stars", next);
    setStars(next);
  }
  async function patch(change: Partial<Settings>) {
    const next = online
      ? await api<Settings>("settings", "PATCH", change)
      : { ...settings, ...change };
    if (!online) store("sample:settings", next);
    const apply = () => setSettings({ ...defaults, ...next });
    if (
      (change.noteLayout || change.noteSort) &&
      document.startViewTransition &&
      !matchMedia("(prefers-reduced-motion:reduce)").matches
    ) {
      await document.startViewTransition(() => flushSync(apply))
        .updateCallbackDone;
    } else apply();
  }
  async function saveProfile(p: Profile) {
    const next = online ? await api<Profile>("profile", "PATCH", p) : p;
    if (!online) store("sample:profile", next);
    setProfile(next);
    notify(ui.profileSaved);
  }
  function open(n: Note) {
    run(async () => {
      const [item, d] = online
        ? await Promise.all([
            api<Note>("notes/item" + byId(n.id)),
            api<Note | null>("notes/draft" + byId(n.id)),
          ])
        : [n, null];
      if (item.contentUnavailable) throw Error(ui.unreadable);
      setDraft(
        d && (d.content !== item.content || d.title !== item.title)
          ? { ...item, title: d.title, content: d.content }
          : undefined,
      );
      setEdit(item);
      if (online) record(settings, "o", n.id, item.title);
    });
  }
  function add(n: Note) {
    replace([n, ...notes.filter((x) => x.id !== n.id)]);
    setDraft(undefined);
    setEdit(n);
    navigate("notes");
  }
  function importNote() {
    run(async () => {
      if (!online) {
        setDialog("connection");
        return;
      }
      const [path] = await choose(ui, "docx pdf md markdown txt html htm");
      if (path) add((await post<{ note: Note }>("import", { path })).note);
    });
  }
  function nav(p: Page) {
    const I = icons[pages.indexOf(p)];
    return (
      <button
        key={p}
        title={ui[p]}
        aria-label={ui[p]}
        className={"flat nav " + (page === p && !tag ? "current" : "")}
        onClick={() => navigate(p)}
      >
        <I />
        <span>{ui[p]}</span>
      </button>
    );
  }
  const collapsed = narrow ? !compact : compact;
  const tools = { run, notify };
  return (
    <Language.Provider value={ui}>
      <header>
        {!edit && (
          <Icon label={ui.toggleNav} onClick={() => setCompact(!compact)}>
            <Navigation20Regular />
          </Icon>
        )}
        <Logo />
        <strong>{ui.appName}</strong>
        {!edit && ready && (
          <div className="search">
            <Search20Regular />
            <input
              aria-label={ui.search}
              ref={field}
              placeholder={ui.search}
              value={search}
              onFocus={() => {
                if (!isNotes) navigate("notes");
              }}
              onChange={(e) => setSearch(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Escape") {
                  setSearch("");
                  field.current?.blur();
                }
              }}
            />
            {search ? (
              <Icon label={ui.clearSearch} onClick={() => setSearch("")}>
                <Dismiss20Regular />
              </Icon>
            ) : (
              <kbd>Ctrl + K</kbd>
            )}
          </div>
        )}
        {busy && <div className="progress" />}
      </header>
      {!ready ? (
        <Empty>
          {busy ? (
            ui.connecting
          ) : (
            <button onClick={() => run(connect)}>{ui.reconnect}</button>
          )}
        </Empty>
      ) : edit ? (
        <Editor
          note={edit}
          draft={draft}
          health={health}
          profile={profile}
          settings={settings}
          onSaved={(n) => replace(notes.map((x) => (x.id === n.id ? n : x)))}
          close={() => setEdit(undefined)}
          {...tools}
        />
      ) : (
        <div className={"shell " + (collapsed ? "compact" : "")}>
          <aside>
            {pages.slice(0, 5).map(nav)}
            <hr />
            <div className="sideLabel">{ui.notebooks}</div>
            <div className="folders grow">
              {tags.map((t) => (
                <button
                  key={t}
                  title={ui.tag(t)}
                  aria-label={ui.tag(t)}
                  className={"flat nav " + (tag === t ? "current" : "")}
                  onClick={() => navigate("notes", t)}
                >
                  <Notebook20Filled color={color(t)} />
                  <span className="grow ellipsis">{ui.tag(t)}</span>
                  <small>{counts.get(t)}</small>
                </button>
              ))}
            </div>
            <button
              className="flat nav"
              title={online ? ui.service : ui.offline}
              onClick={() => setDialog("connection")}
            >
              {online ? (
                <CheckmarkCircle20Regular color="#20945a" />
              ) : (
                <CloudOff20Regular />
              )}
              <span>{online ? ui.connected : ui.offline}</span>
            </button>
            {nav("settings")}
            <hr />
            <button
              className="flat nav person"
              title={ui.profile}
              onClick={() => navigate("settings")}
            >
              <b>{profile.nickname?.slice(0, 1) || <Person20Regular />}</b>
              <span className="ellipsis">
                {profile.nickname || ui.localUser}
              </span>
            </button>
          </aside>
          <main key={page + tag}>
            {isNotes ? (
              <>
                <div className="row pageHeading">
                  <h1 className="ellipsis">{tag ? ui.tag(tag) : ui[page]}</h1>
                  <span className="count">{visible.length}</span>
                  <div className="grow" />
                  <button onClick={importNote}>
                    <ArrowImport20Regular />
                    {ui.importFile}
                  </button>
                  <button
                    className="primary"
                    title="Ctrl + N"
                    onClick={() => setDialog("create")}
                  >
                    <Add20Regular />
                    {ui.newNote}
                  </button>
                </div>
                <div className="row toolbar">
                  <button className="flat" onClick={() => setDialog("sort")}>
                    <ArrowSort20Regular />
                    {settings.noteSort === "CREATED" ? ui.created : ui.modified}
                    <ChevronDown16Regular />
                  </button>
                  <div className="grow" />
                  <Icon
                    label={ui.grid}
                    active={!list}
                    onClick={() => run(() => patch({ noteLayout: "MASONRY" }))}
                  >
                    <Grid20Regular />
                  </Icon>
                  <Icon
                    label={ui.list}
                    active={list}
                    onClick={() => run(() => patch({ noteLayout: "LIST" }))}
                  >
                    <TextBulletListLtr20Regular />
                  </Icon>
                  <i />
                  <Icon label={ui.more} onClick={() => setDialog("more")}>
                    <MoreHorizontal20Regular />
                  </Icon>
                </div>
                {!visible.length ? (
                  <Empty>
                    <DocumentMultiple20Regular fontSize={44} />
                    {filter ? ui.noResults : starred ? ui.starHint : ui.noNotes}
                    {filter && (
                      <button onClick={() => setSearch("")}>
                        {ui.clearSearch}
                      </button>
                    )}
                  </Empty>
                ) : (
                  <div className={list ? "notes list" : "notes"}>
                    {visible.map((n) => {
                      const star = stars.includes(n.id);
                      const image = attachment(
                        health,
                        n.id,
                        n.content.match(
                          /!\[[^\]]*\]\((images\/[^)]+)\)/i,
                        )?.[1] || "",
                      );
                      return (
                        <article
                          style={{
                            viewTransitionName: "note-" + indices.get(n.id),
                          }}
                          className={
                            "card " + (n.cover || image ? "illustrated" : "")
                          }
                          key={n.id}
                        >
                          <button
                            className="open flat"
                            onClick={() => open(n)}
                            aria-label={n.title}
                          >
                            <h3 className="ellipsis">{n.title}</h3>
                            <Summary note={n} image={image} />
                          </button>
                          <div className="meta row">
                            <span
                              className="dot"
                              style={{ background: color(n.notebookTag) }}
                            />
                            <span className="ellipsis">
                              {ui.tag(n.notebookTag)}
                            </span>
                            <time>{ui.when(n.lastModified)}</time>
                          </div>
                          <div className="actions row">
                            <Icon
                              label={ui.deleteNote}
                              onClick={() => {
                                setTarget(n);
                                setDialog("remove");
                              }}
                            >
                              <Delete20Regular />
                            </Icon>
                            <Icon
                              label={star ? ui.unstar : ui.star}
                              onClick={() => favorite(n.id)}
                            >
                              {star ? (
                                <Star20Filled color="#e89a09" />
                              ) : (
                                <Star20Regular />
                              )}
                            </Icon>
                          </div>
                        </article>
                      );
                    })}
                  </div>
                )}
              </>
            ) : !online && page !== "settings" ? (
              <>
                <h1>{ui[page]}</h1>
                <Empty>
                  <CloudOff20Regular />
                  {ui.needService}
                  <button onClick={() => run(connect)}>{ui.reconnect}</button>
                </Empty>
              </>
            ) : page === "library" ? (
              <Library settings={settings} patch={patch} {...tools} />
            ) : page === "dictionary" ? (
              <Dictionary {...tools} />
            ) : page === "stats" ? (
              <Stats settings={settings} {...tools} />
            ) : (
              <Preferences
                settings={settings}
                patch={patch}
                profile={profile}
                saveProfile={saveProfile}
                health={health}
                {...tools}
              />
            )}
          </main>
        </div>
      )}
      {dialog && (
        <Modal
          title={
            {
              create: ui.newNote,
              remove: ui.deleteNote,
              connection: online ? ui.service : ui.offline,
              sort: ui.sort,
              more: ui.options,
            }[dialog]
          }
          close={() => setDialog("")}
        >
          {dialog === "create" ? (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                const data = new FormData(e.currentTarget);
                const title = String(data.get("title")).trim() || ui.untitled,
                  inputTag = String(data.get("tag")).trim(),
                  notebookTag =
                    !inputTag || inputTag === ui.defaultNotebook
                      ? defaultTag
                      : inputTag;
                run(async () =>
                  add(
                    online
                      ? await post<Note>("notes/create", { title, notebookTag })
                      : {
                          id: crypto.randomUUID(),
                          title,
                          content: "",
                          notebookTag,
                          createdAt: Date.now(),
                          lastModified: Date.now(),
                        },
                  ),
                );
              }}
            >
              <label>
                {ui.title}
                <input autoFocus name="title" placeholder={ui.untitled} />
              </label>
              <label>
                {ui.notebook}
                <input
                  name="tag"
                  list="tags"
                  defaultValue={ui.tag(tag || defaultTag)}
                />
                <datalist id="tags">
                  {tags.map((t) => (
                    <option key={t}>{ui.tag(t)}</option>
                  ))}
                </datalist>
              </label>
              <footer>
                <button type="button" onClick={() => setDialog("")}>
                  {ui.cancel}
                </button>
                <button disabled={busy} className="primary">
                  {ui.create}
                </button>
              </footer>
            </form>
          ) : dialog === "remove" && target ? (
            <>
              <p>{format(ui.deletePrompt, target.title)}</p>
              <footer>
                <button onClick={() => setDialog("")}>{ui.cancel}</button>
                <button
                  className="danger"
                  disabled={busy}
                  onClick={() =>
                    run(async () => {
                      if (online)
                        await api("notes/item" + byId(target.id), "DELETE");
                      const next = notes.filter((n) => n.id !== target.id);
                      replace(next);
                      if (stars.includes(target.id)) favorite(target.id);
                      if (tag && !next.some((n) => n.notebookTag === tag))
                        setTag("");
                      setDialog("");
                    })
                  }
                >
                  {ui.deleteAction}
                </button>
              </footer>
            </>
          ) : dialog === "sort" ? (
            <>
              {["MODIFIED", "CREATED"].map((v, i) => (
                <button
                  key={v}
                  className="choice flat"
                  onClick={() =>
                    run(async () => {
                      await patch({ noteSort: v });
                      setDialog("");
                    })
                  }
                >
                  {i ? ui.created : ui.modified}
                  {ui.newest}
                  {(settings.noteSort === "CREATED") === !!i && (
                    <Checkmark16Regular />
                  )}
                </button>
              ))}
            </>
          ) : dialog === "more" ? (
            <button
              className="choice flat"
              onClick={() =>
                run(async () => {
                  if (!online) {
                    setDialog("connection");
                    return;
                  }
                  await post("notes/scan");
                  setNotes(await api<Note[]>("notes"));
                  setDialog("");
                  notify(ui.scanned);
                })
              }
            >
              <ArrowSync20Regular />
              {ui.scan}
            </button>
          ) : (
            <>
              <p>
                {health
                  ? ui.appName +
                    " " +
                    health.version +
                    " · MySQL\n" +
                    health.notesDir
                  : ui.demoInfo}
              </p>
              <p>http://127.0.0.1:8765</p>
              <footer>
                <button
                  className="primary"
                  onClick={() => {
                    setDialog("");
                    run(connect);
                  }}
                >
                  {ui.reconnect}
                </button>
              </footer>
            </>
          )}
        </Modal>
      )}
      {message && (
        <div role="status" popover="manual" ref={toast} className="toast">
          {message}
          <Icon label={ui.closeToast} onClick={() => notify("")}>
            <Dismiss20Regular />
          </Icon>
        </div>
      )}
    </Language.Provider>
  );
}
createRoot(document.getElementById("root")!).render(<App />);
