/**
 * 首頁：筆記列表。
 *
 * 這頁是整個 App 的臉，所以結構照抄 `ui/screen/MainScreen.kt`：
 * 頂欄（搜尋藥丸 + 版面切換 + 排序）、瀑布流／清單、FAB 及其展開選單、
 * 多選模式、排序彈層、新筆記對話框。
 *
 * 與 Android 版的一個必然差異：沒有「選資料夾」這回事。PWA 的筆記存在
 * IndexedDB，第一次進來就有東西可寫，所以 `WelcomeState` 換成
 * 「還沒有筆記」的空狀態，而「選資料夾」換成「匯入檔案」。
 */

import {useEffect, useMemo, useRef, useState} from 'react';

import {navigate} from '../shell';
import {useApp} from '../state/app';
import {summaryOf, type Note} from '../data/note';
import {
  noteGridColumns,
  SideBarWidth,
  useExpandedSideBar,
} from '../theme/tokens';
import {
  BottomSheet,
  Button,
  Dialog,
  Fab,
  IconButton,
  Pressable,
  RadioRow,
  useSnackbar,
} from '../ui/components';
import {Icon} from '../ui/Icon';
import {NoteCard} from './NoteCard';
import './home.css';

/**
 * 首頁的兩個子分區。
 *
 * 注意跟 `state/app` 的 `Section` 不是同一個東西：那邊是「開機進哪一頁」
 * （筆記／書庫／統計，對應 Android 的 `HomeTarget`），這邊是「首頁內的
 * 分頁」，對應 Android 的 `HomeSection { NOTES, NOTEBOOKS }`。
 * 兩者共用一個名字會讓 `setSection('notebooks')` 變成不可能的型別。
 */
type HomeSection = 'notes' | 'notebooks';

export function HomeScreen() {
  const snackbar = useSnackbar();
  const {
    strings: s,
    settings,
    updateSettings,
    notes,
    createNote,
    removeNotes,
    selectedTag,
    setSelectedTag,
    profile,
    upsertNote,
  } = useApp();

  // `homeTarget` 決定開機首頁，進來之後就由本地狀態決定顯示哪個分區。
  // 子分區改由 store 保管：側欄可能在 HomeScreen 掛載之前就被點到。
  const {
    homeSection: section,
    setHomeSection: setSection,
    sortRequest,
  } = useApp();

  const [selectedIds, setSelectedIds] = useState<Set<string>>(new Set());
  const [fabOpen, setFabOpen] = useState(false);
  const [sortOpen, setSortOpen] = useState(false);
  const [newNoteOpen, setNewNoteOpen] = useState(false);
  const [entrance, setEntrance] = useState(true);

  /**
   * 側邊欄是否出現。
   *
   * 判斷和 `HomeSidebar` 內部完全一樣，但這裡必須再算一次：
   * 頂欄要不要存在取決於它，而頂欄是 `HomeScreen` 的子節點。
   * 把它拉成共用鉤子會讓兩個元件的可見性有機會不同步（例如 resize 事件
   * 只打到其中一個），所以寧可重複三行。
   */
  const [sidebar, setSidebar] = useState(() =>
    useExpandedSideBar(innerWidth, innerHeight),
  );
  useEffect(() => {
    const check = () =>
      setSidebar(useExpandedSideBar(window.innerWidth, window.innerHeight));
    check();
    window.addEventListener('resize', check);
    window.addEventListener('orientationchange', check);
    return () => {
      window.removeEventListener('resize', check);
      window.removeEventListener('orientationchange', check);
    };
  }, []);

  // 進場動畫只在第一次顯示時播；切換版面不重播（否則看起來像整頁重新載入）。
  useEffect(() => {
    const timer = window.setTimeout(() => setEntrance(false), 180);
    return () => window.clearTimeout(timer);
  }, []);

  /**
   * 側欄住在 `AppShell`，它要能驅動首頁的兩個本地狀態（子分區、排序面板）。
   *
   * 用事件而不是把狀態提到 store：這兩件事只有首頁在乎，
   * 提到全域等於讓每個頁面都能改首頁的顯示方式，那是沒必要的耦合。
   */
  useEffect(() => {
    const onSort = () => setSortOpen(true);
    window.addEventListener('docbox:open-sort', onSort);
    return () => window.removeEventListener('docbox:open-sort', onSort);
  }, []);

  const previousSort = useRef(sortRequest);
  // 排序請求來自側欄：用序號觸發，所以「連按兩次」也會各開一次。
  useEffect(() => {
    if (sortRequest !== previousSort.current) setSortOpen(true);
    previousSort.current = sortRequest;
  }, [sortRequest]);

  const tags = useMemo(() => {
    const set = new Set<string>();
    notes.forEach(n => {
      if (n.notebookTag) set.add(n.notebookTag);
    });
    return [...set];
  }, [notes]);

  const filtered = useMemo(
    () =>
      section === 'notes' && selectedTag
        ? notes.filter(n => n.notebookTag === selectedTag)
        : notes,
    [notes, selectedTag, section],
  );

  const toggleSelect = (id: string) => {
    setSelectedIds(prev => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  };

  const selectionMode = selectedIds.size > 0;

  const openNote = (note: Note) => {
    if (selectionMode) {
      toggleSelect(note.id);
      return;
    }
    navigate(`/note/${note.id}`);
  };

  return (
    <div className="home-root">
      <div className="home-main">
        {/* 側邊欄出現時整個頂欄拿掉，不留空殼。
              Android 版是這樣做的：側欄已經有一模一樣的搜尋、排版、排序，
              再留一條頂欄就是同一組控制項在畫面上出現兩次。 */}
        {sidebar && !selectionMode ? null : (
          <HomeTopBar
            selectionCount={selectedIds.size}
            onCloseSelection={() => setSelectedIds(new Set())}
            onDeleteSelection={() => {
              removeNotes([...selectedIds]);
              setSelectedIds(new Set());
            }}
            onSort={() => setSortOpen(true)}
            onToggleLayout={() =>
              updateSettings({
                noteLayout:
                  settings.noteLayout === 'masonry' ? 'list' : 'masonry',
              })
            }
            onOpenSection={next => {
              setSection(next);
              setSelectedTag('');
            }}
            section={section}
            tags={tags}
            activeTag={selectedTag}
            onPickTag={setSelectedTag}
            profileName={profile.nickname}
            profileAvatar={profile.avatarDataUrl}
            onOpenProfile={() => navigate('/profile')}
          />
        )}

        {section === 'notebooks' ? (
          <div className="home-content">
            <NotebookGrid
              tags={tags}
              onPick={tag => {
                setSection('notes');
                setSelectedTag(tag);
              }}
            />
          </div>
        ) : filtered.length === 0 ? (
          <div className="home-content">
            <EmptyNotes />
          </div>
        ) : (
          <div className="home-content">
            <NoteGrid
              notes={filtered}
              entrance={entrance}
              onOpen={openNote}
              onLongPress={id => setSelectedIds(prev => new Set(prev).add(id))}
              selected={selectedIds}
            />
          </div>
        )}

        {/* FAB 只在筆記區、非多選時出現——筆記本區沒有「新增筆記本」的概念。 */}
        {section === 'notes' && !selectionMode ? (
          <>
            {fabOpen ? (
              <div className="fab-scrim" onClick={() => setFabOpen(false)} />
            ) : null}
            <div className="fab-dock">
              {fabOpen ? (
                <FabMenu
                  onImport={() => {
                    setFabOpen(false);
                    importFiles(selectedTag, upsertNote, snackbar);
                  }}
                  onNew={() => {
                    setFabOpen(false);
                    setNewNoteOpen(true);
                  }}
                />
              ) : null}
              <Fab
                expanded={fabOpen}
                onClick={() => setFabOpen(v => !v)}
                label={s.newNote}
              />
            </div>
          </>
        ) : null}
      </div>

      <SortSheet
        open={sortOpen}
        onClose={() => setSortOpen(false)}
        value={settings.noteSort}
        onChange={noteSort => {
          updateSettings({noteSort});
          setSortOpen(false);
        }}
      />

      <NewNoteDialog
        open={newNoteOpen}
        onClose={() => setNewNoteOpen(false)}
        tags={tags}
        initialTag={selectedTag}
        onCreate={(title, tag) => {
          setNewNoteOpen(false);
          const nowTitle = title.trim() || s.untitled;
          // 直接建好再跳進去編輯，比「先開空白編輯器再存檔」少一次競態。
          const note = createNote();
          const created = {...note, title: nowTitle, notebookTag: tag};
          upsertNote(created);
          navigate(`/note/${created.id}`);
        }}
      />
    </div>
  );
}

// ---------------------------------------------------------------- 版面

/**
 * 頂欄。
 *
 * 手機上有漢堡、假的搜尋藥丸、版面切換、排序、頭像；平板側邊欄出現時
 * 整個頂欄消失（多選時才回來），因為側邊欄已經有這些入口。
 */
function HomeTopBar({
  selectionCount,
  onCloseSelection,
  onDeleteSelection,
  onSort,
  onToggleLayout,
  section,
  tags,
  activeTag,
  onPickTag,
  profileName,
  profileAvatar,
  onOpenProfile,
  onOpenSection,
}: {
  selectionCount: number;
  onCloseSelection: () => void;
  onDeleteSelection: () => void;
  onSort: () => void;
  onToggleLayout: () => void;
  section: HomeSection;
  tags: string[];
  activeTag: string;
  onPickTag: (tag: string) => void;
  profileName: string;
  profileAvatar: string;
  onOpenProfile: () => void;
  onOpenSection: (s: HomeSection) => void;
}) {
  const {strings: s, settings} = useApp();
  const [drawerOpen, setDrawerOpen] = useState(false);

  if (selectionCount > 0) {
    return (
      <div className="selection-bar">
        <IconButton icon="close" label={s.cancel} onClick={onCloseSelection} />
        <span className="t-title-medium selection-count">
          {s.selectedCount(selectionCount)}
        </span>
        <IconButton
          icon="delete"
          label={s.delete}
          onClick={onDeleteSelection}
          style={{color: 'var(--md-error)'}}
        />
      </div>
    );
  }

  return (
    <>
      <header className="home-topbar">
        <IconButton
          icon="menu"
          label={s.menu}
          onClick={() => setDrawerOpen(true)}
        />
        {/* 搜尋藥丸。用 div + role 而不是 button：
            右邊三個圖示本身就是按鈕，按鈕不能包按鈕（HTML 規格禁止，
            瀏覽器會把內層拆出去，結果是點外層搜尋框完全沒反應）。 */}
        <div
          className="search-pill"
          role="button"
          tabIndex={0}
          onClick={() => navigate('/search')}
          onKeyDown={e => {
            if (
              e.target === e.currentTarget &&
              (e.key === 'Enter' || e.key === ' ')
            )
              navigate('/search');
          }}
        >
          <span className="t-body-large search-pill-text">{s.searchNotes}</span>
          <span className="search-pill-actions">
            <IconButton
              icon={settings.noteLayout === 'masonry' ? 'list' : 'grid_on'}
              label={s.toggleLayout}
              onClick={event => {
                event.stopPropagation();
                onToggleLayout();
              }}
            />
            <IconButton
              icon="sort"
              label={s.sort}
              onClick={event => {
                event.stopPropagation();
                onSort();
              }}
            />
          </span>
        </div>
        <button
          className="topbar-avatar"
          onClick={onOpenProfile}
          aria-label={s.profileTitle}
        >
          {profileAvatar ? (
            <img src={profileAvatar} alt="" />
          ) : (
            <Icon name="person" size={22} />
          )}
        </button>
      </header>

      <BottomSheet open={drawerOpen} onClose={() => setDrawerOpen(false)}>
        <div className="drawer">
          <div className="drawer-head t-title-large">{s.appName}</div>
          <div className="drawer-entries">
            <DrawerEntry
              icon="notes"
              label={s.allNotes}
              active={section === 'notes' && !activeTag}
              onClick={() => {
                onOpenSection('notes');
                onPickTag('');
                setDrawerOpen(false);
              }}
            />
            <DrawerEntry
              icon="menu_book"
              label={s.notebooks}
              active={section === 'notebooks'}
              onClick={() => {
                onOpenSection('notebooks');
                setDrawerOpen(false);
              }}
            />
            <DrawerEntry
              icon="book"
              label={s.library}
              onClick={() => {
                setDrawerOpen(false);
                navigate('/library');
              }}
            />
            {settings.statsEnabled ? (
              <DrawerEntry
                icon="insights"
                label={s.stats}
                onClick={() => {
                  setDrawerOpen(false);
                  navigate('/stats');
                }}
              />
            ) : null}
          </div>
          {tags.length > 0 ? (
            <>
              <div className="drawer-divider" />
              <div className="drawer-section-title t-label-large">
                {s.notebooks}
              </div>
              {tags.map(tag => (
                <DrawerEntry
                  key={tag}
                  icon="folder"
                  label={tag}
                  active={activeTag === tag}
                  onClick={() => {
                    onOpenSection('notes');
                    onPickTag(tag);
                    setDrawerOpen(false);
                  }}
                />
              ))}
            </>
          ) : null}
          <div className="drawer-divider" />
          <DrawerEntry
            icon="settings"
            label={s.settingsTitle}
            onClick={() => {
              setDrawerOpen(false);
              navigate('/settings');
            }}
          />
          <DrawerEntry
            icon="help"
            label={s.help}
            onClick={() => {
              setDrawerOpen(false);
              navigate('/help');
            }}
          />
          <DrawerEntry
            icon="person"
            label={s.authorTitle}
            onClick={() => {
              setDrawerOpen(false);
              navigate('/author');
            }}
          />
          <div className="drawer-divider" />
          <button
            className="drawer-profile"
            onClick={() => {
              setDrawerOpen(false);
              navigate('/profile');
            }}
          >
            <span className="sidebar-avatar">
              {profileAvatar ? (
                <img src={profileAvatar} alt="" />
              ) : (
                <Icon name="person" size={20} />
              )}
            </span>
            <span className="t-label-large">
              {profileName || s.profileTitle}
            </span>
          </button>
        </div>
      </BottomSheet>
    </>
  );
}

function DrawerEntry({
  icon,
  label,
  active,
  onClick,
}: {
  icon: string;
  label: string;
  active?: boolean;
  onClick: () => void;
}) {
  return (
    <button
      className={`drawer-entry ${active ? 'active' : ''}`.trim()}
      onClick={onClick}
    >
      <Icon name={icon} size={20} />
      <span className="t-label-large">{label}</span>
    </button>
  );
}

/**
 * 瀑布流 / 清單。
 *
 * 欄數是**寬度的純函數**（`noteGridColumns`），不是斷點表。
 * 這樣視窗拖到任何寬度都跟手機橫豎切換的行為一致，也不會出現
 * 「只差 1px 就從 2 欄跳到 1 欄」的懸崖。
 */
function NoteGrid({
  notes,
  entrance,
  onOpen,
  onLongPress,
  selected,
}: {
  notes: Note[];
  entrance: boolean;
  onOpen: (note: Note) => void;
  onLongPress: (id: string) => void;
  selected: Set<string>;
}) {
  const {settings} = useApp();
  const ref = useRef<HTMLDivElement>(null);
  const [columns, setColumns] = useState(() =>
    noteGridColumns(
      settings.noteLayout,
      Math.max(
        1,
        window.innerWidth -
          24 -
          (useExpandedSideBar(innerWidth, innerHeight) ? SideBarWidth : 0),
      ),
    ),
  );

  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    const observer = new ResizeObserver(() => {
      const width = el.clientWidth;
      setColumns(noteGridColumns(settings.noteLayout, Math.max(1, width)));
    });
    observer.observe(el);
    return () => observer.disconnect();
  }, [settings.noteLayout]);

  // 瀑布流的做法：把卡片依序丟進「目前最矮的那一欄」。
  // CSS 沒有真正的 masonry，`grid-auto-rows` 只能做出等高格。
  const buckets = useMemo(() => {
    const out: Note[][] = Array.from({length: columns}, () => []);
    if (settings.noteLayout === 'list') {
      // 清單模式不分流，直接依序放。
      for (let i = 0; i < notes.length; i++) out[i % columns].push(notes[i]);
      return out;
    }
    const heights = new Array(columns).fill(0);
    notes.forEach(note => {
      let target = 0;
      for (let i = 1; i < columns; i++) {
        if (heights[i] < heights[target]) target = i;
      }
      out[target].push(note);
      // 估算卡片高度：標題行數 × 28 + 摘要行數 × 16 + 固定 110。
      const titleLines = Math.min(
        3,
        Math.ceil((note.title || '無標題').length / 9),
      );
      const excerptLines = note.content
        ? Math.min(3, Math.ceil(summaryOf(note.content, 80).length / 10))
        : 0;
      heights[target] += titleLines * 28 + excerptLines * 16 + 110;
    });
    return out;
  }, [notes, columns, settings.noteLayout]);

  const showDetails = settings.noteLayout === 'masonry';

  // 版面切換時補一段進場動畫：Android 用 fadeIn+scaleIn 搭配 fadeOut+scaleOut。
  // web 端掛 key 讓容器重掛，動畫才會播。
  const switching = settings.noteLayout === 'list' ? 'list' : 'masonry';
  return (
    <div
      ref={ref}
      key={switching}
      className={`masonry layout-switching ${settings.noteLayout === 'list' ? 'list' : ''}`.trim()}
    >
      {buckets.map((column, columnIndex) => (
        <div className="masonry-column" key={columnIndex}>
          {column.map(note => {
            const index = notes.indexOf(note);
            return (
              <NoteCard
                key={note.id}
                note={note}
                selected={selected.has(note.id)}
                showDetails={showDetails}
                appear={entrance && index < 16 ? index : null}
                onClick={() => onOpen(note)}
                onLongPress={() => onLongPress(note.id)}
              />
            );
          })}
        </div>
      ))}
    </div>
  );
}

function NotebookGrid({
  tags,
  onPick,
}: {
  tags: string[];
  onPick: (tag: string) => void;
}) {
  const {strings: s, notes} = useApp();
  if (tags.length === 0) {
    return (
      <div className="empty">
        <Icon name="folder" size={64} />
        <div className="t-body-large">{s.noNotebooks}</div>
        <div className="t-body-medium">{s.notebookHint}</div>
      </div>
    );
  }
  return (
    <div className="notebook-grid">
      {tags.map(tag => {
        const count = notes.filter(n => n.notebookTag === tag).length;
        return (
          <Pressable
            key={tag}
            className="notebook-card"
            onClick={() => onPick(tag)}
          >
            <Icon name="folder" size={20} />
            <div className="t-title-large ellipsis-2">{tag}</div>
            <div className="t-body-small notebook-count">
              {s.notesCount(count)}
            </div>
          </Pressable>
        );
      })}
    </div>
  );
}

function EmptyNotes() {
  const {strings: s, createNote} = useApp();
  return (
    <div className="empty">
      <div className="empty-icon">
        <Icon name="notes" size={32} />
      </div>
      <div className="t-headline-small empty-title">{s.welcomeTitle}</div>
      <div className="t-body-medium empty-hint">{s.createFirstNote}</div>
      <Button
        variant="filled"
        icon="add"
        onClick={() => {
          const note = createNote();
          navigate(`/note/${note.id}`);
        }}
      >
        {s.newNote}
      </Button>
    </div>
  );
}

/**
 * FAB 展開選單。
 *
 * 兩列：匯入檔案、新增筆記。刻意不做「最近用過」之類的智慧排序——
 * 只有兩個選項時，固定順序比猜測意圖更好記。
 */
function FabMenu({onImport, onNew}: {onImport: () => void; onNew: () => void}) {
  const {strings: s} = useApp();
  return (
    <div className="fab-menu">
      {/* --fab-index 讓每一列錯開 34ms——Android 的 FabMenuItem 用
          `delay(order * 34L)`，同時長出來會像一整塊而不是兩列。 */}
      <Pressable
        className="fab-menu-item"
        style={{['--fab-index' as string]: 0}}
        onClick={onImport}
      >
        <Icon name="file_upload" size={20} />
        <span className="t-body-large">{s.importDocument}</span>
      </Pressable>
      <Pressable
        className="fab-menu-item"
        style={{['--fab-index' as string]: 1}}
        onClick={onNew}
      >
        <Icon name="edit" size={20} />
        <span className="t-body-large">{s.newNote}</span>
      </Pressable>
    </div>
  );
}

function SortSheet({
  open,
  onClose,
  value,
  onChange,
}: {
  open: boolean;
  onClose: () => void;
  value: string;
  onChange: (next: 'custom' | 'created' | 'modified') => void;
}) {
  const {strings: s} = useApp();
  return (
    <BottomSheet open={open} onClose={onClose} title={s.sortTitle}>
      <div className="sheet-list">
        <RadioRow
          selected={value === 'custom'}
          onClick={() => onChange('custom')}
          label={s.sortCustom}
        />
        <RadioRow
          selected={value === 'created'}
          onClick={() => onChange('created')}
          label={s.sortCreated}
        />
        <RadioRow
          selected={value === 'modified'}
          onClick={() => onChange('modified')}
          label={s.sortModified}
        />
      </div>
    </BottomSheet>
  );
}

/**
 * 新筆記對話框。
 *
 * 分類做成可選的既有清單 + 「新分類」輸入，而不是下拉：手機上打字比翻選單快，
 * 而既有分類超過三個就不列（Dialog 會被撐爆），由「新分類」接住。
 */
function NewNoteDialog({
  open,
  onClose,
  tags,
  initialTag,
  onCreate,
}: {
  open: boolean;
  onClose: () => void;
  tags: string[];
  initialTag: string;
  onCreate: (title: string, tag: string) => void;
}) {
  const {strings: s} = useApp();
  const [title, setTitle] = useState('');
  const [tag, setTag] = useState(initialTag);
  const [newTag, setNewTag] = useState('');
  const [adding, setAdding] = useState(false);

  useEffect(() => {
    if (!open) return;
    setTitle('');
    setTag(initialTag || tags[0] || '');
    setNewTag('');
    setAdding(false);
    // 只在開啟時重置；initialTag 變動不該洗掉使用者正在打的字。
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open]);

  const visible = tags.slice(0, 3);

  return (
    <Dialog
      open={open}
      onClose={onClose}
      title={s.newNote}
      actions={
        <>
          <Button variant="text" onClick={onClose}>
            {s.cancel}
          </Button>
          <Button
            variant="text"
            onClick={() => onCreate(title, adding ? newTag : tag)}
          >
            {s.create}
          </Button>
        </>
      }
    >
      <div className="new-note-body">
        <input
          className="text-field t-body-large"
          placeholder={s.noteTitle}
          value={title}
          onChange={e => setTitle(e.target.value)}
          autoFocus
        />
        <div className="t-label-large field-label">{s.notebookCategory}</div>
        {visible.length > 0 ? (
          <div className="chip-row">
            {visible.map(item => (
              <button
                key={item}
                className={`chip ${!adding && tag === item ? 'selected' : ''}`.trim()}
                onClick={() => {
                  setTag(item);
                  setAdding(false);
                }}
              >
                {item}
              </button>
            ))}
          </div>
        ) : null}
        {adding ? (
          <input
            className="text-field t-body-large"
            placeholder={s.newCategoryName}
            value={newTag}
            onChange={e => setNewTag(e.target.value)}
            autoFocus
          />
        ) : (
          <button
            className="link-button t-label-large"
            onClick={() => setAdding(true)}
          >
            {s.newCategory}
          </button>
        )}
      </div>
    </Dialog>
  );
}

function importFiles(
  tag: string,
  save: (note: Note) => Promise<boolean>,
  report: (text: string) => void,
) {
  const input = document.createElement('input');
  input.type = 'file';
  input.multiple = true;
  input.accept = '.md,.markdown,.txt,.text,.log,.html,.htm,.xhtml,.pdf,.docx';
  input.onchange = async () => {
    const {importDocument} = await import('../data/import');
    for (const file of input.files ?? []) {
      try {
        if (!(await save(await importDocument(file, tag))))
          report(file.name + ' · IndexedDB');
      } catch (error) {
        report(file.name + ' · ' + String(error));
      }
    }
  };
  input.click();
}

export {HomeScreen as default};
