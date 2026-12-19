import { Button, Modal } from "./ui";
import { homepage, version } from "../package.json";
import { HaloCard } from "@/components/ui/halo-card";
import { HaloSwitch } from "@/components/ui/halo-switch";
import { Choice, Setting } from "./ui";
import { HaloInput } from "@/components/ui/halo-input";
import { useStrings, format, preference, languages } from "./i18n";
import {
  Fragment,
  useEffect,
  useState,
  useRef,
  useLayoutEffect,
  useMemo,
} from "react";
import {
  cachePosition,
  measurePosition,
  pendingPosition,
  type Position,
} from "./readingPosition";
import { useWindowFullScreen } from "./useWindowFullScreen";
import {
  Contents,
  ReaderFont,
  ReadingProgress,
  TouchLoupe,
  lookupDirection,
  type ContentsEntry,
  type ProgressHint,
} from "./ReaderTools";
import {
  Add20Regular,
  FullScreenMaximize20Regular,
  FullScreenMinimize20Regular,
  ArrowLeft20Regular,
  Delete20Regular,
  Folder20Regular,
  BookOpen20Regular,
  Search20Regular,
  Options20Regular,
  Grid20Regular,
  TextBulletListLtr20Regular,
} from "@fluentui/react-icons";
import {
  api,
  base,
  byId,
  query,
  post,
  choose,
  record,
  fileUrl,
  type Settings,
  type Health,
  type Profile,
} from "./api";
import { Icon, Empty, type Feedback } from "./ui";
import { sanitize } from "./Editor";
import { themeFor, themes } from "./theme";
import {
  LayoutPanel,
  Options,
  ReadingOptions,
  WritingOptions,
  readerMode,
} from "./Layout";
import { useHorizontalWheel } from "./flow";
import { motion } from "motion/react";
import { useReducedMotion } from "./cult/utils";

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
  const [confirming, setConfirming] = useState(false);
  return (
    <>
      <Icon label={format(ui.remove, name)} onClick={() => setConfirming(true)}>
        <Delete20Regular />
      </Icon>
      {confirming && (
        <Confirmation
          title={format(ui.remove, name)}
          message={format(ui.confirmRemove, name)}
          close={() => setConfirming(false)}
          accept={remove}
        />
      )}
    </>
  );
}
function Confirmation({
  title,
  message,
  close,
  accept,
}: {
  title: string;
  message: string;
  close: () => void;
  accept: () => void;
}) {
  const ui = useStrings();
  return (
    <Modal title={title} close={close}>
      <p>{message}</p>
      <footer>
        <Button onClick={close}>{ui.cancel}</Button>
        <Button
          className="danger"
          onClick={() => {
            close();
            accept();
          }}
        >
          {title}
        </Button>
      </footer>
    </Modal>
  );
}
export type Book = { id: string; displayName: string; title: string };
type Shelf = {
  books: Book[];
  folders: { name: string; id: string; path: string }[];
};
type Meta = {
  metadata: { title: string; author: string; language?: string };
  chapterCount: number;
  toc: ContentsEntry[];
};
type OpenBook = Meta & Position & { book: Book; pendingKey: string };
export function Library(
  props: Feedback & Config & { incoming?: Book; consume: () => void },
) {
  const ui = useStrings();
  const { notify, run } = props;
  const [shelf, reload] = useData<Shelf>("books", notify);
  const [reading, set] = useState<OpenBook>();
  const [selection, setSelection] = useState<string[] | null>(null);
  const [confirm, setConfirm] = useState(false);
  const list = props.settings.noteLayout === "LIST";
  useEffect(() => {
    if (!props.incoming) return;
    props.consume();
    reload();
    open(props.incoming);
  }, [props.incoming]);
  function select(id: string) {
    setSelection((current) =>
      current?.includes(id)
        ? current.filter((key) => key !== id)
        : [...(current ?? []), id],
    );
  }
  async function removeSelected() {
    setConfirm(false);
    try {
      for (const id of selection ?? [])
        await api("books/item" + byId(id), "DELETE");
    } finally {
      setSelection(null);
      reload();
    }
  }
  function open(book: Book) {
    run(async () => {
      const [meta, resp] = await Promise.all([
        api<Meta>("books/meta" + byId(book.id)),
        api<{ key?: string; progress: Position | null }>(
          "books/progress" + byId(book.id),
        ),
      ]);
      const pendingKey = `docbox:pending-reading:${resp.key || book.id}`;
      const saved = pendingPosition(pendingKey) ?? resp.progress;
      set({
        ...meta,
        book,
        pendingKey,
        chapter: Math.min(saved?.chapter || 0, meta.chapterCount - 1),
        fraction: saved?.fraction || 0,
        anchor: saved?.anchor,
      });
    });
  }
  function add(folder: boolean) {
    run(async () => {
      const paths = await choose(
        ui,
        folder ? "" : "epub mobi prc azw3 azw fb2",
        folder,
        !folder,
      );
      try {
        for (const path of paths)
          await post("books/" + (folder ? "folder" : "import"), { path });
      } finally {
        if (paths.length) reload();
      }
    });
  }
  if (reading)
    return (
      <Reader
        key={reading.book.id}
        {...props}
        data={reading}
        close={() => set(undefined)}
      />
    );
  return (
    <>
      <div className="row">
        <h1 className="grow">{ui.library}</h1>
        <Button onClick={() => add(true)}>
          <Folder20Regular />
          {ui.addFolder}
        </Button>
        <Button className="primary" onClick={() => add(false)}>
          <Add20Regular />
          {ui.importBook}
        </Button>
      </div>
      {!!shelf?.books.length && (
        <div className="row toolbar">
          <Button
            className="flat"
            onClick={() => setSelection(selection ? null : [])}
          >
            {selection ? ui.cancel : ui.selectBooks}
          </Button>
          {selection && (
            <>
              <Button
                className="flat"
                onClick={() => setSelection(shelf.books.map((book) => book.id))}
              >
                {ui.selectAll}
              </Button>
              <Button
                disabled={!selection.length}
                onClick={() =>
                  run(async () => {
                    const result = await post<{ path: string }>(
                      "books/export",
                      { ids: selection },
                    );
                    notify(format(ui.exported, result.path));
                    setSelection(null);
                  })
                }
              >
                {ui.exportFile}
              </Button>
              <Button
                className="danger"
                disabled={!selection.length}
                onClick={() => setConfirm(true)}
              >
                {ui.deleteAction} ({selection.length})
              </Button>
            </>
          )}
          <div className="grow" />
          <Icon
            label={ui.grid}
            active={!list}
            onClick={() => run(() => props.patch({ noteLayout: "MASONRY" }))}
          >
            <Grid20Regular />
          </Icon>
          <Icon
            label={ui.list}
            active={list}
            onClick={() => run(() => props.patch({ noteLayout: "LIST" }))}
          >
            <TextBulletListLtr20Regular />
          </Icon>
        </div>
      )}
      {confirm && selection && (
        <Confirmation
          title={ui.deleteAction}
          message={format(ui.deleteBooks, selection.length) + "?"}
          close={() => setConfirm(false)}
          accept={() => run(removeSelected)}
        />
      )}
      {shelf?.folders.map((f) => (
        <HaloCard
          padding="none"
          interactive={false}
          className="panel row"
          key={f.id}
        >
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
        </HaloCard>
      ))}
      {!shelf?.books.length ? (
        <Empty>
          <BookOpen20Regular />
          {ui.bookHint}
        </Empty>
      ) : (
        <div className={list ? "books bookList" : "books"} key={String(list)}>
          {shelf.books.map((b) => (
            <div key={b.id}>
              <Button
                className="book"
                aria-pressed={selection?.includes(b.id)}
                onClick={() => (selection ? select(b.id) : open(b))}
              >
                <BookOpen20Regular />
                <strong>{b.title || b.displayName}</strong>
                <img
                  loading="lazy"
                  alt=""
                  src={base + "books/cover" + byId(b.id)}
                  onError={(e) => (e.currentTarget.hidden = true)}
                />
              </Button>
              <div className="row">
                <span className="grow ellipsis">{b.displayName}</span>
                {!selection && (
                  <Remove
                    name={b.displayName}
                    remove={() =>
                      run(async () => {
                        await api("books/item" + byId(b.id), "DELETE");
                        reload();
                      })
                    }
                  />
                )}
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
  const [positioned, setPositioned] = useState<typeof chapter>();
  const ready = chapter?.index === index && positioned === chapter;
  const content = useMemo(
    () => ({ __html: chapter?.index === index ? chapter.html : "" }),
    [chapter, index],
  );
  const viewport = useRef<HTMLDivElement>(null);
  const hint = useRef<ProgressHint>(null);
  const anchor = useRef<string | null>(null);
  const restored = useRef(0);
  const [fullScreen, setFullScreen] = useState(false);
  const [chrome, setChrome] = useState(true);
  const [contentsIndex, setContentsIndex] = useState<number>();
  const [layoutOpen, setLayoutOpen] = useState(false);
  const [term, setTerm] = useState("");
  const [selection, setSelection] = useState<{ left: number; top: number }>();
  const [lookup, setLookup] = useState<Lookup>();
  const [direction, setDirection] = useState("en-zh");
  const [manage, setManage] = useState(false);
  const reduced = useReducedMotion();
  const windowMode = useWindowFullScreen(setFullScreen, reduced, notify);
  useLayoutEffect(() => {
    setChrome(!fullScreen);
    setLayoutOpen(false);
    setSelection(undefined);
    viewport.current?.focus({ preventScroll: true });
  }, [fullScreen]);
  useEffect(
    () => () => {
      if (window.desktop && windowMode.active())
        window.desktop.setFullScreen(false);
      else if (document.fullscreenElement) void document.exitFullscreen();
    },
    [],
  );
  const lookupRequest = useRef(0);
  function define(word: string, kind: string) {
    const request = ++lookupRequest.current;
    setSelection(undefined);
    setDirection(kind);
    run(async () => {
      const result = await post<Lookup>("dictionaries/lookup", {
        term: word,
        kind,
      });
      if (request === lookupRequest.current) setLookup(result);
    });
  }
  function selectWord() {
    const range = window.getSelection();
    const view = viewport.current;
    if (
      !view ||
      !range?.rangeCount ||
      range.isCollapsed ||
      !view.contains(range.anchorNode) ||
      !view.contains(range.focusNode)
    ) {
      setSelection(undefined);
      return;
    }
    const word = range.toString();
    const rect = range.getRangeAt(0).getBoundingClientRect();
    const paper = view.parentElement!.getBoundingClientRect();
    setTerm(word);
    setSelection({
      left: Math.max(
        0,
        Math.min(
          paper.width - 232,
          rect.left - paper.left + rect.width / 2 - 116,
        ),
      ),
      top: Math.max(
        0,
        Math.min(
          paper.height - 48,
          rect.top - paper.top > 53
            ? rect.top - paper.top - 53
            : rect.bottom - paper.top + 6,
        ),
      ),
    });
  }
  function selectChapter() {
    const range = document.createRange();
    range.selectNodeContents(viewport.current!);
    const selected = window.getSelection()!;
    selected.removeAllRanges();
    selected.addRange(range);
    selectWord();
  }
  const showOnLoad = useRef(false);
  const mode = readerMode(settings);
  const paged = mode === "paged";
  const vertical = settings.readerVertical;
  const horizontal = mode !== "scroll-v";
  const sign = vertical ? -1 : 1;
  const swipe = useRef<{
    x: number;
    y: number;
    first: boolean;
    last: boolean;
  } | null>(null);
  const lastBoundary = useRef(0);
  const image =
    settings.readerTheme === "default" && settings.noteBackground !== "none"
      ? fileUrl(settings.noteBackground)
      : "";
  useHorizontalWheel(viewport, !paged && horizontal ? sign : 0);
  const { id } = data.book;
  const progress = useRef<Position>({
    chapter: index,
    fraction: data.fraction,
    anchor: data.anchor,
  });
  const queue = useRef(Promise.resolve());
  const timer = useRef<number>(0);
  function save() {
    clearTimeout(timer.current);
    timer.current = 0;
    const pos = progress.current;
    const committed = cachePosition(data.pendingKey, pos);
    queue.current = queue.current
      .then(async () => {
        await api("books/progress" + byId(id), "PUT", pos);
        committed?.();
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
  function readingPosition(view: HTMLElement) {
    const { fraction, anchor } = progress.current;
    return measurePosition(view, mode, vertical, fraction, anchor);
  }
  function seek(show: boolean, smooth = false) {
    const view = viewport.current;
    if (!view) return;
    const position = readingPosition(view);
    if (!progress.current.anchor || show) {
      progress.current = { ...progress.current, anchor: position.anchor };
    }
    hint.current?.(position, show);
    restored.current = position.target;
    const offset = horizontal ? Math.abs(view.scrollLeft) : view.scrollTop;
    if (!smooth && Math.abs(offset - position.target) < 1) return;
    view.scrollTo({
      left: horizontal ? sign * restored.current : 0,
      top: horizontal ? 0 : restored.current,
      behavior: smooth && !reduced ? "smooth" : "instant",
    });
  }
  function locate(token: string) {
    const view = viewport.current;
    if (!view) return;
    let name = token;
    try {
      name = decodeURIComponent(token);
    } catch {
      name = token;
    }
    const target = view.querySelector(
      `[data-book-anchor="${CSS.escape(name)}"]`,
    );
    if (!target) return;
    const box = view.getBoundingClientRect();
    const rect = target.getBoundingClientRect();
    if (!horizontal)
      return Math.min(
        1,
        Math.max(
          0,
          (rect.top - box.top + view.scrollTop) /
            Math.max(1, view.scrollHeight - view.clientHeight),
        ),
      );
    const offset =
      Math.abs(view.scrollLeft) +
      (vertical ? box.right - rect.right : rect.left - box.left);
    const left = paged
      ? Math.floor((offset + 1) / view.clientWidth) * view.clientWidth
      : offset;
    return Math.min(
      1,
      Math.max(0, left / Math.max(1, view.scrollWidth - view.clientWidth)),
    );
  }
  function openContents() {
    const view = viewport.current;
    let active = data.toc.length
      ? data.toc.findIndex((entry) => entry.chapter === index)
      : index;
    if (view && chapter?.index === index) {
      const distance = horizontal
        ? view.scrollWidth - view.clientWidth
        : view.scrollHeight - view.clientHeight;
      const offset = horizontal ? Math.abs(view.scrollLeft) : view.scrollTop;
      let nearest = -1;
      data.toc.forEach((entry, entryIndex) => {
        if (entry.chapter !== index || !entry.anchor) return;
        const fraction = locate(entry.anchor);
        if (fraction === undefined) return;
        const start = fraction * distance;
        if (start > nearest && start <= offset + 1) {
          active = entryIndex;
          nearest = start;
        }
      });
    }
    setContentsIndex(active);
    setSelection(undefined);
  }
  useLayoutEffect(() => {
    const view = viewport.current;
    if (!view || chapter?.index !== index) return;
    let disposed = false;
    let timeout: number | undefined;
    function restore() {
      if (
        disposed ||
        !view ||
        !view.clientWidth ||
        !view.clientHeight ||
        progress.current.chapter !== index
      )
        return;
      const jumping = !!anchor.current;
      if (anchor.current) {
        progress.current = {
          chapter: index,
          fraction: locate(anchor.current) ?? 0,
        };
        anchor.current = null;
      }
      seek(showOnLoad.current);
      if (jumping) save();
      showOnLoad.current = false;
      setPositioned(chapter);
    }
    const observer = new ResizeObserver(restore);
    function start() {
      if (disposed || !view) return;
      window.clearTimeout(timeout);
      timeout = undefined;
      restore();
      observer.observe(view);
      view.addEventListener("load", restore, true);
      document.fonts.addEventListener("loadingdone", restore);
    }
    const resuming =
      !ready && (progress.current.fraction > 0 || anchor.current);
    const assets: Promise<unknown>[] = [];
    if (resuming) {
      for (const image of view.querySelectorAll("img")) {
        if (image.complete) continue;
        image.loading = "eager";
        assets.push(image.decode());
      }
      if (document.fonts.status === "loading")
        assets.push(document.fonts.ready);
    }
    if (assets.length) {
      timeout = window.setTimeout(start, 1500);
      void Promise.allSettled(assets).then(() => {
        if (!disposed && timeout !== undefined) start();
      });
    } else start();
    return () => {
      disposed = true;
      window.clearTimeout(timeout);
      observer.disconnect();
      view.removeEventListener("load", restore, true);
      document.fonts.removeEventListener("loadingdone", restore);
    };
  }, [chapter, index, settings]);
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
  function go(chapter: number, fraction = 0) {
    if (chapter < 0 || chapter >= data.chapterCount || chapter === index)
      return;
    setSelection(undefined);
    progress.current = { chapter, fraction };
    setIndex(chapter);
    showOnLoad.current = true;
    save();
  }
  function jump(chapter: number, token?: string | null) {
    if (chapter < 0 || chapter >= data.chapterCount) return;
    setContentsIndex(undefined);
    setSelection(undefined);
    if (chapter !== index) {
      anchor.current = token || null;
      return go(chapter);
    }
    const fraction = token ? (locate(token) ?? 0) : 0;
    progress.current = { chapter, fraction };
    seek(true);
    save();
  }
  function turn(delta: number) {
    if (!viewport.current || !ready) return;
    const page = readingPosition(viewport.current);
    const next = page.current + delta;
    if (next < 0 || next >= page.total)
      return go(index + delta, delta < 0 ? 1 : 0);
    const fraction = next / (page.total - 1);
    progress.current = { chapter: index, fraction };
    seek(true, true);
    clearTimeout(timer.current);
    timer.current = window.setTimeout(save, 600);
  }
  const lastWheel = useRef(0);
  function scrollByPage(delta: number) {
    const view = viewport.current;
    if (!view || !ready) return;
    if (paged) return turn(delta);
    const available = horizontal
      ? view.scrollWidth - view.clientWidth
      : view.scrollHeight - view.clientHeight;
    const position = horizontal ? Math.abs(view.scrollLeft) : view.scrollTop;
    if (delta > 0 ? available - position <= 1 : position <= 1) {
      go(index + delta, delta < 0 ? 1 : 0);
    } else {
      view.scrollBy({
        left: horizontal ? sign * delta * view.clientWidth * 0.9 : 0,
        top: horizontal ? 0 : delta * view.clientHeight * 0.9,
        behavior: reduced ? "instant" : "smooth",
      });
    }
  }
  useEffect(() => {
    function key(event: KeyboardEvent) {
      if (
        event.defaultPrevented ||
        event.altKey ||
        document.querySelector(
          '[role="combobox"][aria-expanded="true"],dialog[open]',
        ) ||
        (event.target as HTMLElement).closest("input,textarea")
      )
        return;
      if (event.ctrlKey || event.metaKey) {
        if (
          event.key.toLowerCase() === "a" &&
          viewport.current?.contains(document.activeElement)
        ) {
          event.preventDefault();
          selectChapter();
        }
        return;
      }
      if (
        event.key === "F11" ||
        (event.key === "Escape" &&
          (fullScreen || windowMode.active() || layoutOpen || selection))
      ) {
        event.preventDefault();
        if (event.repeat) return;
        if (event.key === "Escape" && selection) {
          window.getSelection()?.removeAllRanges();
          setSelection(undefined);
        } else if (event.key === "Escape" && layoutOpen) setLayoutOpen(false);
        else void windowMode.toggle();
        return;
      }
      if ((event.target as HTMLElement).closest('[role="combobox"]')) return;
      if (event.key === "Tab" && !chrome) setChrome(true);
      if (event.shiftKey || event.isComposing) return;
      const delta = (
        {
          ArrowLeft: -sign,
          ArrowRight: sign,
          PageDown: 1,
          PageUp: -1,
        } as Record<string, number>
      )[event.key];
      if (delta) {
        event.preventDefault();
        scrollByPage(delta);
      }
    }
    window.addEventListener("keydown", key);
    return () => window.removeEventListener("keydown", key);
  });
  return (
    <motion.div
      className="reader"
      data-fullscreen={fullScreen}
      data-chrome={chrome}
      onPointerMove={(event) => {
        if (event.pointerType !== "mouse" || event.buttons || chrome) return;
        const rect = event.currentTarget.getBoundingClientRect();
        if (event.clientY - rect.top < 16 || rect.bottom - event.clientY < 16)
          setChrome(true);
      }}
      initial={reduced ? false : { opacity: 0 }}
      animate={{ opacity: 1 }}
      transition={{ duration: reduced ? 0 : 0.18, ease: "easeOut" }}
    >
      <div className="readerTop" inert={!chrome}>
        <div className="row">
          <Icon
            label={ui.backLibrary}
            onClick={() =>
              run(async () => {
                await save();
                if (fullScreen || windowMode.active()) {
                  if (window.desktop) window.desktop.setFullScreen(false);
                  else await windowMode.toggle();
                }
                close();
              })
            }
          >
            <ArrowLeft20Regular />
          </Icon>
          <h2 className="ellipsis" title={data.metadata.title}>
            {data.metadata.title}
          </h2>
          <span className="grow ellipsis readerChapterTitle">
            {data.toc.find((entry) => entry.chapter === index)?.title ||
              format(ui.chapterNumber, index + 1)}
          </span>
          <Button
            className="readerChapter"
            aria-label={ui.contents}
            title={ui.contents}
            onClick={openContents}
          >
            <TextBulletListLtr20Regular />
            {ui.contents}
          </Button>
          <Icon
            label={ui.reader}
            controls="reader-layout"
            active={layoutOpen}
            onClick={() => {
              setLayoutOpen(!layoutOpen);
              setSelection(undefined);
            }}
          >
            <Options20Regular />
          </Icon>
          <Icon
            label={fullScreen ? ui.exitReading : ui.fullReading}
            onClick={windowMode.toggle}
          >
            {fullScreen ? (
              <FullScreenMinimize20Regular />
            ) : (
              <FullScreenMaximize20Regular />
            )}
          </Icon>
        </div>
        <LayoutPanel
          id="reader-layout"
          open={layoutOpen}
          close={() => setLayoutOpen(false)}
        >
          <ReadingOptions
            settings={settings}
            update={(change) => run(() => patch(change))}
          />
          <ReaderFont
            value={settings.readerFont}
            change={(readerFont) => patch({ readerFont })}
            notify={notify}
            run={run}
          />
        </LayoutPanel>
      </div>
      {contentsIndex !== undefined && (
        <Contents
          entries={data.toc}
          active={contentsIndex}
          count={data.chapterCount}
          jump={(entry) => jump(entry.chapter, entry.anchor)}
          close={() => setContentsIndex(undefined)}
        />
      )}
      <div
        className="readerPaper panel"
        data-paper={settings.readerTheme}
        data-ink={image ? settings.noteBackgroundInk : "auto"}
        style={{
          padding: settings.readerMargin,
          backgroundImage: image ? `url("${image}")` : undefined,
        }}
      >
        {!ready && <span className="readerLoading">{ui.loading}</span>}
        <div
          ref={viewport}
          key={`${index}:${mode}:${vertical}`}
          data-ready={ready}
          className="prose"
          tabIndex={0}
          onMouseDown={() => setSelection(undefined)}
          onMouseUp={selectWord}
          onKeyUp={selectWord}
          onKeyDown={(event) => {
            if (event.key === "Enter")
              (event.target as HTMLElement)
                .closest("a[role=link]")
                ?.dispatchEvent(new MouseEvent("click", { bubbles: true }));
          }}
          onTouchStart={(event) => {
            const touch = event.touches[0];
            const view = event.currentTarget;
            const distance = horizontal
              ? view.scrollWidth - view.clientWidth
              : view.scrollHeight - view.clientHeight;
            const position = horizontal
              ? Math.abs(view.scrollLeft)
              : view.scrollTop;
            swipe.current =
              event.touches.length === 1
                ? {
                    x: touch.clientX,
                    y: touch.clientY,
                    first: position <= 1,
                    last: distance - position <= 1,
                  }
                : null;
            setSelection(undefined);
          }}
          onTouchEnd={(event) => {
            if (!window.getSelection()?.isCollapsed) return selectWord();
            const start = swipe.current;
            swipe.current = null;
            if (!start) return;
            const touch = event.changedTouches[0];
            const dx = start.x - touch.clientX;
            const dy = start.y - touch.clientY;
            const offset = horizontal ? sign * dx : dy;
            if (
              Math.abs(offset) <= Math.max(38, Math.abs(horizontal ? dy : dx))
            )
              return;
            if (paged || (offset > 0 ? start.last : start.first))
              scrollByPage(Math.sign(offset));
          }}
          data-vertical={vertical}
          data-mode={mode}
          style={{
            fontSize: settings.readerTextScale * 0.18,
            lineHeight: settings.readerLineHeightTenths / 10,
          }}
          onWheel={(event) => {
            if (event.ctrlKey || event.shiftKey || !ready) return;
            if (fullScreen && chrome && !layoutOpen) setChrome(false);
            const delta =
              Math.abs(event.deltaY) > Math.abs(event.deltaX)
                ? event.deltaY
                : sign * event.deltaX;
            if (Math.abs(delta) < 4) return;
            const now = performance.now();
            if (paged) {
              if (now - lastWheel.current < 280) return;
              lastWheel.current = now;
              turn(Math.sign(delta));
            } else {
              const view = event.currentTarget;
              const distance = horizontal
                ? view.scrollWidth - view.clientWidth
                : view.scrollHeight - view.clientHeight;
              const position = horizontal
                ? Math.abs(view.scrollLeft)
                : view.scrollTop;
              const edge = delta > 0 ? distance - position <= 1 : position <= 1;
              if (edge && now - lastBoundary.current > 350)
                scrollByPage(Math.sign(delta));
              lastBoundary.current = now;
            }
          }}
          onClick={(event) => {
            if (!window.getSelection()?.isCollapsed) return;
            const element = event.target as HTMLElement;
            const link = element.closest<HTMLAnchorElement>("a[role=link]");
            if (link) {
              const match = /^(?:\/reader\/chapter\/(\d+))?(?:#(.*))?$/.exec(
                link.title,
              );
              if (match) jump(match[1] ? Number(match[1]) : index, match[2]);
              return;
            }
            if (element.closest("details,a")) return;
            const rect = event.currentTarget.getBoundingClientRect();
            const fraction = (event.clientX - rect.left) / rect.width;
            if (fraction < 0.3 || fraction > 0.7)
              scrollByPage(fraction < 0.3 ? -sign : sign);
            else {
              setLayoutOpen(false);
              setChrome(!chrome);
            }
          }}
          onScroll={(e) => {
            const v = e.currentTarget;
            setSelection(undefined);
            if (paged || !ready || progress.current.chapter !== index) return;
            const offset = horizontal ? Math.abs(v.scrollLeft) : v.scrollTop;
            if (Math.abs(offset - restored.current) < 1) return;
            restored.current = NaN;
            const distance = horizontal
              ? v.scrollWidth - v.clientWidth
              : v.scrollHeight - v.clientHeight;
            const fraction = Math.min(
              1,
              Math.max(0, offset / Math.max(1, distance)),
            );
            const position = measurePosition(v, mode, vertical, fraction);
            progress.current = {
              chapter: index,
              fraction,
              anchor: position.anchor,
            };
            hint.current?.(position, true);
            clearTimeout(timer.current);
            timer.current = window.setTimeout(save, 600);
          }}
          dangerouslySetInnerHTML={content}
        />
        <TouchLoupe
          key={`loupe:${index}:${mode}:${vertical}`}
          viewport={viewport}
          vertical={vertical}
        />
        {selection && !lookup && (
          <div
            className="readerSelection row"
            style={selection}
            onMouseDown={(event) => event.preventDefault()}
          >
            <Button
              className="flat"
              onClick={() =>
                run(async () => {
                  await navigator.clipboard.writeText(term);
                  window.getSelection()?.removeAllRanges();
                  setSelection(undefined);
                })
              }
            >
              {ui.copy}
            </Button>
            <Button className="flat" onClick={selectChapter}>
              {ui.selectAll}
            </Button>
            <Button
              className="flat"
              disabled={!term.trim()}
              onClick={() =>
                define(
                  term.trim().slice(0, 4000),
                  lookupDirection(term, data.metadata.language ?? ""),
                )
              }
            >
              {ui.lookup}
            </Button>
          </div>
        )}
      </div>
      {lookup &&
        (manage ? (
          <Modal
            key="packs"
            title={ui.managePacks}
            close={() => setManage(false)}
          >
            <Dictionary
              run={run}
              notify={notify}
              manageOnly
              initialKind={direction}
            />
          </Modal>
        ) : (
          <Modal
            key="definitions"
            title={lookup.query || term.slice(0, 48)}
            close={() => {
              lookupRequest.current++;
              setLookup(undefined);
            }}
          >
            <div className="lookupDirections">
              {Object.entries({
                "en-zh": ui.enZh,
                "en-en": ui.enEn,
                "fr-zh": ui.frZh,
                "zh-zh": ui.zhZh,
                "zh-en": ui.zhEn,
                "zh-fr": ui.zhFr,
              }).map(([kind, name]) => (
                <Button
                  key={kind}
                  className={kind === direction ? "primary" : ""}
                  onClick={() => define(lookup.query || term, kind)}
                >
                  {name}
                </Button>
              ))}
            </div>
            <Definitions result={lookup} />
            {lookup.suggestions?.map((word) => (
              <Button key={word} onClick={() => define(word, direction)}>
                {word}
              </Button>
            ))}
            <Button className="flat" onClick={() => setManage(true)}>
              {ui.managePacks}
            </Button>
          </Modal>
        ))}
      <ReadingProgress
        key={index}
        ref={hint}
        chapter={index}
        count={data.chapterCount}
        vertical={vertical}
        chrome={chrome}
        go={go}
        turn={scrollByPage}
      />
    </motion.div>
  );
}
type Pack = {
  id: string;
  name: string;
  kind: string;
  entryCount: number;
  builtin?: boolean;
};
type Lookup = {
  query: string;
  hits: { info: Pack; entries: { headword: string; definition: string }[] }[];
  suggestions: string[];
};
function Definitions({ result }: { result: Lookup }) {
  const ui = useStrings();
  return (
    <div className="definitions">
      {!result.hits.length && <p>{ui.noEntries}</p>}
      {result.hits.map((hit) => (
        <div key={hit.info.id}>
          <small>{hit.info.name || ui.dictionary}</small>
          {hit.entries.map((entry, index) => (
            <p key={index}>
              <b>{entry.headword}</b>
              {"\n" + entry.definition}
            </p>
          ))}
        </div>
      ))}
    </div>
  );
}
export function Dictionary({
  notify,
  run,
  manageOnly = false,
  initialKind = "en-zh",
}: Feedback & { manageOnly?: boolean; initialKind?: string }) {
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
  const [kind, setKind] = useState(initialKind),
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
      {!manageOnly && <h1>{ui.dictionary}</h1>}
      <form
        className="row panel"
        onSubmit={(e) => {
          e.preventDefault();
          lookup(term);
        }}
      >
        <Choice
          aria-label={ui.direction}
          value={kind}
          onValueChange={(next) => {
            setKind(next);
            set(undefined);
          }}
        >
          {Object.entries(directions).map(([k, v]) => (
            <option key={k} value={k}>
              {v}
            </option>
          ))}
        </Choice>
        {!manageOnly && (
          <>
            <HaloInput
              autoFocus
              placeholder={ui.lookupHint}
              shellClassName="grow"
              value={term}
              onChange={(e) => setTerm(e.target.value)}
            />
            <Button className="primary">
              <Search20Regular />
              {ui.lookup}
            </Button>
          </>
        )}
      </form>
      {result && (
        <HaloCard padding="none" interactive={false} className="panel">
          <h2>{result.query}</h2>
          <Definitions result={result} />
          {result.suggestions.map((s) => (
            <Button key={s} onClick={() => lookup(s)}>
              {s}
            </Button>
          ))}
        </HaloCard>
      )}
      <div className="row">
        {!manageOnly && <h2 className="grow">{ui.managePacks}</h2>}
        <Button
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
        </Button>
        <Button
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
        </Button>
      </div>
      {!packs?.length && <p>{ui.packHint}</p>}
      {packs?.map((p) => (
        <HaloCard
          padding="none"
          interactive={false}
          className="row panel"
          key={p.id}
        >
          <strong className="grow">{packName(p)}</strong>
          <small>{ui.count(p.entryCount, ui.entry, ui.entries)}</small>
          {!p.builtin && (
            <Remove
              name={packName(p)}
              remove={() =>
                run(async () => {
                  await api("dictionaries/item" + byId(p.id), "DELETE");
                  reload();
                })
              }
            />
          )}
        </HaloCard>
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
  profile,
}: Feedback & { settings: Settings; profile: Profile }) {
  const ui = useStrings();
  const [days, set] = useState(90);
  const [confirming, setConfirming] = useState(false);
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
        {profile.avatarPath && (
          <img className="avatar" alt="" src={fileUrl(profile.avatarPath)} />
        )}
        <span className="ellipsis">{profile.nickname}</span>
        <Choice
          aria-label={ui.period}
          value={days}
          onValueChange={(next) => set(Number(next))}
        >
          {[7, 30, 90, 365].map((n) => (
            <option value={n} key={n}>
              {format(ui.lastDays, n)}
            </option>
          ))}
        </Choice>
        <Button onClick={() => setConfirming(true)}>{ui.clearStats}</Button>
        {confirming && (
          <Confirmation
            title={ui.clearStats}
            message={ui.clearWarning}
            close={() => setConfirming(false)}
            accept={() => {
              run(async () => {
                await api("stats", "DELETE");
                reload();
              });
            }}
          />
        )}
      </div>
      {!settings.statsEnabled && <p>{ui.statsOff}</p>}
      {t && report && (
        <>
          <div className="metrics">
            {[ui.minutes, ui.booksRead, ui.opened, ui.saves].map((label, i) => (
              <HaloCard
                padding="none"
                interactive={false}
                className="panel"
                key={label}
              >
                <small>{label}</small>
                <p className="metricValue">
                  {
                    [
                      Math.floor(t.readSeconds / 60),
                      t.booksRead,
                      t.docsOpened,
                      t.editCount,
                    ][i]
                  }
                </p>
              </HaloCard>
            ))}
          </div>
          {settings.statsShowHeatmap && (
            <HaloCard padding="none" interactive={false} className="panel">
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
            </HaloCard>
          )}
          {settings.statsShowRanking &&
            [report.rankingRead, report.rankingEdit].map((list, i) => (
              <HaloCard
                padding="none"
                interactive={false}
                key={i}
                className="panel"
              >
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
              </HaloCard>
            ))}
        </>
      )}
    </>
  );
}
export function ProfilePage({
  profile,
  saveProfile,
  run,
}: {
  profile: Profile;
  saveProfile: (profile: Profile) => Promise<void>;
  run: Feedback["run"];
}) {
  const ui = useStrings();
  const [draft, setDraft] = useState({
    ...profile,
    nickname: profile.nickname ?? "",
    email: profile.email ?? "",
    github: profile.github ?? "",
  });
  const fields = { nickname: ui.nickname, email: ui.email, github: "GitHub" };
  return (
    <div className="prefs profilePage">
      <h1>{ui.profile}</h1>
      <HaloCard padding="none" interactive={false} className="panel">
        <form
          onSubmit={(event) => {
            event.preventDefault();
            const next = {
              ...draft,
              nickname: draft.nickname.trim(),
              email: draft.email.trim(),
              github: draft.github.trim(),
            };
            setDraft(next);
            run(() => saveProfile(next));
          }}
        >
          {window.desktop && (
            <Setting name={ui.avatar}>
              {draft.avatarPath && (
                <>
                  <img
                    className="avatar"
                    alt=""
                    src={fileUrl(draft.avatarPath)}
                  />
                  <Button
                    onClick={() => setDraft({ ...draft, avatarPath: "" })}
                  >
                    {ui.deleteAction}
                  </Button>
                </>
              )}
              <Button
                onClick={() =>
                  run(async () => {
                    const [path] = await choose(ui, "jpg jpeg png webp");
                    if (path)
                      setDraft((current) => ({ ...current, avatarPath: path }));
                  })
                }
              >
                {ui.importImage}
              </Button>
            </Setting>
          )}
          {(["nickname", "email", "github"] as const).map((field) => (
            <Setting key={field} name={fields[field]}>
              <HaloInput
                name={field}
                aria-label={fields[field]}
                placeholder={field === "nickname" ? ui.localUser : undefined}
                value={draft[field]}
                onChange={(event) =>
                  setDraft({ ...draft, [field]: event.target.value })
                }
              />
            </Setting>
          ))}
          <footer>
            <Button className="primary">{ui.saveProfile}</Button>
          </footer>
        </form>
      </HaloCard>
    </div>
  );
}

type Assets = { fonts: { displayName: string; fileName: string }[] };
export function Preferences({
  settings: s,
  patch,
  health,
  notify,
  run,
}: Feedback & Config & { health: Health | null }) {
  const ui = useStrings();
  const [fonts, refreshFonts] = useData<Assets>(health ? "fonts" : "", notify);
  const { theme, accents, accent } = themeFor(s);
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
        <HaloSwitch
          aria-label={name}
          checked={!!s[k]}
          onCheckedChange={(checked) => update(k, checked)}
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
      <HaloCard padding="none" interactive={false} className="panel">
        <Setting name={ui.language}>
          <Choice
            aria-label={ui.language}
            value={preference(s.language)}
            onValueChange={(next) => update("language", next)}
          >
            <option value="system">{ui.system}</option>
            {Object.entries(languages).map(([tag, name]) => (
              <option lang={tag} value={tag} key={tag}>
                {name}
              </option>
            ))}
          </Choice>
        </Setting>
        <Setting name={ui.palette}>
          <Choice
            aria-label={ui.palette}
            value={theme?.id ?? "WINDOWS"}
            onValueChange={(next) => update("themeMode", next)}
          >
            <option value="WINDOWS">Windows · {ui.system}</option>
            {themes.map(({ id, flavor }) => (
              <option key={id} value={id}>
                Catppuccin {flavor.name}
              </option>
            ))}
          </Choice>
        </Setting>
        {theme ? (
          <Setting name={ui.accent}>
            <span className="swatch" aria-hidden />
            <Choice
              aria-label={ui.accent}
              value={accent.name.toUpperCase()}
              onValueChange={(next) => update("seedColor", next)}
            >
              {accents.map(({ name }) => (
                <option key={name} value={name.toUpperCase()}>
                  {name}
                </option>
              ))}
            </Choice>
          </Setting>
        ) : (
          <Setting name={ui.theme}>
            <Choice
              aria-label={ui.theme}
              value={s.darkMode}
              onValueChange={(next) => update("darkMode", next)}
            >
              <option value="FOLLOW_SYSTEM">{ui.system}</option>
              <option value="LIGHT">{ui.light}</option>
              <option value="DARK">{ui.dark}</option>
            </Choice>
          </Setting>
        )}
        {health && (
          <>
            <Options
              name={ui.home}
              value={s.homeTarget.toLowerCase()}
              items={{ notes: ui.notes, library: ui.library, stats: ui.stats }}
              change={(next) => update("homeTarget", next)}
            />
            {toggle("statsEnabled", ui.track)}
            {toggle("statsTrackReading", ui.trackReading)}
            {toggle("statsTrackDocuments", ui.trackNotes)}
            {toggle("statsShowHeatmap", ui.showHeat)}
            {toggle("statsShowRanking", ui.showRanking)}
            {toggle("cardEnabled", ui.card)}
            {s.cardEnabled && (
              <>
                <Options
                  name={ui.position}
                  value={s.cardPosition}
                  items={{ before: ui.before, after: ui.after }}
                  change={(next) => update("cardPosition", next)}
                />
                {toggle("cardShowAvatar", ui.showAvatar)}
                {toggle("cardShowNickname", ui.showNickname)}
                {toggle("cardShowEmail", ui.showEmail)}
                {toggle("cardShowGithub", ui.showGithub)}
              </>
            )}
          </>
        )}
      </HaloCard>
      <h3>{ui.writing}</h3>
      <HaloCard padding="none" interactive={false} className="panel">
        <WritingOptions
          settings={s}
          update={(changes) => run(() => patch(changes))}
        />
      </HaloCard>
      <h3>{ui.caretSection}</h3>
      <HaloCard padding="none" interactive={false} className="panel">
        <Options
          name={ui.caretMotion}
          value={s.caretDuration}
          items={{
            0: ui.caretInstant,
            60: "60 ms",
            90: "90 ms",
            150: "150 ms",
          }}
          change={(value) => run(() => patch({ caretDuration: Number(value) }))}
        />
        <Options
          name={ui.caretShape}
          value={s.caretShape}
          items={{
            BAR: `${ui.caretBar}  │`,
            UNDERLINE: `${ui.caretUnderline}  _`,
            FILLED: `${ui.caretFilled}  ■`,
            OUTLINE: `${ui.caretOutline}  □`,
          }}
          change={(value) => update("caretShape", value)}
        />
        {toggle("caretBlink", ui.caretBlink)}
      </HaloCard>
      <h3>{ui.reader}</h3>
      <HaloCard padding="none" interactive={false} className="panel">
        <ReadingOptions
          settings={s}
          update={(changes) => run(() => patch(changes))}
        />
      </HaloCard>
      {health && (
        <>
          <h3>{ui.assets}</h3>
          <HaloCard padding="none" interactive={false} className="panel">
            {(["noteFont", "readerFont"] as const).map((k, i) => (
              <Setting key={k} name={i ? ui.bookFont : ui.noteFont}>
                <Choice
                  aria-label={i ? ui.bookFont : ui.noteFont}
                  value={s[k]}
                  onValueChange={(next) => update(k, next)}
                >
                  <option value="system">{ui.systemFont}</option>
                  {fonts?.fonts.map((f) => (
                    <option key={f.fileName} value={f.fileName}>
                      {f.displayName}
                    </option>
                  ))}
                </Choice>
              </Setting>
            ))}
            <Setting name={ui.noteBackground}>
              <Choice
                aria-label={ui.background}
                value={s.noteBackground || "none"}
                onValueChange={(next) => update("noteBackground", next)}
              >
                <option value="none">{ui.noBackground}</option>
                {paths.map((p) => (
                  <option key={p} value={p}>
                    {p.split(/[\\/]/).pop()}
                  </option>
                ))}
              </Choice>
            </Setting>
            {["fonts", "backgrounds"].map((kind, i) => {
              const reload = i ? refreshImages : refreshFonts;
              return (
                <Fragment key={kind}>
                  <Setting name={i ? ui.backgrounds : ui.fonts}>
                    <Button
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
                    </Button>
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
                </Fragment>
              );
            })}
          </HaloCard>
        </>
      )}
      <h3>{ui.about}</h3>
      <HaloCard padding="none" interactive={false} className="panel">
        <Setting name={ui.appName}>Windows · {version}</Setting>
        <Setting name={ui.projectLink}>
          <a href={homepage} target="_blank" rel="noopener noreferrer">
            {homepage.replace("https://", "")}
          </a>
        </Setting>
      </HaloCard>
    </div>
  );
}
