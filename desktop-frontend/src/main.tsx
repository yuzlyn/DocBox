import {labels} from './sources/labels';
import {Manager} from './sources/Manager';
import {Online, type OnlineRequest} from './sources/Online';
import {BookLoading, Button} from './ui';
import {HaloCard} from '@/components/ui/halo-card';
import {HaloInput} from '@/components/ui/halo-input';
import {motion} from 'motion/react';
import {layoutTransition, useReducedMotion} from './cult/utils';
import {SidePanel} from '@/components/ui/side-panel';
import {
  ExpandableScreen,
  ExpandableScreenContent,
  ExpandableScreenTrigger,
} from '@/components/ui/expandable-screen';
import {sampleKey, samples, localizeSamples} from './samples';
import {Language, useLanguage, useStrings, format} from './i18n';
import {
  useEffect,
  useLayoutEffect,
  useState,
  useRef,
  useDeferredValue,
  useMemo,
} from 'react';
import {useTheme} from './theme';
import {createRoot} from 'react-dom/client';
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
} from '@fluentui/react-icons';
import {
  attachment,
  base,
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
} from './api';
import {Logo, Cover} from './Art';
import {Icon, Modal, Empty} from './ui';
import {Editor} from './Editor';
import type {Book} from './Pages';
import {Preferences} from './Preferences';
import {OnlineReader, Library, Dictionary, Stats, ProfilePage} from './Pages';
import './cult/theme.css';
import './style.css';
import './halo.css';
import './layout.css';
import './sources/sources.css';
import './management.css';

const pages = [
  'notes',
  'favorites',
  'library',
  'dictionary',
  'stats',
  'settings',
] as const;
type Page = (typeof pages)[number] | 'profile';
const icons = [
  DocumentMultiple20Regular,
  Star20Regular,
  Library20Regular,
  BookLetter20Regular,
  DataTrending20Regular,
  Settings20Regular,
];
function Summary({note, image}: {note: Note; image: string}) {
  const ui = useStrings();
  if (image) return <img className="cover" src={image} alt="" loading="lazy" />;
  if (note.cover) return <Cover name={note.cover} />;
  const text = note.content.slice(0, 420);
  if (/^[-*] \[[ xX]\]/.test(text))
    return (
      <div className="tasks">
        {text
          .split('\n')
          .slice(0, 4)
          .map((line, i) => (
            <div key={i} className={/^..\[x\]/i.test(line) ? 'done' : ''}>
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
        .replace(/!\[([^\]]*)\]\([^)]+\)/g, '$1')
        .replace(/[#*`>_]/g, '')
        .trim() || ui.emptyNote}
    </div>
  );
}
function App() {
  const [health, setHealth] = useState<Health | null>(null);
  const [ready, setReady] = useState(false),
    [busy, setBusy] = useState(false);
  const [page, setPage] = useState<Page>('notes'),
    [tag, setTag] = useState('');
  const [storedNotes, setNotes] = useState<Note[]>([]),
    [stars, setStars] = useState<string[]>([]);
  const [savedSettings, setSettings] = useState(defaults);
  const [pendingSettings, setPendingSettings] = useState<Partial<Settings>[]>(
    [],
  );
  const writes = useRef(Promise.resolve());
  const settings = useMemo(
    () =>
      pendingSettings.reduce<Settings>(
        (current, next) => ({...current, ...next}),
        savedSettings,
      ),
    [savedSettings, pendingSettings],
  );
  const [profile, setProfile] = useState<Profile>({
    nickname: '',
    email: '',
    github: '',
  });
  const ui = useLanguage(settings.language);
  const [editorBar, setEditorBar] = useState<HTMLDivElement | null>(null);
  const [fullScreen, setFullScreen] = useState(false);
  const [edit, setEdit] = useState<{
    note: Note;
    draft?: Note;
    origin: string;
  }>();
  const [settingsVisit, setSettingsVisit] = useState(0);
  const [openSources, setOpenSources] = useState(false);
  const [sourceSubmit, setSourceSubmit] = useState(0);
  const [search, setSearch] = useState(''),
    [compact, setCompact] = useState(false);
  const [dialog, setDialog] = useState<
    'create' | 'remove' | 'connection' | 'sort' | 'more' | ''
  >('');
  const [target, setTarget] = useState<Note>();
  const [files, setFiles] = useState<string[]>([]);
  const [remoteReading, readRemote] = useState<OnlineRequest>();
  const [incoming, setIncoming] = useState<Book>();
  const toast = useRef<HTMLDivElement>(null);
  const [message, notify] = useState(''),
    [systemDark, setSystemDark] = useState(
      matchMedia('(prefers-color-scheme:dark)').matches,
    );
  const field = useRef<HTMLInputElement>(null);
  const noteTrigger = useRef<HTMLElement | null>(null);
  const [narrow, setNarrow] = useState(innerWidth < 1008);
  const online = !!health,
    scope = online ? 'local:' + health.notesDir : 'sample';
  useTheme(settings, systemDark);
  const notes = online ? storedNotes : localizeSamples(storedNotes, ui.locale);
  const counts = new Map<string, number>();
  for (const n of notes)
    counts.set(n.notebookTag, (counts.get(n.notebookTag) || 0) + 1);
  const tags = [...counts.keys()].sort((a, b) =>
    ui.tag(a).localeCompare(ui.tag(b), ui.locale),
  );
  const filter = useDeferredValue(search).trim().toLowerCase();
  const starred = page === 'favorites';
  const list = settings.noteLayout === 'LIST';
  const visible = notes
    .filter(
      n =>
        (!tag || n.notebookTag === tag) &&
        (!starred || stars.includes(n.id)) &&
        (!filter ||
          n.title.toLowerCase().includes(filter) ||
          n.content.toLowerCase().includes(filter)),
    )
    .sort((a, b) =>
      settings.noteSort === 'CUSTOM'
        ? a.title.localeCompare(b.title, ui.locale, {
            sensitivity: 'base',
            numeric: true,
          }) || a.id.localeCompare(b.id)
        : settings.noteSort === 'CREATED'
          ? b.createdAt - a.createdAt
          : b.lastModified - a.lastModified,
    );
  const isNotes = page === 'notes' || starred;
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
  async function rescanNotes() {
    await post('notes/scan');
    setNotes(await api<Note[]>('notes'));
    notify(ui.scanned);
  }
  async function connect() {
    let h: Health;
    try {
      h = await api<Health>('health');
    } catch {
      if (ready || window.desktop?.port) throw Error(ui.offlineError);
      const local = samples();
      store(sampleKey, local);
      setNotes(local);
      setStars(read('sample:stars', ['example-0', 'example-2']));
      setProfile(read('sample:profile', {nickname: '', email: '', github: ''}));
      setSettings({
        ...defaults,
        ...read<Partial<Settings>>('sample:settings', {}),
      });
      setReady(true);
      return;
    }
    const [items, s, p] = await Promise.all([
      api<Note[]>('notes?sort=modified'),
      api<Settings>('settings'),
      api<Profile>('profile'),
    ]);
    setHealth(h);
    setNotes(items);
    setSettings({...defaults, ...s});
    setProfile(p);
    setStars(read('local:' + h.notesDir + ':stars', []));
    setReady(true);
    navigate(
      s.homeTarget === 'LIBRARY'
        ? 'library'
        : s.homeTarget === 'STATS' && s.statsEnabled
          ? 'stats'
          : 'notes',
    );
  }
  useEffect(() => {
    run(connect);
    const scheme = matchMedia('(prefers-color-scheme:dark)');
    const change = () => setSystemDark(scheme.matches),
      resize = () => setNarrow(innerWidth < 1008);
    scheme.addEventListener('change', change);
    window.addEventListener('resize', resize);
    return () => {
      scheme.removeEventListener('change', change);
      window.removeEventListener('resize', resize);
    };
  }, []);
  useEffect(() => {
    if (!health || !window.desktop) return;
    const loaded: FontFace[] = [];
    let live = true;
    for (const [name, file] of [
      ['NoteFont', edit?.note.noteFont ?? settings.noteFont],
      ['ReaderFont', settings.readerFont],
    ]) {
      if (file && file !== 'system' && /^[^/\\]+\.(ttf|otf)$/i.test(file)) {
        const font = new FontFace(
          name,
          'url("' + fileUrl(health.dataDir + '/fonts/' + file) + '")',
        );
        document.fonts.add(font);
        loaded.push(font);
        font.load().catch(() => {
          if (live) notify(ui.fontError);
        });
      }
    }
    return () => {
      live = false;
      loaded.forEach(f => document.fonts.delete(f));
    };
  }, [health, settings.noteFont, settings.readerFont, edit?.note.noteFont]);
  useEffect(() => {
    if (message) {
      toast.current?.showPopover();
      const id = setTimeout(() => notify(''), 4300);
      return () => clearTimeout(id);
    }
  }, [message]);
  useLayoutEffect(() => {
    const key = (e: KeyboardEvent) => {
      if (
        dialog ||
        edit ||
        busy ||
        !ready ||
        !e.ctrlKey ||
        document.querySelector('.reader,dialog[open]')
      )
        return;
      if (e.key === 'n' && isNotes && !openSources) {
        e.preventDefault();
        setDialog('create');
      }
      if (e.key === 'k') {
        e.preventDefault();
        const sourcePage = document.querySelector('.src-page, .dictionaryPage');
        if (sourcePage) {
          sourcePage
            .querySelector<HTMLElement>(
              'input[type=search],textarea,#source-test',
            )
            ?.focus();
          return;
        }
        if (!isNotes && page !== 'library') navigate('notes');
        requestAnimationFrame(() => field.current?.focus());
      }
    };
    window.addEventListener('keydown', key);
    return () => window.removeEventListener('keydown', key);
  });
  function navigate(p: Page, t = '') {
    readRemote(undefined);
    if (p === 'settings' && page === p) setSettingsVisit(n => n + 1);
    setOpenSources(false);
    setTag(t);
    setPage(p);
    setSearch('');
    setSourceSubmit(0);
    setDialog('');
    if (narrow) setCompact(false);
  }
  function replace(items: Note[]) {
    if (!online) store(sampleKey, items);
    setNotes(items);
  }
  function favorite(id: string) {
    const next = stars.includes(id)
      ? stars.filter(x => x !== id)
      : [...stars, id];
    store(scope + ':stars', next);
    setStars(next);
  }
  async function patch(change: Partial<Settings>) {
    if (!online) {
      const next = {...settings, ...change};
      store('sample:settings', next);
      setSettings(next);
      return;
    }
    // Each PATCH returns the whole settings object. Apply writes in order and
    // keep later edits visible while an earlier response is in flight.
    setPendingSettings(queue => [...queue, change]);
    const write = writes.current.then(async () => {
      try {
        const next = await api<Settings>('settings', 'PATCH', change);
        setSettings(current => ({...current, ...next}));
      } finally {
        setPendingSettings(queue => queue.slice(1));
      }
    });
    writes.current = write.catch(() => {});
    return write;
  }
  async function saveProfile(p: Profile) {
    const next = online ? await api<Profile>('profile', 'PATCH', p) : p;
    if (!online) store('sample:profile', next);
    setProfile(next);
    notify(ui.profileSaved);
  }
  useLayoutEffect(() => {
    if (!edit && noteTrigger.current) {
      noteTrigger.current.focus({preventScroll: true});
      noteTrigger.current = null;
    }
  }, [edit]);
  function open(n: Note, trigger: HTMLElement) {
    run(async () => {
      const [item, d] = online
        ? await Promise.all([
            api<Note>('notes/item' + byId(n.id)),
            api<Note | null>('notes/draft' + byId(n.id)),
          ])
        : [n, null];
      if (item.contentUnavailable) throw Error(ui.unreadable);
      noteTrigger.current = trigger;
      setEdit({
        note: item,
        origin: `note:${n.id}`,
        draft:
          d && (d.content !== item.content || d.title !== item.title)
            ? {...item, title: d.title, content: d.content}
            : undefined,
      });
      if (online) record(settings, 'o', n.id, item.title);
    });
  }
  function add(n: Note, origin: 'create' | 'import') {
    replace([n, ...notes.filter(x => x.id !== n.id)]);
    setEdit({note: n, origin});
    navigate('notes');
  }
  useEffect(
    () =>
      window.desktop?.onOpenFile?.(path =>
        setFiles(previous => [...previous, path]),
      ),
    [],
  );
  useEffect(() => {
    if (
      !online ||
      busy ||
      edit ||
      dialog ||
      incoming ||
      !files.length ||
      working.current
    )
      return;
    const [path, ...remaining] = files;
    setFiles(remaining);
    run(async () => {
      if (/\.(pdf|epub|mobi|prc|azw3?|fb2)$/i.test(path)) {
        const book = await post<Book>('books/import', {path});
        setIncoming(book);
        navigate('library');
      } else {
        add((await post<{note: Note}>('import', {path})).note, 'import');
      }
    });
  }, [online, busy, edit, dialog, incoming, files]);
  function importNote() {
    run(async () => {
      if (!online) {
        setDialog('connection');
        return;
      }
      const [path] = await choose(
        ui,
        'docx pdf md markdown txt text log html htm xhtml epub mobi prc azw3',
      );
      if (path)
        add((await post<{note: Note}>('import', {path})).note, 'import');
    });
  }
  function nav(p: (typeof pages)[number]) {
    const I = icons[pages.indexOf(p)];
    return (
      <Button
        key={p}
        title={ui[p]}
        aria-current={page === p && !tag ? 'page' : undefined}
        aria-label={ui[p]}
        className={'flat nav ' + (page === p && !tag ? 'current' : '')}
        onClick={() => navigate(p)}
      >
        <I />
        <span>{ui[p]}</span>
      </Button>
    );
  }
  const searchLabel =
    page === 'library' ? labels(ui.locale).searchBooks : ui.search;
  const collapsed = narrow ? !compact : compact;
  const reduceMotion = useReducedMotion();
  const hideHeader = !!edit && fullScreen;
  const tools = {run, notify};
  return (
    <Language.Provider value={ui}>
      <motion.header
        className={edit && window.desktop ? 'desktopEditor' : undefined}
        inert={hideHeader}
        initial={false}
        animate={{height: hideHeader ? 0 : 48, opacity: hideHeader ? 0 : 1}}
        transition={
          reduceMotion
            ? {duration: 0}
            : {
                height: layoutTransition,
                opacity: {duration: 0.16, ease: 'easeOut'},
              }
        }
      >
        <motion.div
          className="navToggle"
          inert={!!edit}
          initial={false}
          animate={{
            width: edit ? 0 : 32,
            marginRight: edit ? -10 : 0,
            opacity: edit ? 0 : 1,
          }}
          transition={
            reduceMotion
              ? {duration: 0}
              : {...layoutTransition, opacity: {duration: 0.15}}
          }
        >
          <Icon label={ui.toggleNav} onClick={() => setCompact(!compact)}>
            <Navigation20Regular />
          </Icon>
        </motion.div>
        {!edit && (
          <>
            <Logo />
            <strong>{ui.appName}</strong>
          </>
        )}
        <div className="editorBar" ref={setEditorBar} hidden={!edit} />
        {!edit && ready && (
          <div className="search">
            <Search20Regular />
            <HaloInput
              aria-label={searchLabel}
              ref={field}
              placeholder={searchLabel}
              value={search}
              onFocus={() => {
                if (!isNotes && page !== 'library') navigate('notes');
              }}
              onChange={e => setSearch(e.target.value)}
              onKeyDown={e => {
                if (
                  e.key === 'Enter' &&
                  page === 'library' &&
                  !e.nativeEvent.isComposing &&
                  search.trim()
                )
                  setSourceSubmit(n => n + 1);
                if (e.key === 'Escape') {
                  setSearch('');
                  field.current?.blur();
                }
              }}
            />
            {search ? (
              <Icon label={ui.clearSearch} onClick={() => setSearch('')}>
                <Dismiss20Regular />
              </Icon>
            ) : (
              <kbd>Ctrl + K</kbd>
            )}
          </div>
        )}
      </motion.header>
      {busy && ready && <BookLoading />}
      {!ready ? (
        <Empty>
          {busy ? (
            ui.connecting
          ) : (
            <Button onClick={() => run(connect)}>{ui.reconnect}</Button>
          )}
        </Empty>
      ) : (
        <ExpandableScreen expandedId={edit?.origin}>
          <div
            className={'shell ' + (collapsed ? 'compact' : '')}
            inert={!!edit}
          >
            <SidePanel
              panelOpen={!collapsed}
              expandedWidth={228}
              collapsedWidth={60}
            >
              {pages.slice(0, 5).map(nav)}
              <hr />
              {!!tags.length && <div className="sideLabel">{ui.notebooks}</div>}
              <div className="folders grow">
                {tags.map(t => (
                  <Button
                    key={t}
                    title={ui.tag(t)}
                    aria-current={tag === t ? 'page' : undefined}
                    aria-label={ui.tag(t)}
                    className={'flat nav ' + (tag === t ? 'current' : '')}
                    onClick={() => navigate('notes', t)}
                  >
                    <Notebook20Filled />
                    <span className="grow ellipsis">{ui.tag(t)}</span>
                    <small>{counts.get(t)}</small>
                  </Button>
                ))}
              </div>
              <Button
                className="flat nav"
                title={online ? ui.service : ui.offline}
                onClick={() => setDialog('connection')}
              >
                {online ? (
                  <CheckmarkCircle20Regular color="var(--accentInk)" />
                ) : (
                  <CloudOff20Regular />
                )}
                <span>{online ? ui.connected : ui.offline}</span>
              </Button>
              {nav('settings')}
              <hr />
              <Button
                className={
                  'flat nav person' + (page === 'profile' ? ' current' : '')
                }
                title={ui.profile}
                aria-label={profile.nickname || ui.localUser}
                aria-current={page === 'profile' ? 'page' : undefined}
                onClick={() => navigate('profile')}
              >
                <b>
                  {profile.avatarPath && window.desktop ? (
                    <img
                      className="avatar"
                      alt=""
                      src={fileUrl(profile.avatarPath)}
                    />
                  ) : (
                    profile.nickname?.slice(0, 1) || <Person20Regular />
                  )}
                </b>
                <span className="ellipsis">
                  {profile.nickname || ui.localUser}
                </span>
              </Button>
            </SidePanel>
            <motion.main data-page={page} layoutScroll key={page + tag}>
              {remoteReading ? (
                <OnlineReader
                  request={remoteReading}
                  close={() => readRemote(undefined)}
                  settings={settings}
                  patch={patch}
                  {...tools}
                />
              ) : openSources ? (
                <Manager close={() => setOpenSources(false)} />
              ) : isNotes ? (
                <>
                  <div className="row pageHeading">
                    <h1 className="ellipsis">{tag ? ui.tag(tag) : ui[page]}</h1>
                    <span className="count">{visible.length}</span>
                    <div className="grow" />
                    <Button className="flat" onClick={importNote}>
                      <ExpandableScreenTrigger layoutId="import" />
                      <ArrowImport20Regular />
                      {ui.importFile}
                    </Button>
                    <Button
                      className="primary"
                      title="Ctrl + N"
                      onClick={() => setDialog('create')}
                    >
                      <ExpandableScreenTrigger layoutId="create" />
                      <Add20Regular />
                      {ui.newNote}
                    </Button>
                  </div>
                  <div className="row toolbar">
                    <Button className="flat" onClick={() => setDialog('sort')}>
                      <ArrowSort20Regular />
                      {settings.noteSort === 'CUSTOM'
                        ? ui.title
                        : settings.noteSort === 'CREATED'
                          ? ui.created
                          : ui.modified}
                      <ChevronDown16Regular />
                    </Button>
                    <div className="grow" />
                    <div className="viewSwitch">
                      <Icon
                        label={ui.grid}
                        active={!list}
                        onClick={() =>
                          run(() => patch({noteLayout: 'MASONRY'}))
                        }
                      >
                        <Grid20Regular />
                      </Icon>
                      <Icon
                        label={ui.list}
                        active={list}
                        onClick={() => run(() => patch({noteLayout: 'LIST'}))}
                      >
                        <TextBulletListLtr20Regular />
                      </Icon>
                    </div>
                    <i />
                    <Icon label={ui.more} onClick={() => setDialog('more')}>
                      <MoreHorizontal20Regular />
                    </Icon>
                  </div>
                  {filter && online && (
                    <Online
                      onRead={readRemote}
                      query={search}
                      manage={() => setOpenSources(true)}
                    />
                  )}
                  {!visible.length ? (
                    <Empty>
                      <DocumentMultiple20Regular fontSize={44} />
                      {filter
                        ? ui.noResults
                        : starred
                          ? ui.starHint
                          : ui.noNotes}
                      {filter && (
                        <Button
                          className="clearSearch"
                          onClick={() => setSearch('')}
                        >
                          {ui.clearSearch}
                        </Button>
                      )}
                    </Empty>
                  ) : (
                    <div
                      key={settings.noteLayout + settings.noteSort}
                      className={list ? 'notes list' : 'notes'}
                    >
                      {visible.map(n => {
                        const star = stars.includes(n.id);
                        const image = attachment(
                          health,
                          n.id,
                          n.content.match(
                            /!\[[^\]]*\]\((images\/[^)]+)\)/i,
                          )?.[1] || '',
                        );
                        return (
                          <HaloCard
                            fadeIn
                            padding="none"
                            role="article"
                            className={
                              'card ' + (n.cover || image ? 'illustrated' : '')
                            }
                            key={n.id}
                          >
                            <ExpandableScreenTrigger
                              layoutId={`note:${n.id}`}
                            />
                            <Button
                              className="open flat"
                              onClick={event => open(n, event.currentTarget)}
                              aria-label={n.title}
                            >
                              <h3 className="ellipsis">
                                {n.title}
                                {n.sourceFormat && (
                                  <small className="sourceFormat">
                                    {n.sourceFormat.toUpperCase()}
                                  </small>
                                )}
                              </h3>
                              <Summary note={n} image={image} />
                            </Button>
                            <div className="meta row">
                              <span className="dot" />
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
                                  setDialog('remove');
                                }}
                              >
                                <Delete20Regular />
                              </Icon>
                              <Icon
                                label={star ? ui.unstar : ui.star}
                                onClick={() => favorite(n.id)}
                              >
                                {star ? (
                                  <Star20Filled color="var(--accent)" />
                                ) : (
                                  <Star20Regular />
                                )}
                              </Icon>
                            </div>
                          </HaloCard>
                        );
                      })}
                    </div>
                  )}
                </>
              ) : page === 'profile' ? (
                <ProfilePage
                  profile={profile}
                  saveProfile={saveProfile}
                  run={run}
                />
              ) : !online && page !== 'settings' ? (
                <>
                  <h1>{ui[page]}</h1>
                  <Empty>
                    <CloudOff20Regular />
                    {ui.needService}
                    <Button onClick={() => run(connect)}>{ui.reconnect}</Button>
                  </Empty>
                </>
              ) : page === 'library' ? (
                <Library
                  query={search}
                  clearSearch={() => setSearch('')}
                  submit={sourceSubmit}
                  incoming={incoming}
                  consume={() => setIncoming(undefined)}
                  settings={settings}
                  patch={patch}
                  {...tools}
                />
              ) : page === 'dictionary' ? (
                <Dictionary {...tools} />
              ) : page === 'stats' ? (
                <Stats settings={settings} profile={profile} {...tools} />
              ) : (
                <Preferences
                  key={settingsVisit}
                  settings={settings}
                  update={changes =>
                    void patch(changes).catch(e => notify(e.message))
                  }
                  health={health}
                  rescan={rescanNotes}
                  {...tools}
                />
              )}
            </motion.main>
          </div>
          <ExpandableScreenContent>
            {edit && editorBar && (
              <Editor
                key={edit.note.id}
                editorBar={editorBar}
                fullScreen={fullScreen}
                setFullScreen={setFullScreen}
                note={edit.note}
                draft={edit.draft}
                health={health}
                profile={profile}
                settings={settings}
                patch={patch}
                onFontChange={noteFont =>
                  setEdit(
                    current =>
                      current && {
                        ...current,
                        note: {...current.note, noteFont},
                      },
                  )
                }
                onSaved={n => replace(notes.map(x => (x.id === n.id ? n : x)))}
                close={() => setEdit(undefined)}
                {...tools}
              />
            )}
          </ExpandableScreenContent>
        </ExpandableScreen>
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
          close={() => setDialog('')}
        >
          {dialog === 'create' ? (
            <form
              onSubmit={e => {
                e.preventDefault();
                const data = new FormData(e.currentTarget);
                const title = String(data.get('title')).trim() || ui.untitled,
                  inputTag = String(data.get('tag')).trim(),
                  notebookTag =
                    !inputTag || inputTag === ui.defaultNotebook
                      ? defaultTag
                      : inputTag;
                run(async () =>
                  add(
                    online
                      ? await post<Note>('notes/create', {title, notebookTag})
                      : {
                          id: crypto.randomUUID(),
                          title,
                          content: '',
                          notebookTag,
                          createdAt: Date.now(),
                          lastModified: Date.now(),
                        },
                    'create',
                  ),
                );
              }}
            >
              <label>
                {ui.title}
                <HaloInput autoFocus name="title" placeholder={ui.untitled} />
              </label>
              <label>
                {ui.notebook}
                <HaloInput
                  name="tag"
                  list="tags"
                  defaultValue={ui.tag(tag || defaultTag)}
                />
                <datalist id="tags">
                  {tags.map(t => (
                    <option key={t}>{ui.tag(t)}</option>
                  ))}
                </datalist>
              </label>
              <footer>
                <Button type="button" onClick={() => setDialog('')}>
                  {ui.cancel}
                </Button>
                <Button disabled={busy} className="primary">
                  {ui.create}
                </Button>
              </footer>
            </form>
          ) : dialog === 'remove' && target ? (
            <>
              <p>{format(ui.deletePrompt, target.title)}</p>
              <footer>
                <Button onClick={() => setDialog('')}>{ui.cancel}</Button>
                <Button
                  className="danger"
                  disabled={busy}
                  onClick={() =>
                    run(async () => {
                      if (online)
                        await api('notes/item' + byId(target.id), 'DELETE');
                      const next = notes.filter(n => n.id !== target.id);
                      replace(next);
                      if (stars.includes(target.id)) favorite(target.id);
                      if (tag && !next.some(n => n.notebookTag === tag))
                        setTag('');
                      setDialog('');
                    })
                  }
                >
                  {ui.deleteAction}
                </Button>
              </footer>
            </>
          ) : dialog === 'sort' ? (
            <>
              {['MODIFIED', 'CREATED', 'CUSTOM'].map((v, i) => (
                <Button
                  key={v}
                  className="choice flat"
                  onClick={() =>
                    run(async () => {
                      await patch({noteSort: v});
                      setDialog('');
                    })
                  }
                >
                  {[ui.modified, ui.created, ui.title][i]}
                  {i !== 2 && ui.newest}
                  {settings.noteSort === v && <Checkmark16Regular />}
                </Button>
              ))}
            </>
          ) : dialog === 'more' ? (
            <Button
              className="choice flat"
              onClick={() =>
                run(async () => {
                  if (!online) {
                    setDialog('connection');
                    return;
                  }
                  await rescanNotes();
                  setDialog('');
                })
              }
            >
              <ArrowSync20Regular />
              {ui.scan}
            </Button>
          ) : (
            <>
              <p>
                {health
                  ? ui.appName +
                    ' ' +
                    health.version +
                    ' · ' +
                    (health.database ?? 'MySQL') +
                    '\n' +
                    health.notesDir
                  : ui.demoInfo}
              </p>
              <p>{new URL(base).origin}</p>
              <footer>
                <Button
                  className="primary"
                  onClick={() => {
                    setDialog('');
                    run(connect);
                  }}
                >
                  {ui.reconnect}
                </Button>
              </footer>
            </>
          )}
        </Modal>
      )}
      {message && (
        <HaloCard
          padding="none"
          interactive={false}
          role="status"
          popover="manual"
          ref={toast}
          className="toast"
        >
          {message}
          <Icon label={ui.closeToast} onClick={() => notify('')}>
            <Dismiss20Regular />
          </Icon>
        </HaloCard>
      )}
    </Language.Provider>
  );
}
createRoot(document.getElementById('root')!).render(<App />);
