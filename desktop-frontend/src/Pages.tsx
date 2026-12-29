import {PdfPages} from './pdf/PdfPages';
import {useBookSettings} from './pdf/useBookSettings';
import {Manager} from './sources/Manager';
import {onlineChapters} from './sources/reader';
import {explain} from './sources/labels';
import {Online, BookPanel, type OnlineRequest} from './sources/Online';
import {bookKey, shelf as savedShelf, sources} from './sources/store';
import {fold} from './sources/parser';
import type {Listing} from './sources/engine';
import type {Source} from './sources/transport';
import {BookShelf, type ShelfItem, type ShelfSort} from './BookShelf';
import {useText} from './sources/platform';
import {BookLoading, Button, Modal} from './ui';
import {fitSingleImage} from './singleImage';
import {
  useFileImport,
  ManagementPage,
  Group,
  AssetRow,
  Selections,
} from './Management';
import {HaloCard} from '@/components/ui/halo-card';
import {Choice, Setting} from './ui';
import {HaloInput} from '@/components/ui/halo-input';
import {useStrings, format} from './i18n';
import {useEffect, useState, useRef, useLayoutEffect, useMemo} from 'react';
import {
  cachePosition,
  measurePosition,
  pendingPosition,
  type Position,
} from './readingPosition';
import {useWindowFullScreen} from './useWindowFullScreen';
import {
  Contents,
  ReaderFont,
  ReadingProgress,
  TouchLoupe,
  lookupDirection,
  type ContentsEntry,
  type ProgressHint,
} from './ReaderTools';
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
  Globe20Regular,
  CheckmarkCircle20Regular,
  BookLetter20Regular,
  TextBulletListLtr20Regular,
} from '@fluentui/react-icons';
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
  type Profile,
} from './api';
import {Icon, Empty, type Feedback} from './ui';
import {sanitize} from './Editor';
import {LayoutPanel, ReadingOptions, readerMode} from './Layout';
import {useHorizontalWheel} from './flow';
import {motion} from 'motion/react';
import {useReducedMotion} from './cult/utils';

type Config = {
  settings: Settings;
  patch: (s: Partial<Settings>) => Promise<void>;
};
export function useData<T>(path: string, notify: Feedback['notify']) {
  const [data, set] = useState<T>();
  const [version, reload] = useState(0);
  const [error, setError] = useState('');
  useEffect(() => {
    if (!path) return;
    setError('');
    let live = true;
    api<T>(path)
      .then(result => {
        if (live) set(result);
      })
      .catch(e => {
        if (live) {
          setError(e.message);
          notify(e.message);
        }
      });
    return () => {
      live = false;
    };
  }, [path, version]);
  return [data, () => reload(v => v + 1), error] as const;
}
function Remove({name, remove}: {name: string; remove: () => void}) {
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
export type Book = {
  id: string;
  displayName: string;
  title: string;
  extension?: string;
  folderId?: string | null;
  addedAt?: number;
};
export type Shelf = {
  books: Book[];
  folders: {name: string; id: string; path: string; addedAt?: number}[];
};
type Meta = {
  metadata: {title: string; author: string; language?: string};
  chapterCount: number;
  toc: ContentsEntry[];
};
type OpenBook = Meta &
  Position & {book: Book; pendingKey: string; online?: OnlineRequest};
export function OnlineReader({
  request,
  ...props
}: Feedback & Config & {request: OnlineRequest; close: () => void}) {
  const {book, index} = request;
  const key = bookKey(book);
  const id = 'online:' + key;
  const pendingKey = 'docbox:pending-reading:' + id;
  const saved = index === undefined ? pendingPosition(pendingKey) : undefined;
  const chapter = Math.max(
    0,
    Math.min(
      book.chapters.length - 1,
      index ??
        saved?.chapter ??
        (parseInt(localStorage.getItem('reading:' + key) ?? '0', 10) || 0),
    ),
  );
  const {title, author} = book.hit;
  return (
    <Reader
      {...props}
      data={{
        book: {id, title, displayName: title},
        metadata: {title, author},
        chapterCount: book.chapters.length,
        toc: book.chapters.map(({title}, chapter) => ({title, chapter})),
        pendingKey,
        online: request,
        chapter,
        fraction: saved?.fraction ?? 0,
        anchor: saved?.anchor,
      }}
    />
  );
}
export function Library(
  props: Feedback &
    Config & {
      query: string;
      submit: number;
      clearSearch: () => void;
      incoming?: Book;
      consume: () => void;
    },
) {
  const ui = useStrings();
  const {notify, run} = props;
  const [shelf, reload, shelfError] = useData<Shelf>('books', notify);
  const sourceText = useText();
  const [saved, setSaved] = useState<Listing[]>([]);
  const [rules, setRules] = useState<Source[]>([]);
  const sourceNames = useMemo(
    () => new Map(rules.map(({id, name}) => [id, name])),
    [rules],
  );
  const [onlineBook, setOnlineBook] = useState<Listing>();
  const [manager, setManager] = useState<'add' | 'list'>();
  useEffect(() => {
    window.addEventListener('docbox:books-changed', reload);
    return () => window.removeEventListener('docbox:books-changed', reload);
  }, [reload]);
  const reduced = useReducedMotion();
  const [folderId, setFolderId] = useState<string>();
  const folder = shelf?.folders.find(f => f.id === folderId);
  const [pdf, setPdf] = useState<Book>();
  const [folderSort, setFolderSort] = useState<ShelfSort>({
    key: 'title',
    ascending: true,
  });
  const [reading, set] = useState<OpenBook>();
  const [remoteReading, readRemote] = useState<OnlineRequest>();
  const [sort, setSort] = useState<ShelfSort>();
  const returnBook = useRef('');
  const previousManager = useRef(manager);
  useLayoutEffect(() => {
    if (!manager && previousManager.current) {
      const selector =
        previousManager.current === 'add'
          ? '.secondaryImport'
          : '.manageSources';
      document.querySelector<HTMLElement>(`.library ${selector}`)?.focus();
    }
    previousManager.current = manager;
  }, [manager]);
  useLayoutEffect(() => {
    if (reading || pdf || !returnBook.current) return;
    const button = document.getElementById(returnBook.current);
    if (button) {
      button.focus({preventScroll: true});
      button.scrollIntoView({block: 'nearest'});
    }
    returnBook.current = '';
  }, [reading, pdf, folderId]);
  const [selection, setSelection] = useState<string[] | null>(null);
  const [confirm, setConfirm] = useState(false);
  useEffect(() => {
    if (manager || onlineBook) return;
    let live = true;
    Promise.all([savedShelf(), sources()])
      .then(([entries, entriesRules]) => {
        if (live) {
          setSaved(entries);
          setRules(entriesRules);
        }
      })
      .catch(() => {
        if (live) notify(sourceText.storage);
      });
    return () => {
      live = false;
    };
  }, [manager, onlineBook, remoteReading]);
  const filter = fold(props.query.trim());
  const folderNames = new Map(
    shelf?.folders.map(f => [f.id, f.name || f.path]),
  );
  const counts = new Map<string, number>();
  for (const book of shelf?.books ?? [])
    if (book.folderId)
      counts.set(book.folderId, (counts.get(book.folderId) ?? 0) + 1);
  const local =
    shelf?.books.filter(b => {
      if (folder && b.folderId !== folder.id) return false;
      const series = b.folderId && folderNames.get(b.folderId);
      if (!filter) return !!folder || !series;
      return fold(
        `${b.title} ${b.displayName} ${folder ? '' : series || ''}`,
      ).includes(filter);
    }) ?? [];
  const remote =
    selection || folder
      ? []
      : saved.filter(b =>
          fold(`${b.hit.title} ${b.hit.author}`).includes(filter),
        );
  const visibleIds = new Set(local.map(b => b.id));
  const selected = selection?.filter(id => visibleIds.has(id)) ?? [];
  useEffect(() => {
    if (selection && selection.length !== selected.length)
      setSelection(selected);
  }, [filter]);
  const list = props.settings.noteLayout === 'LIST';
  useEffect(() => {
    if (!props.incoming) return;
    props.consume();
    reload();
    open(props.incoming);
  }, [props.incoming]);
  function select(id: string) {
    setSelection(current =>
      current?.includes(id)
        ? current.filter(key => key !== id)
        : [...(current ?? []), id],
    );
  }
  async function removeSelected() {
    setConfirm(false);
    try {
      for (const id of selected) await api('books/item' + byId(id), 'DELETE');
    } finally {
      setSelection(null);
      reload();
    }
  }
  function open(book: Book) {
    if (/\.pdf$/i.test(book.displayName)) {
      setPdf(book);
      return;
    }
    run(async () => {
      const [meta, resp] = await Promise.all([
        api<Meta>('books/meta' + byId(book.id)),
        api<{key?: string; progress: Position | null}>(
          'books/progress' + byId(book.id),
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
        folder ? '' : 'epub mobi prc azw3 azw fb2 pdf',
        folder,
        !folder,
      );
      try {
        for (const path of paths)
          await post('books/' + (folder ? 'folder' : 'import'), {path});
      } finally {
        if (paths.length) {
          props.clearSearch();
          reload();
        }
      }
    });
  }
  if (manager)
    return (
      <Manager add={manager === 'add'} close={() => setManager(undefined)} />
    );
  if (remoteReading)
    return (
      <OnlineReader
        {...props}
        request={remoteReading}
        close={() => {
          setOnlineBook(undefined);
          readRemote(undefined);
        }}
      />
    );
  if (pdf)
    return (
      <PdfReader
        key={pdf.id}
        book={pdf}
        defaults={props.settings}
        notify={notify}
        close={() => setPdf(undefined)}
      />
    );
  if (reading)
    return (
      <Reader
        key={reading.book.id}
        {...props}
        data={reading}
        close={() => set(undefined)}
      />
    );
  function changeFolder(id?: string) {
    if (!id && folder) returnBook.current = 'book-folder-' + folder.id;
    props.clearSearch();
    setSelection(null);
    setFolderId(id);
    setFolderSort({key: 'title', ascending: true});
    document.querySelector('main')?.scrollTo(0, 0);
  }
  const entries: ShelfItem[] = [
    ...(!folder && !selection
      ? (shelf?.folders ?? [])
          .filter(f => fold(f.name || f.path).includes(filter))
          .map(f => ({
            id: 'folder-' + f.id,
            folder: true,
            title: f.name || f.path,
            format: ui.seriesFolder,
            subtitle: ui.count(counts.get(f.id) ?? 0, ui.volume, ui.volumes),
            added: f.addedAt,
            open: () => changeFolder(f.id),
            action: (
              <Remove
                name={f.name}
                remove={() =>
                  run(async () => {
                    await api('books/folder' + byId(f.id), 'DELETE');
                    reload();
                  })
                }
              />
            ),
          }))
      : []),
    ...local.map(b => ({
      id: b.id,
      title:
        b.title?.trim() ||
        b.displayName.replace(/\.(pdf|epub|fb2|mobi|azw3?|prc)$/i, '') ||
        b.displayName,
      format:
        b.extension?.toUpperCase() ||
        b.displayName.match(/\.([^.]+)$/)?.[1].toUpperCase() ||
        '—',
      subtitle: !folder && b.folderId ? folderNames.get(b.folderId) : undefined,
      cover: base + 'books/cover' + byId(b.id),
      added: b.addedAt,
      selected: selection?.includes(b.id),
      open: () => {
        if (selection) select(b.id);
        else {
          returnBook.current = 'book-' + b.id;
          open(b);
        }
      },
      action: !selection && (
        <Remove
          name={b.displayName}
          remove={() =>
            run(async () => {
              await api('books/item' + byId(b.id), 'DELETE');
              reload();
            })
          }
        />
      ),
    })),
    ...remote.map(b => ({
      id: bookKey(b),
      title: b.hit.title,
      format: sourceText.online,
      subtitle: [b.hit.author, sourceNames.get(b.hit.sourceId)]
        .filter(Boolean)
        .join(' · '),
      open: () => setOnlineBook(b),
    })),
  ];
  return (
    <motion.div
      key={folderId ?? 'all'}
      className="library"
      data-shelf={folderId ?? 'all'}
      initial={reduced ? false : {opacity: 0, y: 6}}
      animate={{opacity: 1, y: 0}}
      transition={{duration: reduced ? 0 : 0.18, ease: 'easeOut'}}
    >
      <div className="row pageHeading">
        {folder && (
          <Icon label={ui.backLibrary} onClick={() => changeFolder()}>
            <ArrowLeft20Regular />
          </Icon>
        )}
        <h1 className="ellipsis" title={folder?.path}>
          {folder?.name || folder?.path || ui.library}
        </h1>
        {shelf && <span className="count">{entries.length}</span>}
        <div className="grow" />
        {folder && !selection && (
          <Button
            onClick={() =>
              run(async () => {
                await post('books/folder', {path: folder.path});
                reload();
                notify(ui.folderScanned);
              })
            }
          >
            {ui.scanFolder}
          </Button>
        )}
        {!selection && !folder && (
          <>
            <Button
              className="flat secondaryImport"
              title={sourceText.add}
              aria-label={sourceText.add}
              onClick={() => setManager('add')}
            >
              <Globe20Regular />
              <span>{sourceText.add}</span>
            </Button>
            <Button
              className="flat secondaryImport"
              title={ui.addFolder}
              aria-label={ui.addFolder}
              onClick={() => add(true)}
            >
              <Folder20Regular />
              <span>{ui.addFolder}</span>
            </Button>
            <Button className="primary" onClick={() => add(false)}>
              <Add20Regular />
              {ui.importBook}
            </Button>
          </>
        )}
      </div>
      {shelf &&
        (!!shelf.books.length ||
          !!shelf.folders.length ||
          !!saved.length ||
          !!rules.length) && (
          <div className="row toolbar">
            {(!!local.length || selection) && (
              <Button
                className="flat"
                disabled={!selection && !local.length}
                onClick={() => setSelection(selection ? null : [])}
              >
                <CheckmarkCircle20Regular />
                {selection
                  ? ui.cancel
                  : saved.length
                    ? sourceText.selectFiles
                    : ui.selectBooks}
              </Button>
            )}
            {!selection && !folder && (
              <Button
                className="flat manageSources"
                onClick={() => setManager('list')}
              >
                <Options20Regular />
                {sourceText.manage}
              </Button>
            )}
            {selection && (
              <>
                <Button
                  className="flat"
                  disabled={!local.length}
                  onClick={() => setSelection(local.map(book => book.id))}
                >
                  {ui.selectAll}
                </Button>
                <Button
                  disabled={!selected.length}
                  onClick={() =>
                    run(async () => {
                      const result = await post<{path: string}>(
                        'books/export',
                        {
                          ids: selected,
                        },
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
                  disabled={!selected.length}
                  onClick={() => setConfirm(true)}
                >
                  {ui.deleteAction} ({selected.length})
                </Button>
              </>
            )}
            <div className="grow" />
            <div className="viewSwitch">
              <Icon
                label={ui.grid}
                active={!list}
                onClick={() => run(() => props.patch({noteLayout: 'MASONRY'}))}
              >
                <Grid20Regular />
              </Icon>
              <Icon
                label={ui.list}
                active={list}
                onClick={() => run(() => props.patch({noteLayout: 'LIST'}))}
              >
                <TextBulletListLtr20Regular />
              </Icon>
            </div>
          </div>
        )}
      {confirm && selection && (
        <Confirmation
          title={ui.deleteAction}
          message={format(ui.deleteBooks, selected.length) + '?'}
          close={() => setConfirm(false)}
          accept={() => run(removeSelected)}
        />
      )}
      {!selection && !folder && (
        <Online
          onRead={readRemote}
          query={props.query}
          submit={props.submit}
          manage={() => setManager('list')}
          savedBooks={saved}
          hasManageButton={
            !!(
              shelf?.books.length ||
              shelf?.folders.length ||
              rules.length ||
              saved.length
            )
          }
          refresh={() =>
            savedShelf()
              .then(setSaved)
              .catch(() => notify(sourceText.storage))
          }
        />
      )}
      {onlineBook && (
        <BookPanel
          onRead={readRemote}
          hits={[onlineBook.hit]}
          sources={rules}
          savedBooks={[onlineBook]}
          close={() => setOnlineBook(undefined)}
        />
      )}
      {!shelf && shelfError ? (
        <Empty>
          {shelfError}
          <Button onClick={reload}>{sourceText.retry}</Button>
        </Empty>
      ) : !shelf ? (
        <BookLoading />
      ) : !entries.length ? (
        <div className="libraryEmpty">
          <Empty>
            {filter ? <Search20Regular /> : <BookOpen20Regular />}
            {filter
              ? sourceText.noBooks
              : folder
                ? ui.emptyFolder
                : ui.bookHint}
            {filter && (
              <Button className="clearSearch" onClick={props.clearSearch}>
                {ui.clearSearch}
              </Button>
            )}
          </Empty>
        </div>
      ) : (
        <BookShelf
          coverStyle={props.settings.coverStyle}
          items={entries}
          list={list}
          sort={folder ? folderSort : sort}
          setSort={folder ? setFolderSort : setSort}
        />
      )}
    </motion.div>
  );
}
function ReaderActions({
  fullScreen,
  toggle,
  layoutOpen,
  open,
}: {
  fullScreen: boolean;
  toggle: () => void;
  layoutOpen: boolean;
  open: () => void;
}) {
  const ui = useStrings();
  return (
    <>
      <Icon
        label={ui.reader}
        controls="reader-layout"
        active={layoutOpen}
        onClick={open}
      >
        <Options20Regular />
      </Icon>
      <Icon
        label={fullScreen ? ui.exitReading : ui.fullReading}
        onClick={toggle}
      >
        {fullScreen ? (
          <FullScreenMinimize20Regular />
        ) : (
          <FullScreenMaximize20Regular />
        )}
      </Icon>
    </>
  );
}
function PdfReader({
  book,
  defaults,
  notify,
  close,
}: {
  book: Book;
  defaults: Settings;
  notify: Feedback['notify'];
  close: () => void;
}) {
  const ui = useStrings();
  const reduced = useReducedMotion();
  const {settings, update, custom} = useBookSettings(book.id, defaults);
  const [layoutOpen, open] = useState(false);
  const [fullScreen, setFullScreen] = useState(false);
  const windowMode = useWindowFullScreen(setFullScreen, reduced, notify);
  useExitFullScreen(windowMode);

  useEffect(() => {
    function onKey(e: KeyboardEvent) {
      if (e.key === 'Escape' && layoutOpen) {
        open(false);
        return;
      }
      if (e.key === 'F11' || (e.key === 'Escape' && windowMode.active())) {
        e.preventDefault();
        if (!e.repeat) void windowMode.toggle();
      }
    }
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  });
  const file = base + 'books/pdf' + byId(book.id);
  return (
    <motion.div
      className="reader pdfReader"
      data-fullscreen={fullScreen}
      initial={reduced ? false : {opacity: 0}}
      animate={{opacity: 1}}
      transition={{duration: reduced ? 0 : 0.18}}
    >
      <div className="readerTop">
        <div className="row">
          <Icon label={ui.backLibrary} onClick={close}>
            <ArrowLeft20Regular />
          </Icon>
          <h2 className="ellipsis" title={book.displayName}>
            {book.displayName}
          </h2>
          <span className="grow" />
          <ReaderActions
            fullScreen={fullScreen}
            toggle={windowMode.toggle}
            layoutOpen={layoutOpen}
            open={() => open(!layoutOpen)}
          />
        </div>
        <LayoutPanel
          id="reader-layout"
          open={layoutOpen}
          close={() => open(false)}
        >
          <ReadingOptions pdf settings={settings} update={update} />
          {custom && (
            <Button onClick={() => update()}>{ui.readerInherit}</Button>
          )}
        </LayoutPanel>
      </div>
      <PdfPages
        file={file}
        id={book.id}
        settings={settings}
        title={book.displayName}
        blocked={layoutOpen}
        loading={<BookLoading />}
        fallback={<iframe title={book.displayName} src={file} />}
      />
    </motion.div>
  );
}
function Reader({
  data,
  settings: defaults,
  patch,
  notify,
  close,
  run,
}: Feedback & Config & {data: OpenBook; close: () => void}) {
  const ui = useStrings();
  const {settings, update, custom} = useBookSettings(data.book.id, defaults);
  const [index, setIndex] = useState(data.chapter);
  const [chapter, set] = useState<{index: number; html: string}>();
  const [positioned, setPositioned] = useState<typeof chapter>();
  const contents = useMemo(() => {
    const byChapter = new Map<number, number[]>();
    data.toc.forEach(({chapter}, position) => {
      const positions = byChapter.get(chapter);
      if (positions) positions.push(position);
      else byChapter.set(chapter, [position]);
    });
    return byChapter;
  }, [data.toc]);
  const chapterEntries = contents.get(index);
  const ready = chapter?.index === index && positioned === chapter;
  const content = useMemo(
    () => ({__html: chapter?.index === index ? chapter.html : ''}),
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
  const [term, setTerm] = useState('');
  const [selection, setSelection] = useState<{left: number; top: number}>();
  const [lookup, setLookup] = useState<Lookup>();
  const [direction, setDirection] = useState('en-zh');
  const [manage, setManage] = useState(false);
  const reduced = useReducedMotion();
  const windowMode = useWindowFullScreen(setFullScreen, reduced, notify);
  useExitFullScreen(windowMode);

  useLayoutEffect(() => {
    setChrome(!fullScreen);
    setLayoutOpen(false);
    setSelection(undefined);
    viewport.current?.focus({preventScroll: true});
  }, [fullScreen]);
  const lookupRequest = useRef(0);
  function define(word: string, kind: string) {
    const request = ++lookupRequest.current;
    setSelection(undefined);
    setDirection(kind);
    run(async () => {
      const result = await post<Lookup>('dictionaries/lookup', {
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
  const paged = mode === 'paged';
  const vertical = settings.readerVertical;
  const horizontal = mode !== 'scroll-v';
  const sign = vertical ? -1 : 1;
  const swipe = useRef<{
    x: number;
    y: number;
    first: boolean;
    last: boolean;
  } | null>(null);
  const lastBoundary = useRef(0);
  const image =
    settings.readerTheme === 'default' && settings.noteBackground !== 'none'
      ? fileUrl(settings.noteBackground)
      : '';
  useHorizontalWheel(viewport, !paged && horizontal ? sign : 0);
  const {id} = data.book;
  const remote = data.online;
  const sourceText = useText();
  const [failed, setFailed] = useState('');
  const [retry, tryAgain] = useState(0);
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
    if (remote) {
      try {
        localStorage.setItem(
          'reading:' + bookKey(remote.book),
          String(pos.chapter),
        );
      } catch {
        notify(sourceText.storage);
      }
      return queue.current;
    }
    queue.current = queue.current
      .then(async () => {
        await api('books/progress' + byId(id), 'PUT', pos);
        committed?.();
      })
      .catch(e => notify(e.message));
    return queue.current;
  }
  useEffect(() => {
    let live = true;
    setFailed('');
    if (remote) {
      const chapters = onlineChapters(remote.book, remote.source);
      chapters
        .readChapter(index, settings.readerCornerQuotes)
        .then(({html}) => {
          if (live) {
            set({index, html});
            void save();
          }
        })
        .catch(error => {
          if (live) setFailed(explain(error, sourceText));
        });
      return () => {
        live = false;
        chapters.dispose();
      };
    }
    api<{html: string}>(
      'books/chapter' +
        query({
          id,
          index: String(index),
          cornerQuotes: String(settings.readerCornerQuotes),
        }),
    )
      .then(r => {
        if (live)
          set({
            index,
            html: sanitize(r.html, src => {
              const token = src.match(/\/reader\/raw\/([\w-]+)/)?.[1];
              if (!token) return '';
              const key = new TextDecoder().decode(
                Uint8Array.from(
                  atob(token.replaceAll('-', '+').replaceAll('_', '/')),
                  c => c.charCodeAt(0),
                ),
              );
              return base + 'books/resource' + query({id, key});
            }),
          });
      })
      .catch(e => {
        if (live) setFailed(e.message);
      });
    return () => {
      live = false;
    };
  }, [index, id, settings.readerCornerQuotes, remote, retry]);
  function readingPosition(view: HTMLElement) {
    const {fraction, anchor} = progress.current;
    return measurePosition(view, mode, vertical, fraction, anchor);
  }
  function seek(show: boolean, smooth = false) {
    const view = viewport.current;
    if (!view) return;
    const position = readingPosition(view);
    if (!progress.current.anchor || show) {
      progress.current = {...progress.current, anchor: position.anchor};
    }
    hint.current?.(position, show);
    restored.current = position.target;
    const offset = horizontal ? Math.abs(view.scrollLeft) : view.scrollTop;
    if (!smooth && Math.abs(offset - position.target) < 1) return;
    view.scrollTo({
      left: horizontal ? sign * restored.current : 0,
      top: horizontal ? 0 : restored.current,
      behavior: smooth && !reduced ? 'smooth' : 'instant',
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
    let active = data.toc.length ? (chapterEntries?.[0] ?? -1) : index;
    if (view && chapter?.index === index) {
      const distance = horizontal
        ? view.scrollWidth - view.clientWidth
        : view.scrollHeight - view.clientHeight;
      const offset = horizontal ? Math.abs(view.scrollLeft) : view.scrollTop;
      let nearest = -1;
      chapterEntries?.forEach(entryIndex => {
        const entry = data.toc[entryIndex];
        if (!entry.anchor) return;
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
      view.addEventListener('load', restore, true);
      document.fonts.addEventListener('loadingdone', restore);
    }
    const illustration = fitSingleImage(view);
    const resuming =
      !ready &&
      (illustration || progress.current.fraction > 0 || anchor.current);
    const assets: Promise<unknown>[] = [];
    if (resuming) {
      for (const image of view.querySelectorAll('img')) {
        if (image.complete && !illustration) continue;
        image.loading = 'eager';
        assets.push(image.decode());
      }
      if (document.fonts.status === 'loading')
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
      view.removeEventListener('load', restore, true);
      document.fonts.removeEventListener('loadingdone', restore);
    };
  }, [chapter, index, settings]);
  useEffect(() => {
    let seconds = 0;
    function flush() {
      if (seconds) {
        record(settings, 'r', id, data.metadata.title, seconds);
        seconds = 0;
      }
    }
    const interval = setInterval(() => {
      if (
        document.visibilityState === 'visible' &&
        document.hasFocus() &&
        ++seconds >= 30
      )
        flush();
    }, 1000);
    const hide = () => {
      save();
      flush();
    };
    window.addEventListener('pagehide', hide);
    return () => {
      clearInterval(interval);
      clearTimeout(timer.current);
      window.removeEventListener('pagehide', hide);
      if (timer.current) save();
      flush();
    };
  }, [id]);
  function go(chapter: number, fraction = 0) {
    if (chapter < 0 || chapter >= data.chapterCount || chapter === index)
      return;
    setSelection(undefined);
    progress.current = {chapter, fraction};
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
    progress.current = {chapter, fraction};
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
    progress.current = {chapter: index, fraction};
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
        behavior: reduced ? 'instant' : 'smooth',
      });
    }
  }
  useEffect(() => {
    function key(event: KeyboardEvent) {
      if (
        manage ||
        event.defaultPrevented ||
        event.altKey ||
        document.querySelector(
          '[role="combobox"][aria-expanded="true"],dialog[open]',
        ) ||
        (event.target as HTMLElement).closest('input,textarea')
      )
        return;
      if (event.ctrlKey || event.metaKey) {
        if (
          event.key.toLowerCase() === 'a' &&
          viewport.current?.contains(document.activeElement)
        ) {
          event.preventDefault();
          selectChapter();
        }
        return;
      }
      if (
        event.key === 'F11' ||
        (event.key === 'Escape' &&
          (fullScreen || windowMode.active() || layoutOpen || selection))
      ) {
        event.preventDefault();
        if (event.repeat) return;
        if (event.key === 'Escape' && selection) {
          window.getSelection()?.removeAllRanges();
          setSelection(undefined);
        } else if (event.key === 'Escape' && layoutOpen) setLayoutOpen(false);
        else void windowMode.toggle();
        return;
      }
      if ((event.target as HTMLElement).closest('[role="combobox"]')) return;
      if (event.key === 'Tab' && !chrome) setChrome(true);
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
    window.addEventListener('keydown', key);
    return () => window.removeEventListener('keydown', key);
  });
  return (
    <>
      <motion.div
        inert={manage}
        className="reader"
        data-fullscreen={fullScreen}
        data-chrome={chrome}
        onPointerMove={event => {
          if (event.pointerType !== 'mouse' || event.buttons || chrome) return;
          const rect = event.currentTarget.getBoundingClientRect();
          if (event.clientY - rect.top < 16 || rect.bottom - event.clientY < 16)
            setChrome(true);
        }}
        initial={reduced ? false : {opacity: 0}}
        animate={{opacity: 1}}
        transition={{duration: reduced ? 0 : 0.18, ease: 'easeOut'}}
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
              {(chapterEntries && data.toc[chapterEntries[0]].title) ||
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
            <ReaderActions
              fullScreen={fullScreen}
              toggle={windowMode.toggle}
              layoutOpen={layoutOpen}
              open={() => {
                setLayoutOpen(!layoutOpen);
                setSelection(undefined);
              }}
            />
          </div>
          <LayoutPanel
            id="reader-layout"
            open={layoutOpen}
            close={() => setLayoutOpen(false)}
          >
            <ReadingOptions settings={settings} update={update} />
            {custom && (
              <Button onClick={() => update()}>{ui.readerInherit}</Button>
            )}
            <ReaderFont
              value={settings.readerFont}
              change={readerFont => patch({readerFont})}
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
            jump={entry => jump(entry.chapter, entry.anchor)}
            close={() => setContentsIndex(undefined)}
          />
        )}
        <div
          className="readerPaper panel"
          data-paper={settings.readerTheme}
          data-ink={image ? settings.noteBackgroundInk : 'auto'}
          style={{
            padding: settings.readerMargin,
            backgroundImage: image ? `url("${image}")` : undefined,
          }}
        >
          {failed ? (
            <div className="readerLoading">
              {failed}{' '}
              <Button onClick={() => tryAgain(v => v + 1)}>
                {sourceText.retry}
              </Button>
            </div>
          ) : (
            !ready && <BookLoading />
          )}
          <div
            ref={viewport}
            key={`${index}:${mode}:${vertical}`}
            data-ready={ready}
            className="prose"
            tabIndex={0}
            onMouseDown={() => setSelection(undefined)}
            onMouseUp={selectWord}
            onKeyUp={selectWord}
            onKeyDown={event => {
              if (event.key === 'Enter')
                (event.target as HTMLElement)
                  .closest('a[role=link]')
                  ?.dispatchEvent(new MouseEvent('click', {bubbles: true}));
            }}
            onTouchStart={event => {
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
            onTouchEnd={event => {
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
            onWheel={event => {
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
                const edge =
                  delta > 0 ? distance - position <= 1 : position <= 1;
                if (edge && now - lastBoundary.current > 350)
                  scrollByPage(Math.sign(delta));
                lastBoundary.current = now;
              }
            }}
            onClick={event => {
              if (!window.getSelection()?.isCollapsed) return;
              const element = event.target as HTMLElement;
              const link = element.closest<HTMLAnchorElement>('a[role=link]');
              if (link) {
                const match = /^(?:\/reader\/chapter\/(\d+))?(?:#(.*))?$/.exec(
                  link.title,
                );
                if (match) jump(match[1] ? Number(match[1]) : index, match[2]);
                return;
              }
              if (element.closest('details,a')) return;
              const rect = event.currentTarget.getBoundingClientRect();
              const fraction = (event.clientX - rect.left) / rect.width;
              if (fraction < 0.3 || fraction > 0.7)
                scrollByPage(fraction < 0.3 ? -sign : sign);
              else {
                setLayoutOpen(false);
                setChrome(!chrome);
              }
            }}
            onScroll={e => {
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
              onMouseDown={event => event.preventDefault()}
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
                    lookupDirection(term, data.metadata.language ?? ''),
                  )
                }
              >
                {ui.lookup}
              </Button>
            </div>
          )}
        </div>
        {lookup && !manage && (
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
                'en-zh': ui.enZh,
                'en-en': ui.enEn,
                'fr-zh': ui.frZh,
                'zh-zh': ui.zhZh,
                'zh-en': ui.zhEn,
                'zh-fr': ui.zhFr,
              }).map(([kind, name]) => (
                <Button
                  key={kind}
                  className={kind === direction ? 'primary' : ''}
                  onClick={() => define(lookup.query || term, kind)}
                >
                  {name}
                </Button>
              ))}
            </div>
            <Definitions result={lookup} />
            {lookup.suggestions?.map(word => (
              <Button key={word} onClick={() => define(word, direction)}>
                {word}
              </Button>
            ))}
            <Button className="flat" onClick={() => setManage(true)}>
              {ui.managePacks}
            </Button>
          </Modal>
        )}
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
      {manage && (
        <div className="readerManagement">
          <Dictionary
            run={run}
            notify={notify}
            manageOnly
            close={() => setManage(false)}
            initialKind={direction}
          />
        </div>
      )}
    </>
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
  hits: {info: Pack; entries: {headword: string; definition: string}[]}[];
  suggestions: string[];
};
function Definitions({result}: {result: Lookup}) {
  const ui = useStrings();
  return (
    <div className="definitions">
      {!result.hits.length && <p>{ui.noEntries}</p>}
      {result.hits.map(hit => (
        <div key={hit.info.id}>
          <small>{hit.info.name || ui.dictionary}</small>
          {hit.entries.map((entry, index) => (
            <p key={index}>
              <b>{entry.headword}</b>
              {'\n' + entry.definition}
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
  close,
  initialKind = 'en-zh',
}: Feedback & {
  manageOnly?: boolean;
  close?: () => void;
  initialKind?: string;
}) {
  const ui = useStrings();
  const directions: Record<string, string> = {
    'en-zh': ui.enZh,
    'en-en': ui.enEn,
    'fr-zh': ui.frZh,
    'zh-zh': ui.zhZh,
    'zh-en': ui.zhEn,
    'zh-fr': ui.zhFr,
  };
  const [packs, reload] = useData<Pack[]>('dictionaries', notify);
  const [kind, setKind] = useState(initialKind),
    [term, setTerm] = useState(''),
    [result, setResult] = useState<Lookup>();
  const request = useRef(0);
  const builtin = packs?.filter(p => p.builtin) ?? [];
  const imported = packs?.filter(p => !p.builtin) ?? [];
  function lookup(word: string) {
    const id = ++request.current;
    setTerm(word);
    if (word.trim())
      run(async () => {
        const result = await post<Lookup>('dictionaries/lookup', {
          term: word.trim(),
          kind,
        });
        if (id === request.current) setResult(result);
      });
  }
  function packRow(p: Pack) {
    const direction = directions[p.kind.toLowerCase().replace('_', '-')];
    const title = p.name || direction || ui.dictionary;
    const count = ui.count(p.entryCount, ui.entry, ui.entries);
    return (
      <AssetRow
        key={p.id}
        icon={<BookLetter20Regular aria-hidden />}
        title={title}
        value={
          direction && title !== direction ? `${direction} · ${count}` : count
        }
        remove={
          p.builtin
            ? undefined
            : () =>
                run(async () => {
                  await api('dictionaries/item' + byId(p.id), 'DELETE');
                  setResult(undefined);
                  reload();
                })
        }
      />
    );
  }
  const importer = useFileImport(run);
  function importPack() {
    importer.start({
      multiple: true,
      save: async paths => {
        await post('dictionaries/import', {paths, kind});
        reload();
      },
    });
  }
  function loadBundled() {
    importer.start({
      folder: true,
      save: async ([path]) => {
        await post('dictionaries/bundled', {path});
        reload();
      },
    });
  }
  return (
    <ManagementPage
      className="dictionaryPage"
      mode={manageOnly ? 'packs' : 'dictionary'}
      title={manageOnly ? ui.managePacks : ui.dictionary}
      count={packs?.length || undefined}
      close={close}
      actions={
        <Button
          className="primary"
          title={format(ui.importPack, directions[kind])}
          onClick={importPack}
        >
          <Add20Regular />
          {ui.addPack}
        </Button>
      }
    >
      {importer.form}
      {!manageOnly && (
        <form
          className="row dictionarySearch"
          onSubmit={e => {
            e.preventDefault();
            lookup(term);
          }}
        >
          <div className="src-filter">
            <Search20Regular aria-hidden />
            <input
              type="search"
              aria-label={ui.lookupHint}
              placeholder={ui.lookupHint}
              value={term}
              onChange={e => {
                request.current++;
                setTerm(e.target.value);
                setResult(undefined);
              }}
            />
          </div>
          <Button disabled={!term.trim()}>{ui.lookup}</Button>
        </form>
      )}
      <Selections
        compact
        name={ui.direction}
        items={directions}
        value={kind}
        change={next => {
          request.current++;
          setKind(next);
          setResult(undefined);
        }}
      />
      {result && (
        <div className="lookupResult" aria-live="polite">
          <h2>{result.query}</h2>
          <Definitions result={result} />
          {result.suggestions.map(s => (
            <Button key={s} onClick={() => lookup(s)}>
              {s}
            </Button>
          ))}
        </div>
      )}
      <Group title={ui.builtInPacks}>
        {builtin.map(packRow)}
        <Button className="flat bundled" onClick={loadBundled}>
          <Folder20Regular />
          {ui.bundled}
        </Button>
      </Group>
      {imported.length > 0 && (
        <Group title={ui.importedAssets}>{imported.map(packRow)}</Group>
      )}
    </ManagementPage>
  );
}
type Rank = {key: string; name: string; value: number};
type Report = {
  totals: {
    readSeconds: number;
    booksRead: number;
    docsOpened: number;
    editCount: number;
  };
  rankingRead: Rank[];
  rankingEdit: Rank[];
  activity: {day: string; score: number}[];
};
function dateAgo(n: number) {
  const date = new Date();
  date.setDate(date.getDate() - n);
  return date.toLocaleDateString('sv-SE');
}
export function Stats({
  notify,
  run,
  settings,
  profile,
}: Feedback & {settings: Settings; profile: Profile}) {
  const ui = useStrings();
  const [days, set] = useState(90);
  const [confirming, setConfirming] = useState(false);
  const [report, reload] = useData<Report>(
    'stats' + query({from: dateAgo(days - 1), to: dateAgo(0)}),
    notify,
  );
  const t = report?.totals;
  const numbers = new Intl.NumberFormat(ui.locale);
  const weekday = new Intl.DateTimeFormat(ui.locale, {weekday: 'short'});
  const scores = new Map(report?.activity.map(d => [d.day, d.score]));
  return (
    <>
      <div className="row statsHeading">
        <h1 className="grow">{ui.stats}</h1>
        {profile.avatarPath && (
          <img className="avatar" alt="" src={fileUrl(profile.avatarPath)} />
        )}
        <span className="ellipsis">{profile.nickname}</span>
        <Choice
          aria-label={ui.period}
          value={days}
          onValueChange={next => set(Number(next))}
        >
          {[7, 30, 90, 365].map(n => (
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
                await api('stats', 'DELETE');
                reload();
              });
            }}
          />
        )}
      </div>
      {!settings.statsEnabled && <p>{ui.statsOff}</p>}
      {t && report && (
        <>
          <div className="statsBody">
            <div className="metrics">
              {[ui.minutes, ui.booksRead, ui.opened, ui.saves].map(
                (label, i) => (
                  <HaloCard
                    padding="none"
                    interactive={false}
                    className="panel"
                    key={label}
                  >
                    <small>{label}</small>
                    <p className="metricValue">
                      {numbers.format(
                        [
                          Math.floor(t.readSeconds / 60),
                          t.booksRead,
                          t.docsOpened,
                          t.editCount,
                        ][i],
                      )}
                    </p>
                  </HaloCard>
                ),
              )}
            </div>
            {settings.statsShowHeatmap && (
              <HaloCard padding="none" interactive={false} className="panel">
                <h2>{ui.heatmap}</h2>
                <div className="statsDates">
                  {new Date(dateAgo(days - 1) + 'T00:00:00').toLocaleDateString(
                    ui.locale,
                  )}{' '}
                  –{' '}
                  {new Date(dateAgo(0) + 'T00:00:00').toLocaleDateString(
                    ui.locale,
                  )}
                </div>
                <div className="heat" data-days={days}>
                  {days > 30 &&
                    Array.from({length: 7}, (_, i) => (
                      <span key={i} aria-hidden="true">
                        {weekday.format(
                          new Date(dateAgo(days - i - 1) + 'T00:00:00'),
                        )}
                      </span>
                    ))}
                  {Array.from({length: days}, (_, i) => {
                    const day = dateAgo(days - i - 1),
                      score = scores.get(day) || 0;
                    return (
                      <div
                        key={day}
                        title={
                          new Date(day + 'T00:00:00').toLocaleDateString(
                            ui.locale,
                          ) +
                          ' · ' +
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
            {settings.statsShowRanking && (
              <div className="rankings">
                {[report.rankingRead, report.rankingEdit].map((list, i) => (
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
                        <small>{n + 1}</small>
                        <span className="grow">{r.name}</span>
                        {i
                          ? ui.count(r.value, ui.time, ui.times)
                          : ui.count(r.value, ui.seconds, ui.seconds)}
                      </p>
                    ))}
                  </HaloCard>
                ))}
              </div>
            )}
          </div>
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
  run: Feedback['run'];
}) {
  const ui = useStrings();
  const [draft, setDraft] = useState({
    ...profile,
    nickname: profile.nickname ?? '',
    email: profile.email ?? '',
    github: profile.github ?? '',
  });
  const fields = {nickname: ui.nickname, email: ui.email, github: 'GitHub'};
  return (
    <div className="prefs profilePage">
      <h1>{ui.profile}</h1>
      <HaloCard padding="none" interactive={false} className="panel">
        <form
          onSubmit={event => {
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
                  <Button onClick={() => setDraft({...draft, avatarPath: ''})}>
                    {ui.deleteAction}
                  </Button>
                </>
              )}
              <Button
                onClick={() =>
                  run(async () => {
                    const [path] = await choose(ui, 'jpg jpeg png webp');
                    if (path)
                      setDraft(current => ({...current, avatarPath: path}));
                  })
                }
              >
                {ui.importImage}
              </Button>
            </Setting>
          )}
          {(['nickname', 'email', 'github'] as const).map(field => (
            <Setting key={field} name={fields[field]}>
              <HaloInput
                name={field}
                aria-label={fields[field]}
                placeholder={field === 'nickname' ? ui.localUser : undefined}
                value={draft[field]}
                onChange={event =>
                  setDraft({...draft, [field]: event.target.value})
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

function useExitFullScreen(windowMode: ReturnType<typeof useWindowFullScreen>) {
  useEffect(
    () => () => {
      if (window.desktop && windowMode.active())
        window.desktop.setFullScreen(false);
      else if (document.fullscreenElement) void document.exitFullscreen();
    },
    [],
  );
}
