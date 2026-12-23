import {Online} from '../sources/Online';
import {useText} from '../sources/platform';
/**
 * 書櫃畫面（`#/library`）。
 *
 *
 * 三個容易做錯的地方，這裡刻意寫清楚：
 * 1. 瀑布流用 JS 分桶（`column-count` 會把 Tab 順序弄成由上而下再換欄）。
 * 2. 右側的圓形動作間距 16px；8px 會讓 48px 的觸控目標互相吃掉。
 * 3. 選取只換背景色、不加邊框——邊框在瀑布流裡是一格一格的噪音。
 *
 * 書架（shelf）這一層對應 Android `BookLibrary` 的資料夾：
 * 「全部圖書」＝整份書目，「本機書庫」＝沒被任何資料夾收進來的書，
 * 其餘每一個標籤就是一個登記過的資料夾。移除資料夾只解除登記，書留著。
 */
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useApp} from '../state/app';
import {navigate, useRoute} from '../shell';
import {cardRadius, type NoteSort} from '../settings/model';
import {
  noteGridColumns,
  SideBarWidth,
  useExpandedSideBar,
} from '../theme/tokens';
import {
  BottomSheet,
  Button,
  Dialog,
  EmptyState,
  Fab,
  IconButton,
  Pressable,
  RadioRow,
  useSnackbar,
} from '../ui/components';
import {Icon} from '../ui/Icon';
import {
  BookError,
  readCover,
  formatSize,
  loadShelf,
  removeBook,
  importBook,
  type BookErrorCode,
  type ShelfBook,
} from '../data/books';
import {
  folderBookCounts,
  folderPermission,
  importFolder,
  listFolders,
  removeFolder,
  scanFolder,
  type FolderImport,
  type FolderPermission,
  type ShelfFolder,
} from '../data/library-folders';
import './library.css';

type SortKey = 'recent' | 'title' | 'added';

/** 字串表的型別。`AppState` 沒有匯出，從 hook 的簽章取比較不會多一份真相。 */
type AppStringsAlias = ReturnType<typeof useApp>['strings'];

/** 書架選取。空字串＝本機書庫（沒有來源資料夾的書）。 */
const SHELF_ALL = '*';
const SHELF_LOCAL = '';

const LONG_PRESS_MS = 500;

export function LibraryScreen() {
  // 提示條由外殼的 `AppShell` 統一提供。
  return <LibraryBody />;
}

/**
 * 錯誤碼 → 一句話。
 *
 * 資料層（`books.ts`）拿不到 `useApp()`，所以它只帶 `code`；四語翻譯在這裡接。
 * 刻意不對應 `bookErrDrm`／`bookErrChapterMissing` 之類的鍵：PWA 沒有 DRM 偵測、
 * 章節錯誤也只會發生在開書之後（由閱讀器自己顯示），硬對應等於謊報。
 */
function bookErrorMessage(code: BookErrorCode, s: AppStringsAlias): string {
  switch (code) {
    case 'unknownFormat':
      return s.bookErrUnknownFormat;
    case 'invalidPath':
      return s.bookErrInvalidPath;
    case 'fileNotFound':
      return s.bookErrFileNotFound;
    case 'fileUnreadable':
      return s.bookErrFileUnreadable;
    case 'fileEmpty':
      return s.bookErrFileEmpty;
    case 'fileTooSmall':
      return s.bookErrFileTooSmall;
    case 'notEpub':
      return s.bookErrNotEpub;
    case 'notMobi':
      return s.bookErrNotMobi;
    case 'notFb2':
      return s.bookErrNotFb2;
    case 'epubRootfile':
      return s.bookErrEpubRootfile;
    case 'epubPackage':
      return s.bookErrEpubPackage;
    case 'noContent':
      return s.bookErrNoContent;
    case 'corrupt':
      return s.bookErrCorrupt;
    case 'compression':
      return s.bookErrCompression;
    case 'parse':
      return s.bookErrParse;
    case 'open':
      return s.bookErrOpen;
    // 這兩個碼只在開書之後才會出現，匯入／掃描階段對不到；收尾用最籠統的一句。
    case 'chapterMissing':
    case 'chapterUnreadable':
    default:
      return s.bookErrOpen;
  }
}

/** 取任何例外的一句話：`BookError` 用碼翻譯，其餘退回書櫃自己的籠統句子。 */
function errorText(error: unknown, s: AppStringsAlias): string {
  if (error instanceof BookError) return bookErrorMessage(error.code, s);
  return s.libraryImportFailed;
}

function setShelf(id: string) {
  navigate(
    id === SHELF_ALL
      ? '/library'
      : id === SHELF_LOCAL
        ? '/library/local'
        : `/library/folder/${id}`,
  );
}

function LibraryBody() {
  const sourceText = useText();
  const [submit, setSubmit] = useState(0);
  const {settings, strings: s, updateSettings} = useApp();
  const snackbar = useSnackbar();
  const [books, setBooks] = useState<ShelfBook[]>(() => loadShelf());
  const [folders, setFolders] = useState<ShelfFolder[]>(() => listFolders());
  const [counts, setCounts] = useState<Record<string, number>>(() =>
    folderBookCounts(),
  );
  /**
   * 每個資料夾的授權狀態。
   *
   * 由 `folderPermission()` 只查不問地填（`queryPermission` 不會跳權限對話框），
   * 所以可以在渲染路徑上安全地做；真正的 `requestPermission` 一律留在使用者手勢裡。
   */
  const [permissions, setPermissions] = useState<
    Record<string, FolderPermission>
  >({});
  /** `SHELF_ALL`／`SHELF_LOCAL`／資料夾 id。 */
  const shelf = useRoute().shelf ?? SHELF_ALL;
  const activeFolder = folders.find(f => f.id === shelf);
  const folderNames = useMemo(
    () => new Map(folders.map(f => [f.id, f.name])),
    [folders],
  );
  const [query, setQuery] = useState('');
  const [width, setWidth] = useState(() => window.innerWidth);
  const [height, setHeight] = useState(() => window.innerHeight);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [sortOpen, setSortOpen] = useState(false);
  const [manageOpen, setManageOpen] = useState(
    location.hash === '#/library/folders',
  );
  useEffect(() => {
    const openSort = () => setSortOpen(true);
    window.addEventListener('docbox:library-sort', openSort);
    return () => window.removeEventListener('docbox:library-sort', openSort);
  }, []);
  /** 等待確認移除的資料夾（照 Android 的 AlertDialog 流程）。 */
  const [pendingRemove, setPendingRemove] = useState<ShelfFolder | null>(null);
  const [sort, setSort] = useState<SortKey>(activeFolder ? 'title' : 'recent');
  const [selected, setSelected] = useState<Set<string>>(() => new Set());
  const [fabOpen, setFabOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const fileInputRef = useRef<HTMLInputElement>(null);

  const expanded = useExpandedSideBar(width, height);

  /**
   * 書櫃是事件驅動的：匯入／刪除／資料夾變動都會發事件，
   * 別的地方（例如首頁匯入 PDF）改到書櫃也同步。
   */
  useEffect(() => {
    const sync = () => {
      setBooks(loadShelf());
      setFolders(listFolders());
      setCounts(folderBookCounts());
    };
    sync();
    window.addEventListener('docbox:books-changed', sync);
    window.addEventListener('docbox:folders-changed', sync);
    return () => {
      window.removeEventListener('docbox:books-changed', sync);
      window.removeEventListener('docbox:folders-changed', sync);
    };
  }, []);

  // 授權狀態要重讀：使用者可能在別的頁面撤銷了權限，也可能是重開瀏覽器之後。
  useEffect(() => {
    let alive = true;
    void (async () => {
      const next: Record<string, FolderPermission> = {};
      for (const folder of folders)
        next[folder.id] = await folderPermission(folder.id);
      if (alive) setPermissions(next);
    })();
    return () => {
      alive = false;
    };
  }, [folders]);

  // 資料夾被移除後，書架停在一個不存在的 id 上會變成永遠空的畫面。
  useEffect(() => {
    if (shelf === SHELF_ALL || shelf === SHELF_LOCAL) return;
    if (!folders.some(folder => folder.id === shelf)) setShelf(SHELF_ALL);
  }, [folders, shelf]);

  useEffect(() => {
    const onResize = () => {
      setWidth(window.innerWidth);
      setHeight(window.innerHeight);
    };
    window.addEventListener('resize', onResize);
    return () => window.removeEventListener('resize', onResize);
  }, []);

  const sortBooks = useCallback(
    (list: ShelfBook[]): ShelfBook[] => {
      const copy = [...list];
      if (sort === 'title') {
        const byTitle = new Intl.Collator(undefined, {numeric: true});
        copy.sort((a, b) => byTitle.compare(a.title, b.title));
      } else if (sort === 'added') copy.sort((a, b) => b.addedAt - a.addedAt);
      else
        copy.sort(
          (a, b) =>
            (b.lastOpenedAt || b.addedAt) - (a.lastOpenedAt || a.addedAt),
        );
      return copy;
    },
    [sort],
  );

  /** 目前書架上的書。本機書庫＝沒有來源資料夾的那些（含直接匯入的單本書）。 */
  const shelfBooks = useMemo(() => {
    if (shelf === SHELF_ALL)
      return query.trim()
        ? books
        : books.filter(b => !folderNames.has(b.folderId));
    if (shelf === SHELF_LOCAL) return books.filter(b => !b.folderId);
    return books.filter(b => b.folderId === shelf);
  }, [books, shelf, query, folderNames]);

  const visible = useMemo(() => {
    const needle = query.trim().toLowerCase();
    const filtered = needle
      ? shelfBooks.filter(
          b =>
            b.title.toLowerCase().includes(needle) ||
            b.author.toLowerCase().includes(needle) ||
            b.fileName.toLowerCase().includes(needle) ||
            (shelf === SHELF_ALL &&
              folderNames.get(b.folderId)?.toLowerCase().includes(needle)),
        )
      : shelfBooks;
    return sortBooks(filtered);
  }, [shelfBooks, query, sortBooks, shelf, folderNames]);

  /** 書架列：全部 → 本機 → 每個登記過的資料夾。標籤順序跟 Android 的抽屜一致。 */
  const shelves = useMemo(
    () =>
      [
        {id: SHELF_ALL, label: s.libraryAllBooks, count: books.length},
        {
          id: SHELF_LOCAL,
          label: s.libraryLocalShelf,
          count: books.filter(b => !b.folderId).length,
        },
        ...folders.map(folder => ({
          id: folder.id,
          // 名稱可能是空的（舊資料、或系統不給名字），介面才決定要顯示什麼。
          label: folder.name || s.libraryFolderFallback,
          count: counts[folder.id] ?? 0,
        })),
      ] as const,
    [
      books,
      counts,
      folders,
      s.libraryAllBooks,
      s.libraryFolderFallback,
      s.libraryLocalShelf,
    ],
  );

  // 側欄展開時畫面右邊只剩 1280-256，欄數要用「內容寬」算，
  // 不然大螢幕會排出比設計更窄的卡片。
  const contentWidth = width - 24 - (expanded ? SideBarWidth : 0);
  const columns = noteGridColumns(settings.noteLayout, contentWidth);
  const radius = cardRadius(settings.cardShape);
  const selectionMode = selected.size > 0;

  const toggleSelect = useCallback((id: string) => {
    setSelected(prev => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }, []);

  const openBookAt = useCallback(
    (book: ShelfBook) => {
      if (selectionMode) toggleSelect(book.id);
      else navigate(`/reader/${book.id}`);
    },
    [selectionMode, toggleSelect],
  );

  const handleImport = useCallback(
    async (files: FileList | null) => {
      if (!files || files.length === 0) return;
      setBusy(true);
      let ok = 0;
      let firstError: unknown = null;
      for (const file of Array.from(files)) {
        try {
          // 從某個書架匯入時，新書就收進那個資料夾；在「全部圖書」則算本機。
          await importBook(
            file,
            shelf === SHELF_ALL || shelf === SHELF_LOCAL ? '' : shelf,
            // 檔名取不出書名時（`.epub` 這種殘檔）用翻譯過的「未命名.epub」。
            s.libraryUntitledBook,
          );
          ok += 1;
        } catch (error) {
          // 第一個失敗的原因比「3 本失敗」有用得多，所以留著它顯示。
          if (!firstError) firstError = error;
        }
      }
      setBusy(false);
      setBooks(loadShelf());
      setCounts(folderBookCounts());
      if (ok > 0) snackbar(s.librarySyncAdded(ok));
      else
        snackbar(firstError ? errorText(firstError, s) : s.libraryImportFailed);
    },
    [s, snackbar, shelf],
  );

  /**
   * 匯入一個資料夾。
   *
   * 這一段對應 Android 的 `pickFolder` ＋ `library.addFolder`：選完立刻掃一遍，
   * 掃到幾本就說幾本；授權被拒絕時說「資料夾授權失效，請重新新增」，
   * 而不是留一個看起來像成功的空書架。
   */
  const handleImportFolder = useCallback(async () => {
    setFabOpen(false);
    setBusy(true);
    try {
      const result: FolderImport | null = await importFolder(
        s.libraryUntitledBook,
      );
      if (!result) return; // 使用者取消：不是錯誤，不跳提示。
      setFolders(listFolders());
      setBooks(loadShelf());
      setCounts(folderBookCounts());
      setQuery('');
      setManageOpen(false);
      setShelf(SHELF_ALL);
      if (result.tally.added > 0)
        snackbar(s.librarySyncAdded(result.tally.added));
      else if (result.tally.firstError)
        snackbar(errorText(result.tally.firstError, s));
      else snackbar(s.libraryScanNothing);
    } catch (error) {
      snackbar(
        error instanceof Error && error.name === 'FolderError'
          ? s.libraryFolderDenied
          : s.libraryImportFailed,
      );
    } finally {
      setBusy(false);
    }
  }, [s, snackbar]);

  /** 重掃單一資料夾。授權過期時明說「請重新新增」，那是使用者唯一修得動的動作。 */
  const handleScanFolder = useCallback(
    async (folder: ShelfFolder) => {
      setBusy(true);
      try {
        const tally = await scanFolder(folder.id, s.libraryUntitledBook);
        setBooks(loadShelf());
        setCounts(folderBookCounts());
        if (tally.added > 0) snackbar(s.librarySyncAdded(tally.added));
        else if (tally.firstError) snackbar(errorText(tally.firstError, s));
        else snackbar(s.libraryScanNothing);
      } catch (error) {
        // FolderError 的兩種情況都是「重新新增資料夾」才修得好。
        snackbar(
          error instanceof Error && error.name === 'FolderError'
            ? s.libraryFolderDenied
            : s.libraryScanFailed,
        );
      } finally {
        setBusy(false);
      }
    },
    [s, snackbar],
  );

  /** 確認移除：只解除登記，書回到本機書庫（`libraryRemoveFolderHint` 講的就是這件事）。 */
  const confirmRemoveFolder = useCallback(async () => {
    const folder = pendingRemove;
    setPendingRemove(null);
    if (!folder) return;
    try {
      await removeFolder(folder.id);
      setFolders(listFolders());
      setBooks(loadShelf());
      setCounts(folderBookCounts());
      if (shelf === folder.id) setShelf(SHELF_ALL);
    } catch {
      snackbar(s.libraryImportFailed);
    }
  }, [pendingRemove, s, snackbar, shelf]);

  const deleteSelected = useCallback(async () => {
    const ids = [...selected];
    if (ids.length === 0) return;
    setSelected(new Set());
    for (const id of ids) await removeBook(id);
    setBooks(loadShelf());
  }, [selected]);

  const shareSelected = useCallback(async () => {
    const picked = books.filter(b => selected.has(b.id));
    if (picked.length === 0) return;
    const text = picked
      .map(b => (b.author ? `${b.title} — ${b.author}` : b.title))
      .join('\n');
    // 書的位元組在 IndexedDB 裡，Web Share 只能帶檔案；這裡只分享書單，
    // 分享整本書得先解出 Blob 再包 File，書大時會讓分享面板卡住。
    if (navigator.share) {
      try {
        await navigator.share({title: s.appName, text});
        return;
      } catch {
        // 使用者取消分享不是錯誤，但也不能假裝成功，往下走複製。
      }
    }
    try {
      await navigator.clipboard.writeText(text);
      snackbar(s.share);
    } catch {
      snackbar(s.libraryImportFailed);
    }
  }, [books, selected, s, snackbar]);

  const sortLabels: Record<SortKey, string> = {
    recent: s.sortRecent,
    title: s.sortByTitle,
    added: s.sortByAdded,
  };

  const cards = [
    ...(shelf === SHELF_ALL && !selectionMode
      ? folders
          .filter(f =>
            f.name.toLowerCase().includes(query.trim().toLowerCase()),
          )
          .map(folder => (
            <Pressable
              key={folder.id}
              type="button"
              className={`book-card series-card ${settings.noteLayout === 'list' ? 'list' : ''}`}
              style={{borderRadius: radius}}
              onClick={() => setShelf(folder.id)}
            >
              <Icon name="folder" size={32} />
              <span className="t-title-large book-card-title">
                {folder.name || s.libraryFolderFallback}
              </span>
              <span className="t-body-small book-card-meta">
                {s.libraryFolderBooks(counts[folder.id] ?? 0)}
              </span>
            </Pressable>
          ))
      : []),
    ...visible.map(book => (
      <BookCard
        key={book.id}
        book={book}
        folderName={
          shelf === SHELF_ALL ? folderNames.get(book.folderId) : undefined
        }
        layout={settings.noteLayout}
        radius={radius}
        selected={selected.has(book.id)}
        selectionMode={selectionMode}
        onOpen={openBookAt}
        onToggle={toggleSelect}
      />
    )),
  ];

  return (
    <div className="library-root">
      {/* 側欄由外殼（`App.List`）統一提供，這裡不再自己畫一份。 */}

      <div
        style={{
          position: 'relative',
          display: 'flex',
          flexDirection: 'column',
          flex: 1,
          minWidth: 0,
          minHeight: 0,
          overflow: 'hidden',
        }}
      >
        {selectionMode ? (
          <div className="library-selection-bar">
            <IconButton
              icon="close"
              label={s.cancel}
              onClick={() => setSelected(new Set())}
            />
            <span className="t-title-medium library-selection-count">
              {s.selectedCount(selected.size)}
            </span>
            {/* 分享在刪除左邊：刪除是不可逆的，讓它離拇指最遠、也離「確認」最近。 */}
            <IconButton
              icon="share"
              label={s.share}
              onClick={() => void shareSelected()}
            />
            <IconButton
              icon="delete"
              label={s.delete}
              onClick={() => void deleteSelected()}
              style={{color: 'var(--md-error)'}}
            />
          </div>
        ) : (
          <header
            className={
              activeFolder ? 'library-topbar in-folder' : 'library-topbar'
            }
          >
            {activeFolder ? (
              <IconButton
                icon="arrow_back"
                label={s.back}
                onClick={() => setShelf(SHELF_ALL)}
              />
            ) : (
              <IconButton
                icon="menu"
                label={s.menu}
                onClick={() => setDrawerOpen(true)}
              />
            )}
            <div className="library-search">
              <input
                type="text"
                value={query}
                onKeyDown={event => {
                  if (
                    event.key === 'Enter' &&
                    !event.nativeEvent.isComposing &&
                    query.trim()
                  )
                    setSubmit(v => v + 1);
                }}
                placeholder={s.bookSearch}
                aria-label={s.bookSearch}
                onChange={event => setQuery(event.target.value)}
                onClick={event => event.stopPropagation()}
              />
              <div className="library-search-actions">
                {query ? (
                  <IconButton
                    icon="close"
                    label={s.clear}
                    onClick={() => setQuery('')}
                  />
                ) : null}
                {!expanded && (
                  <>
                    <IconButton
                      icon={
                        settings.noteLayout === 'masonry' ? 'list' : 'grid_on'
                      }
                      label={s.toggleLayout}
                      onClick={() =>
                        updateSettings({
                          noteLayout:
                            settings.noteLayout === 'masonry'
                              ? 'list'
                              : 'masonry',
                        })
                      }
                    />
                    <IconButton
                      icon="sort"
                      label={s.sort}
                      onClick={() => setSortOpen(true)}
                    />
                  </>
                )}
              </div>
            </div>
            {activeFolder?.persistent && (
              <IconButton
                icon="refresh"
                label={s.libraryScan}
                disabled={busy}
                onClick={() => void handleScanFolder(activeFolder)}
              />
            )}
            {busy ? <div className="library-progress" /> : null}
          </header>
        )}

        {/* 書架列。全部圖書永遠在最前面：使用者隨時有一條「回全部」的路，
            不會因為停在一個空資料夾而以為書都不見了。
            管理鈕釘在右緣（sticky）而不是排在捲動內容的最後——資料夾一多，
            它就捲出畫面，而「新增／移除資料夾」正是使用者最需要找得到的那一顆。 */}
        <div className="library-shelves">
          <div
            className="library-shelf-scroll"
            role="tablist"
            aria-label={s.libraryFolders}
          >
            {shelves.map(item => (
              <button
                key={item.id}
                type="button"
                role="tab"
                aria-selected={shelf === item.id}
                className={`library-shelf-chip ${shelf === item.id ? 'active' : ''}`.trim()}
                onClick={() => setShelf(item.id)}
              >
                <Icon
                  name={item.id === SHELF_ALL ? 'menu_book' : 'folder'}
                  size={16}
                />
                <span className="t-label-large">{item.label}</span>
                <span className="library-shelf-count t-label-small">
                  {item.count}
                </span>
              </button>
            ))}
          </div>
          <button
            type="button"
            className="library-shelf-chip manage"
            onClick={() => setManageOpen(true)}
            aria-label={s.libraryManageFolders}
            title={s.libraryManageFolders}
          >
            <Icon name="tune" size={18} />
            {/* 文字標籤另外掛 class：圖示本身也是 <span>，用 `span` 選取會把圖示一起藏掉。 */}
            <span className="t-label-large library-shelf-manage-label">
              {s.libraryManageFolders}
            </span>
          </button>
        </div>

        <div key={shelf} className="library-scroll" data-shelf={shelf}>
          {!selectionMode && shelf === SHELF_ALL && (
            <Online
              query={query}
              submit={submit}
              showShelf={shelf === SHELF_ALL}
              manage={() => navigate('/settings/sources')}
            />
          )}
          {books.length === 0 && folders.length === 0 ? (
            <div className="library-empty">
              <Icon name="menu_book" size={64} />
              <div className="t-title-medium">{s.libraryEmpty}</div>
              <div className="t-body-medium">{s.libraryImport}</div>
            </div>
          ) : cards.length === 0 ? (
            <div style={{paddingTop: 48}}>
              {/* 只有真的在搜尋時才是「搜不到」；單純切到一個空書架是「這個資料夾
                  還沒收進書」，兩句話不能混用——後者會讓使用者以為搜尋還開著。 */}
              <EmptyState
                text={query.trim() ? s.libraryNoMatch : s.libraryFolderBooks(0)}
              />
            </div>
          ) : settings.noteLayout === 'masonry' ? (
            <Masonry columns={columns}>{cards}</Masonry>
          ) : (
            <div className={`library-list ${columns > 1 ? 'two' : ''}`.trim()}>
              {cards}
            </div>
          )}
        </div>

        <div className="library-fab-dock">
          {/* 旋轉 45° 由 .m3-fab.expanded 負責：共用元件已經實作了這個 M3 慣例，
              這裡不要自己再寫一份 transform，否則兩邊會互相蓋掉。 */}
          <Fab
            expanded={fabOpen}
            onClick={() => setFabOpen(open => !open)}
            label={s.libraryImport}
          />
        </div>

        {fabOpen ? (
          <button
            type="button"
            className="library-scrim"
            aria-label={s.cancel}
            onClick={() => setFabOpen(false)}
          />
        ) : null}

        {fabOpen ? (
          <div className="library-fab-menu">
            <button
              type="button"
              className="fab-entry t-label-large"
              onClick={() => {
                setFabOpen(false);
                navigate('/settings/sources/add');
              }}
            >
              <Icon name="menu_book" size={20} />
              {sourceText.add}
            </button>
            {/* 匯入資料夾現在真的會掃：`showDirectoryPicker` 有就用，沒有就退回
                `<input webkitdirectory>`，兩條路都收得到書，所以不再需要說明文字。 */}
            <button
              type="button"
              className="fab-entry t-label-large"
              onClick={() => void handleImportFolder()}
            >
              <Icon name="folder_open" size={20} />
              {s.libraryImportFolder}
            </button>
            <button
              type="button"
              className="fab-entry t-label-large"
              onClick={() => {
                setFabOpen(false);
                fileInputRef.current?.click();
              }}
            >
              <Icon name="file_upload" size={20} />
              {s.libraryImport}
            </button>
          </div>
        ) : null}
      </div>

      <input
        ref={fileInputRef}
        type="file"
        accept=".pdf,.epub,.mobi,.azw3,.fb2,.txt,.md,.markdown,.zip"
        multiple
        hidden
        onChange={event => {
          void handleImport(event.target.files);
          event.target.value = '';
        }}
      />

      <BottomSheet open={drawerOpen} onClose={() => setDrawerOpen(false)}>
        <div className="library-drawer">
          <div className="library-drawer-head t-title-large">{s.appName}</div>
          <DrawerEntry
            icon="notes"
            label={s.allNotes}
            onClick={() => navigate('/')}
          />
          <DrawerEntry
            icon="menu_book"
            label={s.library}
            active
            onClick={() => setDrawerOpen(false)}
          />
          {settings.statsEnabled ? (
            <DrawerEntry
              icon="insights"
              label={s.stats}
              onClick={() => navigate('/stats')}
            />
          ) : null}
          <DrawerEntry
            icon="settings"
            label={s.settingsTitle}
            onClick={() => navigate('/settings')}
          />
        </div>
      </BottomSheet>

      <BottomSheet
        open={sortOpen}
        onClose={() => setSortOpen(false)}
        title={s.sort}
      >
        <div className="sheet-rows">
          {(Object.keys(sortLabels) as SortKey[]).map(key => (
            <RadioRow
              key={key}
              selected={sort === key}
              label={sortLabels[key]}
              onClick={() => {
                setSort(key);
                setSortOpen(false);
              }}
            />
          ))}
        </div>
      </BottomSheet>

      {/* 資料夾管理。標題用 `libraryManageFolders`——它跟「資料夾」是同一個字，
          所以這一層要靠本數與移除鈕才分得出來，不能只留一個標題。 */}
      <BottomSheet
        open={manageOpen}
        onClose={() =>
          location.hash === '#/library/folders'
            ? history.back()
            : setManageOpen(false)
        }
        title={s.libraryManageFolders}
      >
        <div className="library-folder-list">
          <div className="t-body-medium library-folder-hint">
            {s.libraryFolderHint}
          </div>
          {folders.length === 0 ? (
            <div className="t-body-medium library-folder-empty">
              {s.libraryNoFolderYet}
            </div>
          ) : (
            folders.map(folder => {
              // `missing` 只對「本來就該有控制代碼」的資料夾才叫失效：
              // 用 `<input webkitdirectory>` 建的資料夾天生沒有 handle，
              // 標成失效會讓使用者以為按「重新新增」就能修好，其實修不好。
              const denied =
                permissions[folder.id] === 'denied' ||
                (folder.persistent && permissions[folder.id] === 'missing');
              return (
                <div className="library-folder-row" key={folder.id}>
                  <Icon name="folder_open" size={22} />
                  <div className="library-folder-info">
                    <div className="t-body-large library-folder-name">
                      {folder.name || s.libraryFolderFallback}
                    </div>
                    {/* 授權失效時說「請重新新增」，這比「0 本」有用得多：
                        書還在，是資料夾讀不到了。 */}
                    <div
                      className={`t-body-small ${denied ? 'library-folder-denied' : 'library-folder-count'}`}
                    >
                      {denied
                        ? s.libraryFolderDenied
                        : s.libraryFolderBooks(counts[folder.id] ?? 0)}
                    </div>
                  </div>
                  <IconButton
                    icon="delete"
                    label={s.delete}
                    onClick={() => setPendingRemove(folder)}
                  />
                </div>
              );
            })
          )}
          <div className="library-folder-actions">
            <Button
              variant="text"
              icon="add"
              onClick={() => void handleImportFolder()}
            >
              {s.libraryImportFolder}
            </Button>
            {/* 沒有目錄控制代碼的資料夾（webkitdirectory 建的）重掃不了，
                給一個變灰的入口而不是按了沒反應。 */}
            {folders.some(folder => folder.persistent) ? (
              <Button
                variant="text"
                icon="refresh"
                disabled={busy}
                onClick={() => {
                  const targets = folders.filter(folder => folder.persistent);
                  void (async () => {
                    for (const folder of targets)
                      await handleScanFolder(folder);
                  })();
                }}
              >
                {s.libraryScan}
              </Button>
            ) : null}
          </div>
        </div>
      </BottomSheet>

      {/* 移除確認走 Dialog 而不是直接刪：這一步會讓書失去來源分類，
          誤按一次就得多匯入一次資料夾才找得回來。 */}
      <Dialog
        open={pendingRemove !== null}
        onClose={() => setPendingRemove(null)}
        title={pendingRemove?.name || s.libraryFolderFallback}
        actions={
          <>
            <Button variant="text" onClick={() => setPendingRemove(null)}>
              {s.cancel}
            </Button>
            <Button
              variant="text"
              onClick={() => void confirmRemoveFolder()}
              style={{color: 'var(--md-error)'}}
            >
              {s.delete}
            </Button>
          </>
        }
      >
        <div className="t-body-medium">{s.libraryRemoveFolderHint}</div>
      </Dialog>
    </div>
  );
}

/** 逐張輪流丟進各欄：卡片高度相近，輪流擺就是最短欄，而且閱讀順序會維持由左而右、再由上而下。 */
function Masonry({
  columns,
  children,
}: {
  columns: number;
  children: React.ReactNode[];
}) {
  const buckets = useMemo(() => {
    const list: React.ReactNode[][] = Array.from(
      {length: Math.max(1, columns)},
      () => [],
    );
    children.forEach((child, index) => {
      // 沒有高度資訊，用索引取模最穩：卡片大致同高，輪流放就是最短欄。
      list[index % list.length]?.push(child);
    });
    return list;
  }, [columns, children]);

  return (
    <div className="library-grid">
      {buckets.map((bucket, index) => (
        <div className="library-column" key={index}>
          {bucket}
        </div>
      ))}
    </div>
  );
}

// 限制同時解碼的 PDF 數量，並在離開資料夾後跳過排隊中的封面。
let pdfQueue = Promise.resolve();
function BookCard({
  book,
  folderName,
  layout,
  radius,
  selected,
  selectionMode,
  onOpen,
  onToggle,
}: {
  book: ShelfBook;
  folderName?: string;
  layout: 'masonry' | 'list';
  radius: number;
  selected: boolean;
  selectionMode: boolean;
  onOpen: (book: ShelfBook) => void;
  onToggle: (id: string) => void;
}) {
  const {
    settings: {coverStyle},
  } = useApp();
  const [cover, setCover] = useState('');
  const enabled = coverStyle !== 'hidden';
  const titleRef = useRef<HTMLSpanElement>(null);
  useEffect(() => {
    if (
      !enabled ||
      !['epub', 'fb2', 'mobi', 'azw3', 'pdf'].includes(book.format)
    )
      return;
    let cancelled = false;
    let url = '';
    const load = async () => {
      if (cancelled) return;
      const blob = await readCover(book).catch(() => undefined);
      if (cancelled || !blob) return;
      url = URL.createObjectURL(blob);
      setCover(url);
    };
    const observer =
      book.format === 'pdf'
        ? new IntersectionObserver(
            entries => {
              if (!entries.some(entry => entry.isIntersecting)) return;
              observer?.disconnect();
              pdfQueue = pdfQueue.then(load, load);
            },
            {rootMargin: '240px'},
          )
        : undefined;
    if (observer && titleRef.current?.parentElement)
      observer.observe(titleRef.current.parentElement);
    else void load();
    return () => {
      cancelled = true;
      observer?.disconnect();
      if (url) URL.revokeObjectURL(url);
    };
  }, [book.id, book.format, book.size, enabled]);
  const timer = useRef(0);
  const longPressed = useRef(false);

  // 長按 500ms 進入選取。長按之後的 click 要吞掉，否則「選取」會馬上被「開啟」蓋掉。
  const start = () => {
    longPressed.current = false;
    timer.current = window.setTimeout(() => {
      longPressed.current = true;
      onToggle(book.id);
    }, LONG_PRESS_MS);
  };
  const cancel = () => {
    if (timer.current) window.clearTimeout(timer.current);
    timer.current = 0;
  };

  return (
    <Pressable
      type="button"
      data-source={'book:' + book.id}
      aria-label={book.title}
      className={`book-card ${book.format === 'pdf' ? 'pdf-card' : ''} cover-${enabled && cover ? coverStyle : 'none'} ${layout === 'list' ? 'list' : ''} ${selected ? 'selected' : ''}`.trim()}
      style={{borderRadius: radius, animationDelay: '0ms'}}
      aria-pressed={selectionMode ? selected : undefined}
      /* Pressable 內部會用 {...handlers} 蓋掉 onPointerDown/Up，只有 capture 階段留得住，
         所以長按計時必須掛在 capture 版事件上，否則永遠不會觸發。 */
      onPointerDownCapture={start}
      onPointerUpCapture={cancel}
      onPointerLeave={cancel}
      onContextMenu={event => event.preventDefault()}
      onClick={() => {
        if (longPressed.current) {
          longPressed.current = false;
          return;
        }
        onOpen(book);
      }}
    >
      {enabled && cover ? (
        <img
          className="book-cover"
          alt=""
          src={cover}
          onError={() => setCover('')}
        />
      ) : (
        <Icon
          name={book.format === 'pdf' ? 'picture_as_pdf' : 'menu_book'}
          size={20}
        />
      )}
      <span ref={titleRef} className="t-title-large book-card-title">
        {book.title}
      </span>
      {folderName && <span className="t-body-small">{folderName}</span>}
      <span className="t-body-small book-card-meta">{`${book.format.toUpperCase()} · ${formatSize(book.size)}`}</span>
    </Pressable>
  );
}

function DrawerEntry({
  icon,
  label,
  active = false,
  onClick,
}: {
  icon: string;
  label: string;
  active?: boolean;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      className={`library-drawer-entry ${active ? 'active' : ''}`.trim()}
      onClick={onClick}
    >
      <Icon name={icon} size={22} />
      <span className="t-label-large">{label}</span>
    </button>
  );
}

export type {SortKey};
export type {NoteSort as LibrarySort};
