import type {ReactNode} from 'react';
import {
  Folder20Regular,
  ArrowSync20Regular,
  Color20Regular,
  DarkTheme20Regular,
  TextFont20Regular,
  Image20Regular,
  TextAlignLeft20Regular,
  Cursor20Regular,
  BookOpen20Regular,
  Globe20Regular,
  BookLetter20Regular,
  LocalLanguage20Regular,
  Home20Regular,
  DataTrending20Regular,
  Share20Regular,
  Info20Regular,
  Heart20Regular,
  Add20Regular,
  TextNumberListLtr20Regular,
  PaintBrush20Regular,
} from '@fluentui/react-icons';
import {HaloSwitch} from '@/components/ui/halo-switch';
import {homepage, version} from '../package.json';
import {
  api,
  byId,
  choose,
  fileUrl,
  post,
  query,
  type Health,
  type Settings,
} from './api';
import {languages, preference, useStrings} from './i18n';
import {themeFor, themes} from './theme';
import {Button, Setting, type Feedback} from './ui';
import {ReadingOptions, WritingOptions} from './Layout';
import {Support} from './Support';
import {Dictionary, useData, type Shelf} from './Pages';
import {Manager} from './sources/Manager';
import {useText} from './sources/platform';
import {
  ManagementPage,
  Group,
  PageLink,
  Selections,
  AssetRow,
  useSubpage,
  useFileImport,
} from './Management';

type Props = Feedback & {
  settings: Settings;
  update: (changes: Partial<Settings>) => void;
  health: Health | null;
  rescan: () => Promise<void>;
};
const basename = (path: string) => path.split(/[\\/]/).pop() || path;
function imagePath(file: string) {
  return file.startsWith('file:')
    ? decodeURIComponent(new URL(file).pathname)
        .replace(/^\/([A-Z]:)/i, '$1')
        .replace(/^([A-Z]:.*)/i, v => v.replaceAll('/', '\\'))
    : file;
}
export function Preferences({
  settings: s,
  update,
  health,
  rescan,
  run,
  notify,
}: Props) {
  const ui = useStrings();
  const sourceText = useText();
  const {theme, accents, accent} = themeFor(s);
  const titles = {
    palette: ui.palette,
    theme: ui.theme,
    accent: ui.accent,
    fonts: ui.fonts,
    backgrounds: ui.noteBackground,
    writing: ui.writing,
    caret: ui.caretSection,
    reader: ui.reader,
    folders: ui.manageFolders,
    sources: sourceText.manage,
    packs: ui.managePacks,
    language: ui.language,
    home: ui.home,
    stats: ui.statsSettings,
    export: ui.exportNote,
    support: ui.support,
    about: ui.about,
  };
  type Route = keyof typeof titles;
  const {route, open, back} = useSubpage<Route>();
  function toggle(key: keyof Settings, name: string, icon?: ReactNode) {
    return (
      <div className="toggleRow">
        {icon}
        <label className="grow" htmlFor={`toggle-${key}`}>
          {name}
        </label>
        <HaloSwitch
          id={`toggle-${key}`}
          aria-label={name}
          checked={!!s[key]}
          onCheckedChange={checked => update({[key]: checked})}
        />
      </div>
    );
  }
  function link(id: Route, icon: ReactNode, value?: ReactNode) {
    return (
      <PageLink
        id={id}
        icon={icon}
        title={titles[id]}
        value={value}
        open={() => open(id)}
      />
    );
  }
  const palettes = {
    WINDOWS: `Windows · ${ui.system}`,
    ...Object.fromEntries(
      themes.map(({id, flavor}) => [id, `Catppuccin ${flavor.name}`]),
    ),
  } as Record<string, string>;
  const modes: Record<string, string> = {
    FOLLOW_SYSTEM: ui.system,
    LIGHT: ui.light,
    DARK: ui.dark,
  };
  const homes: Record<string, string> = {
    notes: ui.notes,
    library: ui.library,
    stats: ui.stats,
  };
  const locales = {system: ui.system, ...languages};
  if (!route)
    return (
      <ManagementPage className="prefs" mode="settings" title={ui.settings}>
        <Group title={ui.appearance}>
          {link(
            'palette',
            <Color20Regular />,
            palettes[theme?.id ?? 'WINDOWS'],
          )}
          {theme
            ? link(
                'accent',
                <PaintBrush20Regular />,
                <>
                  <span className="swatch" aria-hidden />
                  {accent.name}
                </>,
              )
            : link('theme', <DarkTheme20Regular />, modes[s.darkMode])}
          {health && link('fonts', <TextFont20Regular />)}
          {health &&
            link(
              'backgrounds',
              <Image20Regular />,
              s.noteBackground && s.noteBackground !== 'none'
                ? basename(s.noteBackground)
                : ui.noBackground,
            )}
        </Group>
        <Group title={ui.editing}>
          {link(
            'writing',
            <TextAlignLeft20Regular />,
            s.verticalLayout ? ui.vertical : ui.horizontal,
          )}
          {toggle(
            'showLineNumbers',
            ui.numbers,
            <TextNumberListLtr20Regular />,
          )}
          {link('caret', <Cursor20Regular />)}
          {health && link('export', <Share20Regular />)}
        </Group>
        <Group title={ui.reading}>
          {link('reader', <BookOpen20Regular />, `${s.readerTextScale}%`)}
          {link('sources', <Globe20Regular />)}
          {health && link('packs', <BookLetter20Regular />)}
        </Group>
        <Group title={ui.general}>
          {health &&
            link(
              'folders',
              <Folder20Regular />,
              `${ui.notesFolder} · ${ui.booksFolder}`,
            )}
          {link(
            'language',
            <LocalLanguage20Regular />,
            locales[preference(s.language)],
          )}
          {health &&
            link('home', <Home20Regular />, homes[s.homeTarget.toLowerCase()])}
          {health && link('stats', <DataTrending20Regular />)}
          {link('support', <Heart20Regular />)}
          {link('about', <Info20Regular />, version)}
        </Group>
      </ManagementPage>
    );
  if (route === 'folders' && health)
    return (
      <Folders
        health={health}
        rescan={rescan}
        close={back}
        run={run}
        notify={notify}
      />
    );
  if (route === 'support') return <Support close={back} />;
  if (route === 'sources') return <Manager close={back} />;
  if (route === 'packs')
    return <Dictionary manageOnly close={back} run={run} notify={notify} />;
  const title = titles[route];
  function page(children: ReactNode, actions?: ReactNode) {
    return (
      <ManagementPage
        className="prefs"
        mode={route!}
        title={title}
        close={back}
        actions={actions}
      >
        {children}
      </ManagementPage>
    );
  }
  switch (route) {
    case 'palette':
      return page(
        <Selections
          hideTitle
          name={title}
          value={theme?.id ?? 'WINDOWS'}
          items={palettes}
          change={themeMode => update({themeMode})}
          preview={id => {
            const colors = themes.find(t => t.id === id)?.flavor.colors;
            return (
              <span className="themePreview" aria-hidden>
                {[
                  colors?.crust.hex ?? 'var(--mica)',
                  colors?.surface1.hex ?? 'var(--muted)',
                  colors?.blue.hex ?? 'var(--accent)',
                ].map((color, i) => (
                  <i key={i} style={{background: color}} />
                ))}
              </span>
            );
          }}
        />,
      );
    case 'theme':
      return page(
        <Selections
          hideTitle
          name={title}
          value={s.darkMode}
          items={modes}
          change={darkMode => update({darkMode})}
        />,
      );
    case 'accent':
      return page(
        <Selections
          hideTitle
          name={title}
          value={accent.name.toUpperCase()}
          items={Object.fromEntries(
            accents.map(({name}) => [name.toUpperCase(), name]),
          )}
          change={seedColor => update({seedColor})}
          preview={id => (
            <span
              className="swatch"
              aria-hidden
              style={{
                background: accents.find(c => c.name.toUpperCase() === id)?.hex,
              }}
            />
          )}
        />,
      );
    case 'home':
      return page(
        <Selections
          hideTitle
          name={title}
          value={s.homeTarget.toLowerCase()}
          items={homes}
          change={homeTarget => update({homeTarget})}
        />,
      );
    case 'language':
      return page(
        <Selections
          hideTitle
          lang
          name={title}
          value={preference(s.language)}
          items={locales}
          change={language => update({language})}
        />,
      );
    case 'writing':
      return page(<WritingOptions settings={s} update={update} />);
    case 'reader':
      return page(
        <>
          <Selections
            name={ui.bookCovers}
            value={s.coverStyle}
            items={{
              fit: ui.fitCover,
              large: ui.largeCover,
              trim: ui.trimCover,
              caption: ui.captionCover,
              hidden: ui.hiddenCover,
            }}
            change={coverStyle => update({coverStyle})}
          />
          {[true, false].map(pdf => {
            const name = pdf ? ui.pdfComics : ui.readerEbooks;
            return (
              <section key={name} aria-label={name}>
                <h2>{name}</h2>
                <ReadingOptions page pdf={pdf} settings={s} update={update} />
              </section>
            );
          })}
        </>,
      );
    case 'caret':
      return page(
        <>
          <Selections
            compact
            name={ui.caretMotion}
            value={s.caretDuration}
            items={{
              0: ui.caretInstant,
              60: '60 ms',
              90: '90 ms',
              150: '150 ms',
            }}
            change={value => update({caretDuration: Number(value)})}
          />
          <Selections
            name={ui.caretShape}
            value={s.caretShape}
            items={{
              BAR: ui.caretBar,
              UNDERLINE: ui.caretUnderline,
              FILLED: ui.caretFilled,
              OUTLINE: ui.caretOutline,
            }}
            preview={shape => (
              <i aria-hidden className="caretSample" data-shape={shape} />
            )}
            change={shape =>
              update({caretShape: shape as Settings['caretShape']})
            }
          />
          <Group>{toggle('caretBlink', ui.caretBlink)}</Group>
        </>,
      );
    case 'stats':
      return page(
        <>
          <Group>
            {toggle('statsEnabled', ui.track)}
            {toggle('statsTrackReading', ui.trackReading)}
            {toggle('statsTrackDocuments', ui.trackNotes)}
          </Group>
          <Group>
            {toggle('statsShowHeatmap', ui.showHeat)}
            {toggle('statsShowRanking', ui.showRanking)}
          </Group>
        </>,
      );
    case 'export':
      return page(
        <>
          <Group>{toggle('cardEnabled', ui.card)}</Group>
          {s.cardEnabled && (
            <>
              <Selections
                compact
                name={ui.position}
                value={s.cardPosition}
                items={{before: ui.before, after: ui.after}}
                change={cardPosition => update({cardPosition})}
              />
              <Group>
                {toggle('cardShowAvatar', ui.showAvatar)}
                {toggle('cardShowNickname', ui.showNickname)}
                {toggle('cardShowEmail', ui.showEmail)}
                {toggle('cardShowGithub', ui.showGithub)}
              </Group>
            </>
          )}
        </>,
      );
    case 'fonts':
    case 'backgrounds':
      return (
        <AssetsPage
          kind={route}
          settings={s}
          update={update}
          run={run}
          notify={notify}
          close={back}
        />
      );
    case 'about':
      return page(
        <Group>
          <Setting name={ui.appName}>Windows · {version}</Setting>
          <Setting name={ui.projectLink}>
            <a href={homepage} target="_blank" rel="noopener noreferrer">
              {homepage.replace('https://', '')}
            </a>
          </Setting>
        </Group>,
      );
  }
}

function AssetsPage({
  kind,
  settings: s,
  update,
  run,
  notify,
  close,
}: Omit<Props, 'health' | 'rescan'> & {
  kind: 'fonts' | 'backgrounds';
  close: () => void;
}) {
  const ui = useStrings();
  const importer = useFileImport(run);
  const background = kind === 'backgrounds';
  const [assets, reload] = useData<{
    fonts?: {fileName: string; displayName: string}[];
    files?: string[];
  }>(kind, notify);
  const fontChoices: Record<string, string> = {
    system: ui.systemFont,
    ...Object.fromEntries(
      (assets?.fonts ?? []).map(f => [f.fileName, f.displayName]),
    ),
  };
  const {route, open, back} = useSubpage<'noteFont' | 'readerFont'>();
  const names = {noteFont: ui.noteFont, readerFont: ui.bookFont};
  if (route)
    return (
      <ManagementPage
        className="prefs"
        mode={route}
        title={names[route]}
        close={back}
      >
        <Selections
          hideTitle
          name={names[route]}
          value={s[route]}
          items={fontChoices}
          change={next => update({[route]: next})}
        />
      </ManagementPage>
    );
  function importFile() {
    importer.start({
      extensions: background ? 'png jpg jpeg webp' : 'ttf otf',
      save: async ([path]) => {
        await post(kind + '/import', {path});
        reload();
      },
    });
  }
  function remove(path: string) {
    run(async () => {
      if ([s.readerFont, s.noteFont, s.noteBackground].includes(path))
        throw Error(ui.inUse);
      await api(
        kind + '/item' + query(background ? {path} : {file: path}),
        'DELETE',
      );
      reload();
    });
  }
  return (
    <ManagementPage
      className="prefs"
      mode={kind}
      title={background ? ui.noteBackground : ui.fonts}
      close={close}
      actions={
        <Button className="primary" onClick={importFile}>
          <Add20Regular />
          {background ? ui.importImage : ui.importFont}
        </Button>
      }
    >
      {importer.form}
      {background ? (
        <Group>
          {['none', ...(assets?.files ?? []).map(imagePath)].map(path => {
            const none = path === 'none';
            return (
              <AssetRow
                key={path}
                title={none ? ui.noBackground : basename(path)}
                icon={
                  none || !window.desktop ? (
                    <Image20Regular />
                  ) : (
                    <img loading="lazy" alt="" src={fileUrl(path)} />
                  )
                }
                checked={(s.noteBackground || 'none') === path}
                select={() => update({noteBackground: path})}
                remove={none ? undefined : () => remove(path)}
              />
            );
          })}
        </Group>
      ) : (
        <>
          <Group>
            {(['noteFont', 'readerFont'] as const).map(id => (
              <PageLink
                key={id}
                id={id}
                icon={
                  id === 'noteFont' ? (
                    <TextFont20Regular />
                  ) : (
                    <BookOpen20Regular />
                  )
                }
                title={names[id]}
                value={fontChoices[s[id]] ?? s[id]}
                open={() => open(id)}
              />
            ))}
          </Group>
          {!!assets?.fonts?.length && (
            <Group title={ui.importedAssets}>
              {assets.fonts.map(f => (
                <AssetRow
                  key={f.fileName}
                  title={f.displayName}
                  icon={<TextFont20Regular />}
                  remove={() => remove(f.fileName)}
                />
              ))}
            </Group>
          )}
        </>
      )}
    </ManagementPage>
  );
}

function Folders({
  health,
  close,
  rescan,
  notify,
  run,
}: Feedback & {
  health: Health;
  close: () => void;
  rescan: () => Promise<void>;
}) {
  const ui = useStrings();
  const [info, reloadInfo] = useData<Health>('health', notify);
  const [shelf, reload] = useData<Shelf>('books', notify);
  const next = info?.preferredNotesDir;
  function scan(path?: string) {
    run(async () => {
      const folder = path ?? (await choose(ui, '', true))[0];
      if (!folder) return;
      await post('books/folder', {path: folder});
      reload();
      notify(ui.folderScanned);
    });
  }
  return (
    <ManagementPage
      className="prefs"
      mode="folders"
      title={ui.manageFolders}
      close={close}
    >
      <Group title={ui.notesFolder}>
        <PageLink
          id="changeNotes"
          title={ui.changeNotesFolder}
          value={health.notesDir}
          icon={<Folder20Regular />}
          open={() =>
            run(async () => {
              const [path] = await choose(ui, '', true);
              if (!path) return;
              await post('notes/folder', {path});
              reloadInfo();
            })
          }
        />
        {next && next !== health.notesDir && (
          <AssetRow title={ui.nextLaunch} value={next} />
        )}
        <PageLink
          id="scanNotes"
          title={ui.scan}
          icon={<ArrowSync20Regular />}
          open={() => run(rescan)}
        />
      </Group>
      <Group title={ui.booksFolder}>
        {shelf?.folders.map(folder => (
          <AssetRow
            key={folder.id}
            action={
              <Button className="flat" onClick={() => scan(folder.path)}>
                <ArrowSync20Regular />
                {ui.scanFolder}
              </Button>
            }
            title={folder.name}
            value={folder.path}
            icon={<Folder20Regular />}
            remove={() =>
              run(async () => {
                await api('books/folder' + byId(folder.id), 'DELETE');
                reload();
              })
            }
          />
        ))}
        <PageLink
          id="addBooks"
          title={ui.addFolder}
          icon={<Add20Regular />}
          open={() => scan()}
        />
      </Group>
      <p>{ui.unlinkHint}</p>
    </ManagementPage>
  );
}
