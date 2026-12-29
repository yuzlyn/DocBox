import {palettes, flavors, accents} from '../theme/cat';
/**
 * 設定子頁面（主題 / 深色模式 / 排版 / 語言 / 字型 / 底紙 / 辭書 / 統計）。
 *
 * 全部放在同一個檔案裡，因為它們共用同一個骨架：`SettingsDetailScaffold` +
 * `DetailSection`。拆成八個檔案只會讓「每一頁長得一樣」這件事更難被發現。
 *
 * 共通原則：Android 上做得到、瀏覽器上做不到的功能，不要用假的控制項蓋過去。
 * 每一處讓步都在該處寫明原因。
 */

import {useCallback, useEffect, useRef, useState} from 'react';

import {
  APP_LANGUAGES,
  CARD_SHAPES,
  NOTE_BACKGROUNDS,
  SEED_COLORS,
  systemDefaultLanguage,
  type NoteBackground,
  type NoteBackgroundInk,
} from '../settings/model';
import {
  chooseFolder,
  forgetFolder,
  currentFolder,
  hasDirectoryPicker,
  readFolderNotes,
  writeFolderNote,
  type FolderFile,
  type FolderInfo,
} from '../data/folder';
import {
  DICTIONARY_KINDS,
  type DictionaryErrorCode,
  type DictionaryKind,
  type UserDictionaryMeta,
} from '../data/dictionary';
import {
  folderBookCounts,
  listFolders,
  importFolder,
  removeFolder,
  scanFolder,
  FolderError,
  type ShelfFolder,
} from '../data/library-folders';
import {goBack} from '../shell';
import {useApp} from '../state/app';
import {ContentMaxWidthSettings} from '../theme/tokens';
import {
  Appear,
  Button,
  Constrained,
  Dialog,
  EmptyState,
  IconButton,
  ListHint,
  RadioRow,
  SegmentedListGroup,
  BookLoading,
  Spinner,
  Switch,
  TopAppBar,
  useSnackbar,
} from '../ui/components';
import {Icon} from '../ui/Icon';
import './settings.css';

// ---------------------------------------------------------------- 型別 / 小工具

type Strings = ReturnType<typeof useApp>['strings'];

interface FontEntry {
  id: string;
  name: string;
  size: number;
  cssUrl: string;
}

interface FontsModule {
  listFonts: () => FontEntry[] | Promise<FontEntry[]>;
  importFont: (file: File) => unknown;
  deleteFont: (id: string) => unknown;
}

interface BackgroundEntry {
  id: string;
  name: string;
  url: string;
}

interface BackgroundsModule {
  listBackgrounds: () => BackgroundEntry[] | Promise<BackgroundEntry[]>;
  importBackgroundImage: (file: File) => unknown;
  deleteBackground: (id: string) => unknown;
}

/**
 * 辭書模組。
 *
 * 只宣告這一頁真正用到的三個函式，而不是 `typeof import('../data/dictionary')`：
 * 那會把整個模組的型別綁死進來，等於沒有 `import.meta.glob` 那層鬆綁。
 */
interface DictionaryModule {
  listDictionaries: () => Promise<UserDictionaryMeta[]>;
  importDictionaryFile: (
    file: File,
    kindHint: DictionaryKind,
  ) => Promise<UserDictionaryMeta>;
  deleteDictionary: (id: string) => Promise<boolean>;
}

/**
 * 以 `import.meta.glob` 載入「可能還不存在」的資料模組。
 *
 * 為什麼不用 `await import('../data/fonts')`：TypeScript 對不存在的模組會直接
 * TS2307，try/catch 攔不到編譯期錯誤。glob 只列出真正存在的檔案，所以模組缺席時
 * 這裡丟錯、畫面走「空清單」分支；等檔案出現，glob 自動收進來，不必改任何一行。
 */
const DATA_MODULES = import.meta.glob('../data/*.ts');

async function loadDataModule<T>(name: string): Promise<T> {
  const loader = DATA_MODULES[`../data/${name}.ts`];
  if (!loader) throw new Error(`missing data module: ${name}`);
  return (await loader()) as T;
}

/** 讀一個「字串表可能還沒有」的鍵；缺鍵時回 `undefined`，由呼叫端決定退路。 */
function optionalString(s: Strings, key: string): string | undefined {
  const value = (s as unknown as Record<string, unknown>)[key];
  return typeof value === 'string' ? value : undefined;
}

function systemDefault() {
  const tag = systemDefaultLanguage();
  return APP_LANGUAGES.find(item => item.tag === tag) ?? APP_LANGUAGES[1];
}

// ---------------------------------------------------------------- 共用骨架

/** 每一個設定子頁的外框：頂欄和共用設定欄。 */
function SettingsDetailScaffold({
  title,
  onBack,
  children,
}: {
  title: string;
  onBack: () => void;
  children: React.ReactNode;
}) {
  // 外框自己取字串，這樣 8 個子頁不必各自多傳一個參數。
  const {strings: s} = useApp();
  return (
    <div className="settings-page">
      <TopAppBar title={title} onBack={onBack} backLabel={s.back} />
      <div className="settings-scroll">
        <Constrained
          maxWidth={ContentMaxWidthSettings}
          className="settings-column"
        >
          {children}
        </Constrained>
      </div>
    </div>
  );
}

/**
 * 一組設定。
 *
 * 標題用 `labelLarge` + primary 色：子頁面的段落比總覽頁多，用顏色把「這是分類」
 * 和「這是選項」拉開距離，否則整頁都是同樣大小的字。
 */
function DetailSection({
  title,
  children,
}: {
  title: string;
  children: React.ReactNode;
}) {
  return (
    <section className="settings-section">
      <div className="t-label-large settings-section-title">{title}</div>
      <div className="settings-section-body">{children}</div>
    </section>
  );
}

// ---------------------------------------------------------------- 主題

export function ThemeSettingsScreen() {
  const {settings, strings: s, updateSettings} = useApp();
  const mode = settings.themeMode;
  const colors =
    mode === 'monet' || mode === 'custom-seed' ? null : palettes[mode].slice(7);

  // `customMonet` 在 Android 是「用桌布取色」，瀏覽器沒有桌布可取。
  // 因此選 monet 時固定用第一個色票當種子色，並在下面老實寫出這件事。
  const monetNotice =
    optionalString(s, 'monetUnavailableHint') ??
    optionalString(s, 'monetFallbackHint') ??
    s.launcherIconHint;

  return (
    <SettingsDetailScaffold title={s.theme} onBack={goBack}>
      <Appear>
        <DetailSection title={s.theme}>
          {/* `themeMode` 在字串表裡沒有獨立鍵，沿用「主題」當標題。 */}
          <div className="settings-list">
            <RadioRow
              selected={settings.themeMode === 'monet'}
              onClick={() =>
                updateSettings({
                  themeMode: 'monet',
                  seedColor: SEED_COLORS[0].id,
                })
              }
              label={s.monet}
            />
            <RadioRow
              selected={settings.themeMode === 'custom-seed'}
              onClick={() => updateSettings({themeMode: 'custom-seed'})}
              label={s.customMonet}
            />
            {flavors.map(flavor => (
              <RadioRow
                key={flavor}
                label={'Catppuccin ' + flavor}
                selected={mode === flavor}
                onClick={() => updateSettings({themeMode: flavor})}
              />
            ))}
            {settings.themeMode === 'monet' && (
              <ListHint>{monetNotice}</ListHint>
            )}
          </div>
        </DetailSection>
      </Appear>

      <Appear>
        <DetailSection title={s.seedColors}>
          <div className="settings-swatch-row">
            {colors
              ? colors.map((color, index) => (
                  <button
                    key={color}
                    aria-label={accents[index]}
                    aria-pressed={index === settings.catAccent}
                    className={
                      index === settings.catAccent
                        ? 'settings-swatch selected'
                        : 'settings-swatch'
                    }
                    style={{background: color}}
                    onClick={() => updateSettings({catAccent: index})}
                  >
                    {index === settings.catAccent && (
                      <Icon name="check" size={20} />
                    )}
                  </button>
                ))
              : SEED_COLORS.map(seed => {
                  const selected = settings.seedColor === seed.id;
                  return (
                    <button
                      key={seed.id}
                      type="button"
                      className={`settings-swatch ${selected ? 'selected' : ''}`.trim()}
                      style={{background: seed.hex}}
                      aria-label={seed.id}
                      aria-pressed={selected}
                      onClick={() => updateSettings({seedColor: seed.id})}
                    >
                      {selected && <Icon name="check" size={20} />}
                    </button>
                  );
                })}
          </div>
        </DetailSection>
      </Appear>

      <Appear>
        <DetailSection title={s.cardShape}>
          {/*
            必須包在 `.settings-list` 裡。
            `settings-section-body` 的 gap 是 8px（給「清單／標籤／說明」
            這種不同種類的東西用），列與列之間的接縫是 2px。
            四個選項直接放在 body 裡，就會拿到 8px——這就是「卡片之間
            間距很大」的原因，而且只有這一頁有，其他頁的列都包在清單裡。
          */}
          <div className="settings-list">
            {CARD_SHAPES.map(shape => (
              <RadioRow
                key={shape.id}
                selected={settings.cardShape === shape.id}
                onClick={() => updateSettings({cardShape: shape.id})}
                label={s[cardShapeLabelKey(shape.id)]}
              />
            ))}
          </div>
        </DetailSection>
      </Appear>

      {/* 啟動器圖標整段不放：瀏覽器不能在使用者執行時換掉已安裝的圖標，
          給一個按了沒反應的選項比沒有這個選項更糟。 */}
    </SettingsDetailScaffold>
  );
}

function cardShapeLabelKey(id: (typeof CARD_SHAPES)[number]['id']) {
  switch (id) {
    case 'rounded':
      return 'cardShapeRounded' as const;
    case 'extra-rounded':
      return 'cardShapeExtraRounded' as const;
    case 'square':
      return 'cardShapeSquare' as const;
    default:
      return 'cardShapeDefault' as const;
  }
}

// ---------------------------------------------------------------- 深色模式

export function DarkModeSettingsScreen() {
  const {settings, strings: s, updateSettings} = useApp();

  const rows = [
    {value: 'follow-system', label: s.followSystem},
    {value: 'dark', label: s.dark},
    {value: 'light', label: s.light},
  ] as const;

  return (
    <SettingsDetailScaffold title={s.darkMode} onBack={goBack}>
      <Appear>
        <div className="settings-list">
          {rows.map(row => (
            <RadioRow
              key={row.value}
              selected={settings.darkMode === row.value}
              onClick={() => updateSettings({darkMode: row.value})}
              label={row.label}
            />
          ))}
        </div>
      </Appear>
    </SettingsDetailScaffold>
  );
}

// ---------------------------------------------------------------- 排版

export function LayoutSettingsScreen() {
  const {settings, strings: s, updateSettings} = useApp();

  return (
    <SettingsDetailScaffold title={s.layout} onBack={goBack}>
      <Appear>
        <DetailSection title={s.defaultLayout}>
          {/* 這個開關管的是編輯區的書寫方向（直排 / 橫排），與首頁瀑布流無關。 */}
          <div className="settings-list">
            <RadioRow
              selected={settings.verticalLayout}
              onClick={() => updateSettings({verticalLayout: true})}
              label={s.verticalLayoutLabel}
            />
            <RadioRow
              selected={!settings.verticalLayout}
              onClick={() => updateSettings({verticalLayout: false})}
              label={s.horizontalLayout}
            />
            <ListHint>{s.layoutHint}</ListHint>
          </div>
        </DetailSection>
      </Appear>
    </SettingsDetailScaffold>
  );
}

// ---------------------------------------------------------------- 語言

export function LanguageSettingsScreen() {
  const {settings, strings: s, updateSettings} = useApp();
  const native = systemDefault().nativeName;

  return (
    <SettingsDetailScaffold title={s.language} onBack={goBack}>
      <Appear>
        <div className="settings-list">
          {APP_LANGUAGES.map(option => {
            const selected = settings.language === option.tag;
            const isSystem = option.tag === 'system';
            return (
              <RadioRow
                key={option.tag}
                selected={selected}
                onClick={() => updateSettings({language: option.tag})}
                label={
                  isSystem ? (
                    <span className="settings-two-line">
                      <span>{s.languageFollowSystem}</span>
                      {/* 「跟隨系統」不講清楚跟到哪一種語言，使用者只能靠猜。 */}
                      <span className="t-body-small settings-note">
                        {s.languageFollowSystemHint(native)}
                      </span>
                    </span>
                  ) : (
                    option.nativeName
                  )
                }
              />
            );
          })}
        </div>
      </Appear>
    </SettingsDetailScaffold>
  );
}

// ---------------------------------------------------------------- 字型

export function FontSettingsScreen() {
  const {settings, strings: s, updateSettings} = useApp();
  const [fonts, setFonts] = useState<FontEntry[]>([]);
  const [pendingDelete, setPendingDelete] = useState<FontEntry | null>(null);
  const [busy, setBusy] = useState(false);
  const fileInput = useRef<HTMLInputElement | null>(null);

  const refresh = useCallback(async () => {
    try {
      const mod = await loadDataModule<FontsModule>('fonts');
      setFonts(await mod.listFonts());
    } catch {
      setFonts([]); // 沒有字型模組就是空清單，畫面照樣能用
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  const importFont = async (file: File) => {
    setBusy(true);
    try {
      const mod = await loadDataModule<FontsModule>('fonts');
      await mod.importFont(file);
      await refresh();
    } catch {
      // 匯入失敗不彈窗，維持既有清單即可：檔案本身有問題時，
      // 使用者換一個檔案比讀一段錯誤訊息更直接。
    } finally {
      setBusy(false);
    }
  };

  const confirmDelete = async () => {
    const target = pendingDelete;
    if (!target) return;
    setPendingDelete(null);
    try {
      const mod = await loadDataModule<FontsModule>('fonts');
      await mod.deleteFont(target.id);
      // 刪掉的正是預設字型時要一起退回系統字體，否則設定會指向不存在的字型。
      const patch: {noteFont?: string; readerFont?: string} = {};
      if (settings.noteFont === target.id) patch.noteFont = 'system';
      if (settings.readerFont === target.id) patch.readerFont = 'system';
      if (Object.keys(patch).length > 0) updateSettings(patch);
      await refresh();
    } catch {
      /* 刪不掉就維持原狀 */
    }
  };

  /**
   * 預設字型（編輯區 / 閱讀區共用）。
   *
   * 兩個區塊長得一模一樣、只差寫進哪個欄位，所以拉成一個閉包而不是抄兩份；
   * 抄兩份的代價是「以後修一處忘了另一處」。
   */
  const fontPicker = (value: string, field: 'noteFont' | 'readerFont') => (
    <div className="settings-list">
      <RadioRow
        selected={value === 'system'}
        onClick={() => updateSettings({[field]: 'system'})}
        label={s.systemFont}
      />
      {fonts.map(font => (
        <RadioRow
          key={font.id}
          selected={value === font.id}
          onClick={() => updateSettings({[field]: font.id})}
          label={
            <span style={{fontFamily: fontStack(font.id)}}>{font.name}</span>
          }
        />
      ))}
    </div>
  );

  return (
    <SettingsDetailScaffold title={s.font} onBack={goBack}>
      <Appear>
        <DetailSection title={s.fontLibrary}>
          {fonts.length === 0 ? (
            <EmptyState text={s.fontEmpty} hint={s.fontImportHint} />
          ) : (
            <div className="settings-list">
              {fonts.map(font => (
                <div key={font.id} className="settings-font-row">
                  {/* 名字用字型自己顯示，才看得出這個字型長什麼樣。 */}
                  <span
                    className="t-title-medium settings-font-name"
                    style={{fontFamily: fontStack(font.id)}}
                  >
                    {font.name}
                  </span>
                  <span className="t-body-small settings-font-meta">
                    {`${font.name} · ${Math.round(font.size / 1024)} KB`}
                  </span>
                  <IconButton
                    icon="delete"
                    label={s.delete}
                    size={20}
                    onClick={() => setPendingDelete(font)}
                  />
                </div>
              ))}
            </div>
          )}

          <div className="settings-font-actions">
            <Button
              variant="filled"
              icon="add"
              disabled={busy}
              onClick={() => fileInput.current?.click()}
            >
              {s.fontImport}
            </Button>
            <span className="t-body-small settings-note">
              {s.fontImportHint}
            </span>
          </div>

          {/* 真正的檔案選擇器藏起來，由上面的 M3 按鈕代按；原生 input 在深色主題下很難看。 */}
          <input
            ref={fileInput}
            type="file"
            accept=".ttf,.otf,font/ttf,font/otf"
            className="settings-file-input"
            onChange={event => {
              const file = event.target.files?.[0];
              event.target.value = ''; // 允許連續選同一個檔案
              if (file) void importFont(file);
            }}
          />
        </DetailSection>
      </Appear>

      <Appear>
        <DetailSection title={s.fontDefaultEdit}>
          {fontPicker(settings.noteFont, 'noteFont')}
        </DetailSection>
      </Appear>

      <Appear>
        <DetailSection title={s.fontDefaultReader}>
          {fontPicker(settings.readerFont, 'readerFont')}
        </DetailSection>
      </Appear>

      <Dialog
        open={pendingDelete !== null}
        onClose={() => setPendingDelete(null)}
        title={s.fontDeleteTitle}
        actions={
          <>
            <Button variant="text" onClick={() => setPendingDelete(null)}>
              {s.cancel}
            </Button>
            <Button variant="text" onClick={() => void confirmDelete()}>
              <span className="settings-danger-text">{s.delete}</span>
            </Button>
          </>
        }
      >
        {s.fontDeleteMessage(pendingDelete?.name ?? '')}
      </Dialog>
    </SettingsDetailScaffold>
  );
}

/** 字型模組註冊的 family 名稱固定是 `DocBoxFont_<id>`，這裡只負責組字串。 */
function fontStack(id: string): string {
  return `DocBoxFont_${id}, sans-serif`;
}

// ---------------------------------------------------------------- 底紙

export function NoteBackgroundSettingsScreen() {
  const {settings, strings: s, updateSettings} = useApp();
  const [images, setImages] = useState<BackgroundEntry[]>([]);
  const [pendingDelete, setPendingDelete] = useState<BackgroundEntry | null>(
    null,
  );
  const [busy, setBusy] = useState(false);
  const fileInput = useRef<HTMLInputElement | null>(null);

  const refresh = useCallback(async () => {
    try {
      const mod = await loadDataModule<BackgroundsModule>('backgrounds');
      setImages(await mod.listBackgrounds());
    } catch {
      setImages([]);
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  const importImage = async (file: File) => {
    setBusy(true);
    try {
      const mod = await loadDataModule<BackgroundsModule>('backgrounds');
      await mod.importBackgroundImage(file);
      await refresh();
    } catch {
      /* 失敗就維持原清單 */
    } finally {
      setBusy(false);
    }
  };

  const confirmDelete = async () => {
    const target = pendingDelete;
    if (!target) return;
    setPendingDelete(null);
    try {
      const mod = await loadDataModule<BackgroundsModule>('backgrounds');
      await mod.deleteBackground(target.id);
      // 刪掉的正是目前用的底紙時要退回預設，否則設定指向不存在的圖。
      if (settings.noteBackground === target.id)
        updateSettings({noteBackground: ''});
      await refresh();
    } catch {
      /* 刪不掉就維持原狀 */
    }
  };

  const pickSolid = (preset: NoteBackground) => {
    // 固體色與圖片互斥：選固體色就清掉圖片路徑，否則圖片會蓋過色票。
    updateSettings({noteBackgroundPreset: preset, noteBackground: ''});
  };

  return (
    <SettingsDetailScaffold title={s.noteBackgroundPage} onBack={goBack}>
      <Appear>
        <DetailSection title={s.noteBackgroundDefault}>
          <div className="settings-list">
            <RadioRow
              selected={
                settings.noteBackgroundPreset === 'default' &&
                !settings.noteBackground
              }
              onClick={() =>
                updateSettings({
                  noteBackgroundPreset: 'default',
                  noteBackground: '',
                })
              }
              label={s.noteBackgroundDefault}
            />
          </div>
        </DetailSection>
      </Appear>

      <Appear>
        <DetailSection title={s.noteBackgroundColor}>
          <div className="settings-swatch-row">
            {NOTE_BACKGROUNDS.filter(preset => preset !== 'default').map(
              preset => (
                <button
                  key={preset}
                  type="button"
                  className={`settings-paper-swatch ${settings.noteBackgroundPreset === preset ? 'selected' : ''}`.trim()}
                  data-paper={preset}
                  onClick={() => pickSolid(preset)}
                >
                  <span className="t-body-small settings-paper-label">
                    {s[presetLabelKey(preset)]}
                  </span>
                </button>
              ),
            )}
          </div>
        </DetailSection>
      </Appear>

      <Appear>
        <DetailSection title={s.noteBackground}>
          {images.length === 0 ? (
            <EmptyState
              text={s.noteBackgroundEmpty}
              hint={s.noteBackgroundImport}
            />
          ) : (
            <div className="settings-image-grid">
              {images.map(image => (
                <div
                  key={image.id}
                  className={`settings-image-cell ${settings.noteBackground === image.id ? 'selected' : ''}`.trim()}
                >
                  <button
                    type="button"
                    className="settings-image-pick"
                    onClick={() =>
                      // 選圖片時把固體色退回預設，兩者互斥。
                      updateSettings({
                        noteBackground: image.id,
                        noteBackgroundPreset: 'default',
                      })
                    }
                  >
                    <img src={image.url} alt={image.name} />
                  </button>
                  <IconButton
                    icon="delete"
                    label={s.delete}
                    size={18}
                    onClick={() => setPendingDelete(image)}
                  />
                </div>
              ))}
            </div>
          )}

          <div className="settings-font-actions">
            <Button
              variant="filled"
              icon="add"
              disabled={busy}
              onClick={() => fileInput.current?.click()}
            >
              {s.noteBackgroundImport}
            </Button>
          </div>

          <input
            ref={fileInput}
            type="file"
            accept="image/*"
            className="settings-file-input"
            onChange={event => {
              const file = event.target.files?.[0];
              event.target.value = '';
              if (file) void importImage(file);
            }}
          />
        </DetailSection>
      </Appear>

      <Appear>
        <DetailSection title={s.noteBackgroundInk}>
          <div className="settings-list">
            {INK_ROWS.map(row => (
              <RadioRow
                key={row.value}
                selected={settings.noteBackgroundInk === row.value}
                onClick={() => updateSettings({noteBackgroundInk: row.value})}
                label={s[row.labelKey]}
              />
            ))}
            <ListHint>{s.noteBackgroundInkHint}</ListHint>
          </div>
        </DetailSection>
      </Appear>

      <Dialog
        open={pendingDelete !== null}
        onClose={() => setPendingDelete(null)}
        title={s.noteBackgroundDeleteTitle}
        actions={
          <>
            <Button variant="text" onClick={() => setPendingDelete(null)}>
              {s.cancel}
            </Button>
            <Button variant="text" onClick={() => void confirmDelete()}>
              <span className="settings-danger-text">{s.delete}</span>
            </Button>
          </>
        }
      >
        {s.noteBackgroundDeleteMessage(pendingDelete?.name ?? '')}
      </Dialog>
    </SettingsDetailScaffold>
  );
}

const INK_ROWS = [
  {value: 'auto', labelKey: 'noteBackgroundInkAuto'},
  {value: 'dark', labelKey: 'noteBackgroundInkDark'},
  {value: 'light', labelKey: 'noteBackgroundInkLight'},
] as const satisfies ReadonlyArray<{
  value: NoteBackgroundInk;
  labelKey: string;
}>;

function presetLabelKey(preset: NoteBackground) {
  switch (preset) {
    case 'rice':
      return 'backdropRice' as const;
    case 'cream':
      return 'backdropCream' as const;
    case 'mint':
      return 'backdropMint' as const;
    case 'sky':
      return 'backdropSky' as const;
    case 'rose':
      return 'backdropRose' as const;
    case 'graphite':
      return 'backdropGraphite' as const;
    case 'ink':
      return 'backdropInk' as const;
    default:
      return 'backdropDefault' as const;
  }
}

// ---------------------------------------------------------------- 名片

/** 名片子開關的順序與欄位，Android 的 `ExportCardSection` 就是這個次序。 */
const CARD_TOGGLES = [
  {value: 'avatar', labelKey: 'cardAvatar', settingsKey: 'cardShowAvatar'},
  {
    value: 'nickname',
    labelKey: 'cardNickname',
    settingsKey: 'cardShowNickname',
  },
  {value: 'email', labelKey: 'cardEmail', settingsKey: 'cardShowEmail'},
  {value: 'github', labelKey: 'cardGithub', settingsKey: 'cardShowGithub'},
] as const satisfies ReadonlyArray<{
  value: string;
  labelKey: 'cardAvatar' | 'cardNickname' | 'cardEmail' | 'cardGithub';
  settingsKey:
    'cardShowAvatar' | 'cardShowNickname' | 'cardShowEmail' | 'cardShowGithub';
}>;

/**
 * 個人名片設定。
 *
 * 對應 Android 匯出面板裡的 `ExportCardSection`。那一區只在「分享／匯出」
 * 彈層裡出現，所以搬到網頁版時給它一個獨立子頁面——設定頁的好處是可以慢慢調，
 * 分享當下反而沒空研究每個開關。
 *
 * 三條規則照抄 Android，因為它們都是「為什麼」而不只是「長什麼樣」：
 * 1. 主開關關掉時，子開關**變灰而不是消失**。藏起來會讓使用者以為設定掉了，
 *    而且重新打開時版面會跳一下。
 * 2. 資料缺哪一欄，那一列就停用：勾了一個印不出來的欄位等於騙人。
 * 3. 全部關掉時要講 `cardAllOff`，沒填過個人資料時要講 `cardNotSet`——
 *    這兩種「名片是空的」原因完全不同，使用者該做的事也不一樣。
 */
export function CardSettingsScreen() {
  const {settings, strings: s, updateSettings, profile} = useApp();

  const hasNickname = profile.nickname.trim() !== '';
  const hasEmail = profile.email.trim() !== '';
  const hasGithub = profile.github.trim() !== '';
  const hasAvatar = profile.avatarDataUrl.trim() !== '';
  // 一個欄位都沒有 = 沒有名片可附，主開關本身要停用，而不是讓使用者勾出一片空白。
  const hasAny = hasNickname || hasEmail || hasGithub;

  // 頭像只在圖片格式吃得到（Markdown／純文字沒有「圖」這個概念），
  // 這一列的可選性跟其他三欄不同，所以用表格描述而不是複製四段 JSX。
  const available: Record<(typeof CARD_TOGGLES)[number]['value'], boolean> = {
    avatar: hasAvatar,
    nickname: hasNickname,
    email: hasEmail,
    github: hasGithub,
  };

  const master = settings.cardEnabled && hasAny;

  /**
   * 名片實際會印出來的文字行。
   *
   * 只有暱稱／信箱／GitHub 三欄會變成文字；頭像在 Android 是走另一條
   * `avatarPath`，刻意不算進 `lines`。所以「名片是空的」判定要照這個定義走，
   * 否則「只勾頭像」會被說成有名片，而匯出的純文字檔裡其實什麼都沒有。
   */
  const textLines = [
    settings.cardShowNickname ? profile.nickname.trim() : '',
    settings.cardShowEmail ? profile.email.trim() : '',
    settings.cardShowGithub ? profile.github.trim() : '',
  ].filter(Boolean);

  // 摘要句的優先序與 Android `ExportCardSection` 的 `when` 完全相同：
  // 先講「沒設定」，再講「全關」，最後才講「這次不附」——講錯順序會讓使用者找錯問題。
  const summary = !hasAny
    ? s.cardNotSet
    : textLines.length === 0
      ? s.cardAllOff
      : !settings.cardEnabled
        ? s.cardNotAttached
        : textLines.join(' · ');

  return (
    <SettingsDetailScaffold title={s.cardSectionTitle} onBack={goBack}>
      {/*
        整頁只用一組 `DetailSection`，因為 Android 的 `ExportCardSection` 就是
        一個 Column：最上面一列總開關，底下的位置與四個子開關都掛在同一個區塊裡。
        拆成三段標題會讓「這些都是同一張名片」變得不明顯，而且 `cardSectionTitle`
        會在畫面上重複出現三次。

        外層 `.settings-card` 只是給 settings.css 的折行規則掛靠用，沒有其他樣式。
      */}
      <Appear>
        <div className="settings-card">
          <DetailSection title={s.cardSectionTitle}>
            <div className="settings-list">
              <div
                className={`settings-toggle-row ${hasAny ? '' : 'disabled'}`.trim()}
                role="switch"
                aria-checked={settings.cardEnabled}
                aria-disabled={!hasAny}
                tabIndex={hasAny ? 0 : -1}
                onClick={() => {
                  if (hasAny)
                    updateSettings({cardEnabled: !settings.cardEnabled});
                }}
                onKeyDown={event => {
                  if ((event.key === 'Enter' || event.key === ' ') && hasAny) {
                    event.preventDefault();
                    updateSettings({cardEnabled: !settings.cardEnabled});
                  }
                }}
              >
                <Icon
                  name="person"
                  size={20}
                  className="settings-toggle-icon"
                />
                <div className="settings-toggle-text">
                  <div className="t-title-medium">{s.cardSectionTitle}</div>
                  <div className="t-body-small settings-note">{summary}</div>
                </div>
                {/* 開關只負責顯示；整列才是點擊目標，否則一次點擊會切兩次。 */}
                <Switch checked={settings.cardEnabled} disabled={!hasAny} />
              </div>
            </div>

            {/*
              位置：Android 用 ButtonGroup 的兩顆 toggle，這裡用同一種單選列。

              標籤與兩列包在同一個 `.settings-list` 裡再交給 section：
              形狀規則是「清單的第一列拿外角、最後一列拿下外角」，
              中間夾一層說明文字不會影響；但如果說明文字與列**並排**
              放在同一個 flex 容器裡，`:first-child` / `:last-child`
              就會指到說明文字，首尾列的圓角永遠不會生效
              （實測名片頁第一列 28、下面四列全是 4）。
            */}
            <div className="t-body-medium card-position-label">
              {s.cardPositionLabel}
            </div>
            <div className="settings-list">
              <RadioRow
                selected={settings.cardPosition === 'before'}
                onClick={() => updateSettings({cardPosition: 'before'})}
                label={s.cardPositionBefore}
                disabled={!master}
              />
              <RadioRow
                selected={settings.cardPosition === 'after'}
                onClick={() => updateSettings({cardPosition: 'after'})}
                label={s.cardPositionAfter}
                disabled={!master}
              />
              <ListHint>{s.cardVerticalNote}</ListHint>
            </div>
            <div className="settings-list">
              {CARD_TOGGLES.map(toggle => {
                const checked = settings[toggle.settingsKey];
                // 主開關關掉 → 整組停用；某一欄沒填 → 只有那一列停用。
                // 「停用但不隱藏」是刻意的：藏起來會被讀成設定掉了。
                const disabled = !master || !available[toggle.value];
                return (
                  <div
                    key={toggle.value}
                    className={`settings-toggle-row ${disabled ? 'disabled' : ''}`.trim()}
                    role="switch"
                    aria-checked={checked}
                    aria-disabled={disabled}
                    tabIndex={disabled ? -1 : 0}
                    onClick={() => {
                      if (!disabled)
                        updateSettings({[toggle.settingsKey]: !checked});
                    }}
                    onKeyDown={event => {
                      if (
                        (event.key === 'Enter' || event.key === ' ') &&
                        !disabled
                      ) {
                        event.preventDefault();
                        updateSettings({[toggle.settingsKey]: !checked});
                      }
                    }}
                  >
                    <Icon
                      name={optionIcon(toggle.value)}
                      size={20}
                      className="settings-toggle-icon"
                    />
                    <div className="settings-toggle-text">
                      <div className="t-title-medium">{s[toggle.labelKey]}</div>
                      {toggle.value === 'avatar' ? (
                        <div className="t-body-small settings-note">
                          {s.cardAvatarHint}
                        </div>
                      ) : null}
                    </div>
                    <Switch checked={checked} disabled={disabled} />
                  </div>
                );
              })}
            </div>
          </DetailSection>
        </div>
      </Appear>
    </SettingsDetailScaffold>
  );
}

/** 名片四欄的圖示。名字都已經在 `IconName` 裡，不必另外補字型子集。 */
function optionIcon(value: (typeof CARD_TOGGLES)[number]['value']) {
  switch (value) {
    case 'avatar':
      return 'person' as const;
    case 'nickname':
      return 'edit_note' as const;
    case 'email':
      return 'mail' as const;
    default:
      return 'link' as const;
  }
}

// ---------------------------------------------------------------- 辭書

/** 內建六部辭書的 id 與顯示名字串鍵。 */
const BUILTIN_KINDS = [
  {kind: 'en-zh', nameKey: 'dictionaryBuiltinEnZh'},
  {kind: 'en-en', nameKey: 'dictionaryBuiltinEnEn'},
  {kind: 'fr-zh', nameKey: 'dictionaryBuiltinFrZh'},
  {kind: 'zh-zh', nameKey: 'dictionaryBuiltinZhZh'},
  {kind: 'zh-en', nameKey: 'dictionaryBuiltinZhEn'},
  {kind: 'zh-fr', nameKey: 'dictionaryBuiltinZhFr'},
] as const satisfies ReadonlyArray<{
  kind: DictionaryKind;
  nameKey:
    | 'dictionaryBuiltinEnZh'
    | 'dictionaryBuiltinEnEn'
    | 'dictionaryBuiltinFrZh'
    | 'dictionaryBuiltinZhZh'
    | 'dictionaryBuiltinZhEn'
    | 'dictionaryBuiltinZhFr';
}>;

/** 分類 id → 顯示名字串鍵。 */
const KIND_LABEL_KEYS = {
  'en-zh': 'dictionaryKindEnZh',
  'en-en': 'dictionaryKindEnEn',
  'fr-zh': 'dictionaryKindFrZh',
  'zh-zh': 'dictionaryKindZhZh',
  'zh-en': 'dictionaryKindZhEn',
  'zh-fr': 'dictionaryKindZhFr',
} as const satisfies Record<DictionaryKind, string>;

/**
 * 詞庫管理。
 *
 * 對應 Android 的 `DictionarySettingsScreen`，但**不**內建那六部辭書：
 * 它們是約 98 MB 的 `DXDC01` 二進位包，塞進 PWA 的安裝包等於讓首頁多等好幾十秒，
 * 換來一個大部分人一個月用不到兩次的功能。所以這一頁照實分成兩半——
 *
 * - 「內建」清單照列（介面上一部都不缺），但每一列都寫明這個網頁版沒有附。
 * - 「已匯入」才是真的：使用者自己做的 JSON／TSV／CSV 辭書會存進
 *   `localStorage`（見 `data/dictionary.ts`），可以刪、可以重匯。
 *
 * StarDict 與 CC-CEDICT 的 .u8 原檔也不收：解析它們要一整套索引與壓縮處理，
 * 在瀏覽器裡重寫一份只會得到半成品，那比明講「做不到」更糟。
 */
export function DictionarySettingsScreen() {
  const {strings: s} = useApp();
  const showSnackbar = useSnackbar();
  const [imported, setImported] = useState<UserDictionaryMeta[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [kindPickerOpen, setKindPickerOpen] = useState(false);
  const [pendingDelete, setPendingDelete] = useState<UserDictionaryMeta | null>(
    null,
  );
  const fileInput = useRef<HTMLInputElement | null>(null);
  // 檔案裡沒寫 kind 時用這個；有寫則以檔案為準（見 importDictionaryFile）。
  const [importKind, setImportKind] = useState<DictionaryKind>('en-zh');

  const refresh = useCallback(async () => {
    try {
      const mod = await loadDataModule<DictionaryModule>('dictionary');
      setImported(await mod.listDictionaries());
    } catch {
      // 沒有辭書模組就當作還沒匯入過，畫面照樣可用。
      setImported([]);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  const importFile = async (file: File) => {
    setBusy(true);
    try {
      const mod = await loadDataModule<DictionaryModule>('dictionary');
      const meta = await mod.importDictionaryFile(file, importKind);
      showSnackbar(s.dictionaryImportedDone(meta.name));
      await refresh();
    } catch (error) {
      // 解析錯誤有自己的字串（格式不對、太巨大、JSON 壞掉…），
      // 直接顯示比一律說「匯入失敗」有用得多。
      showSnackbar(dictionaryErrorText(s, dictionaryErrorCodeOf(error)));
    } finally {
      setBusy(false);
    }
  };

  const confirmDelete = async () => {
    const target = pendingDelete;
    if (!target) return;
    setPendingDelete(null);
    try {
      const mod = await loadDataModule<DictionaryModule>('dictionary');
      await mod.deleteDictionary(target.id);
      await refresh();
    } catch {
      /* 刪不掉就維持原狀 */
    }
  };

  /**
   * 選完分類就直接開檔案選擇器，不再多一顆「確定」——與 Android 一致。
   *
   * 分類先寫進 state 才開選檔：`file` 是非同步來的，等它回來時 state 已經是
   * 使用者剛點的那一類了。用 `useRef` 的話畫面不會重繪，「已選中」的那一列
   * 看起來永遠停在第一次選的那類。
   */
  const pickFileFor = (kind: DictionaryKind) => {
    setImportKind(kind);
    setKindPickerOpen(false);
    fileInput.current?.click();
  };

  // 「這個版本沒有內建」寫在每一列：名稱再漂亮，查不到詞就是假的。
  // 這兩個鍵是 PWA 版新增的（Android 沒有這段，因為它真的有內建）。
  const notBundled = s.dictionaryNotBundled;

  const builtinRows = BUILTIN_KINDS.map(item => ({
    icon: 'menu_book',
    title: s[item.nameKey],
    // 副標是「分類 · 未內建」。那句話寫在每一列而不是只藏進說明區，
    // 才不會有人匯入失敗時以為是自己操作錯了。
    subtitle: `${s[KIND_LABEL_KEYS[item.kind]]} · ${notBundled}`,
    showChevron: false,
    // 內建辭書不能點也不能刪：**不給 onClick** 就自然不可點（`SegmentedListGroup`
    // 只對有 onClick 的列掛 `clickable` 與 tabIndex）。
    //
    // 刻意不寫 `enabled: false`：那會套上 `.disabled { opacity: .38 }` 把整列變淡，
    // Android 對這兩組列用的是 `dimWhenDisabled = false`——變淡會被讀成「以後可以用」，
    // 但這裡的事實是「這個版本沒有」。
  }));

  const importedRows = imported.map(item => ({
    icon: 'menu_book',
    title: item.name,
    subtitle: `${s[KIND_LABEL_KEYS[item.kind]]} · ${s.dictionaryEntries(item.entryCount)}`,
    showChevron: false,
    // 點列不做任何事（同樣不給 onClick）；刪除是右邊那顆獨立按鈕，與 Android 相同，
    // 也同樣不變淡，否則書名會淡到看不清。
    trailing: (
      <IconButton
        icon="delete"
        label={s.delete}
        size={20}
        className="settings-danger-text"
        onClick={() => setPendingDelete(item)}
      />
    ),
  }));

  return (
    <SettingsDetailScaffold title={s.dictionaries} onBack={goBack}>
      <Appear>
        <DetailSection title={s.dictionaryBuiltin}>
          <SegmentedListGroup
            className="settings-dict-list"
            rows={builtinRows}
            hint={s.dictionaryNotBundledHint}
          />
        </DetailSection>
      </Appear>

      <Appear>
        <DetailSection title={s.dictionaryImported}>
          {loading ? (
            <div className="settings-font-actions">
              <Spinner size={20} />
              <span className="t-body-medium settings-note">
                {s.dictionaryLoading}
              </span>
            </div>
          ) : imported.length === 0 ? (
            <EmptyState
              text={s.dictionaryEmpty}
              hint={s.dictionaryImportHint}
            />
          ) : (
            <SegmentedListGroup
              className="settings-dict-list"
              rows={importedRows}
            />
          )}

          <div className="settings-font-actions">
            <Button
              variant="filled"
              icon="add"
              disabled={busy}
              onClick={() => setKindPickerOpen(true)}
            >
              {busy ? s.dictionaryImporting : s.dictionaryImport}
            </Button>
          </div>

          <input
            ref={fileInput}
            type="file"
            accept=".json,.txt,.tsv,.csv,.u8,application/json,text/plain,text/csv"
            className="settings-file-input"
            onChange={event => {
              const file = event.target.files?.[0];
              event.target.value = '';
              if (file) void importFile(file);
            }}
          />
        </DetailSection>
      </Appear>

      {/*
        分類選擇。Android 也是先彈一層「這本辭書屬於哪一類」，選完才開檔案選擇器；
        檔案裡寫了 kind 時仍以檔案為準，這個選擇只是預設值。
      */}
      <Dialog
        open={kindPickerOpen}
        onClose={() => setKindPickerOpen(false)}
        title={s.dictionaryImportPickKind}
        actions={
          <Button variant="text" onClick={() => setKindPickerOpen(false)}>
            {s.cancel}
          </Button>
        }
      >
        <div className="settings-list">
          {DICTIONARY_KINDS.map(kind => (
            // `RadioRow` 會吞掉「已選中」那一列的點擊，但這裡每一列都是一個動作
            // （選分類 → 開檔案選擇器），所以外層補一個處理，讓已選中的那列也能再按。
            <div
              key={kind}
              onClick={() => {
                if (importKind === kind) pickFileFor(kind);
              }}
            >
              <RadioRow
                selected={importKind === kind}
                onClick={() => pickFileFor(kind)}
                label={s[KIND_LABEL_KEYS[kind]]}
              />
            </div>
          ))}
        </div>
      </Dialog>

      <Dialog
        open={pendingDelete !== null}
        onClose={() => setPendingDelete(null)}
        title={s.dictionaryDeleteTitle}
        actions={
          <>
            <Button variant="text" onClick={() => setPendingDelete(null)}>
              {s.cancel}
            </Button>
            <Button variant="text" onClick={() => void confirmDelete()}>
              <span className="settings-danger-text">{s.delete}</span>
            </Button>
          </>
        }
      >
        {s.dictionaryDeleteBody(pendingDelete?.name ?? '')}
      </Dialog>
    </SettingsDetailScaffold>
  );
}

/**
 * 從丟出來的東西裡取出錯誤碼。
 *
 * 不用 `instanceof DictionaryError`：資料模組是走 `import.meta.glob` 動態載入的，
 * 萬一它被拆到另一個 chunk，兩邊會拿到不同的類別物件，`instanceof` 就會失準而
 * 把所有錯誤都說成「讀不到」。看 `code` 這個欄位反而穩定。
 */
function dictionaryErrorCodeOf(error: unknown): DictionaryErrorCode {
  if (typeof error === 'object' && error !== null && 'code' in error) {
    const code = (error as {code?: unknown}).code;
    if (typeof code === 'string') return code as DictionaryErrorCode;
  }
  return 'unreadable';
}

/** 解析錯誤碼 → 既有的 `dictErr*` 字串。沒有對應的就退回「讀不到」。 */
function dictionaryErrorText(s: Strings, code: DictionaryErrorCode): string {
  switch (code) {
    case 'empty':
      return s.dictErrEmpty;
    case 'unsupported':
      return s.dictErrUnsupported;
    case 'bad-json':
      return s.dictErrBadJson;
    case 'no-entries':
      return s.dictErrNoEntries;
    case 'too-large':
      return s.dictErrTooLarge;
    case 'store':
      return s.dictErrStore;
    default:
      return s.dictErrUnreadable;
  }
}

// ---------------------------------------------------------------- 統計

export function StatsSettingsScreen() {
  const {settings, strings: s, updateSettings} = useApp();
  const [confirmOpen, setConfirmOpen] = useState(false);

  const master = settings.statsEnabled;

  // 四個子開關在主開關關閉時「變灰但不隱藏」：直接藏起來會讓使用者以為那些選項消失，
  // 而且重新打開主開關時版面會跳動。
  const rows: Array<{
    icon: string;
    title: string;
    subtitle?: string;
    checked: boolean;
    disabled: boolean;
    onToggle: () => void;
  }> = [
    {
      icon: 'bar_chart',
      title: s.statsEnabledLabel,
      subtitle: s.statsEnabledSummary,
      checked: settings.statsEnabled,
      disabled: false,
      onToggle: () => updateSettings({statsEnabled: !settings.statsEnabled}),
    },
    {
      icon: 'schedule',
      title: s.statsTrackReading,
      subtitle: s.statsTrackReadingSummary,
      checked: settings.statsTrackReading,
      disabled: !master,
      onToggle: () =>
        updateSettings({statsTrackReading: !settings.statsTrackReading}),
    },
    {
      icon: 'edit_note',
      title: s.statsTrackDocuments,
      subtitle: s.statsTrackDocumentsSummary,
      checked: settings.statsTrackDocuments,
      disabled: !master,
      onToggle: () =>
        updateSettings({statsTrackDocuments: !settings.statsTrackDocuments}),
    },
    {
      icon: 'date_range',
      title: s.statsShowHeatmap,
      checked: settings.statsShowHeatmap,
      disabled: !master,
      onToggle: () =>
        updateSettings({statsShowHeatmap: !settings.statsShowHeatmap}),
    },
    {
      icon: 'menu_book',
      title: s.statsShowRanking,
      checked: settings.statsShowRanking,
      disabled: !master,
      onToggle: () =>
        updateSettings({statsShowRanking: !settings.statsShowRanking}),
    },
  ];

  return (
    <SettingsDetailScaffold title={s.stats} onBack={goBack}>
      <Appear>
        <div className="settings-subgroup">
          <div className="t-label-large settings-group-title">
            {s.statsSettingsTitle}
          </div>
          <div className="settings-list">
            {rows.map(row => (
              <div
                key={row.title}
                className={`settings-toggle-row ${row.disabled ? 'disabled' : ''}`.trim()}
                role="switch"
                aria-checked={row.checked}
                aria-disabled={row.disabled}
                tabIndex={row.disabled ? -1 : 0}
                onClick={() => {
                  if (!row.disabled) row.onToggle();
                }}
                onKeyDown={event => {
                  if (
                    (event.key === 'Enter' || event.key === ' ') &&
                    !row.disabled
                  ) {
                    event.preventDefault();
                    row.onToggle();
                  }
                }}
              >
                <Icon
                  name={row.icon}
                  size={20}
                  className="settings-toggle-icon"
                />
                <div className="settings-toggle-text">
                  <div className="t-title-medium">{row.title}</div>
                  {row.subtitle && (
                    <div className="t-body-small settings-note">
                      {row.subtitle}
                    </div>
                  )}
                </div>
                {/* 開關只是畫給使用者看的：整列都可點，讓開關自己也吃點擊會變成切兩次。 */}
                <Switch
                  checked={row.checked}
                  onChange={() => {}}
                  disabled={row.disabled}
                />
              </div>
            ))}
          </div>
        </div>
      </Appear>

      <Appear>
        <div className="settings-list">
          <div
            className="settings-toggle-row settings-danger-row"
            role="button"
            tabIndex={0}
            onClick={() => setConfirmOpen(true)}
            onKeyDown={event => {
              if (event.key === 'Enter' || event.key === ' ') {
                event.preventDefault();
                setConfirmOpen(true);
              }
            }}
          >
            <Icon name="delete" size={20} className="settings-toggle-icon" />
            <div className="settings-toggle-text">
              <div className="t-title-medium">{s.statsClearData}</div>
              <div className="t-body-small settings-note">
                {s.statsClearDataSummary}
              </div>
            </div>
          </div>
        </div>
      </Appear>

      <Dialog
        open={confirmOpen}
        onClose={() => setConfirmOpen(false)}
        title={s.statsClearData}
        actions={
          <>
            <Button variant="text" onClick={() => setConfirmOpen(false)}>
              {s.cancel}
            </Button>
            <Button variant="text" onClick={() => setConfirmOpen(false)}>
              {/* 破壞性操作固定用 error 色，跟其他確認鍵拉開距離。 */}
              <span className="settings-danger-text">{s.clear}</span>
            </Button>
          </>
        }
      >
        {s.statsClearDataSummary}
      </Dialog>
    </SettingsDetailScaffold>
  );
}

// ---------------------------------------------------------------- 筆記資料夾

/**
 * 筆記資料夾。
 *
 * Android 版用 SAF 讓使用者挑一個真實資料夾，筆記就是裡面的一個個 `.md`。
 * 瀏覽器的對應能力是 File System Access API，但差別必須講清楚：
 * - 權限**不能**永久保存。handle 存得下來，重開 App 後 `queryPermission()`
 *   仍是 `'prompt'`，必須由使用者在手勢裡再按一次才給。這是規範，繞不過去。
 * - 所以這一頁不能寫「已授權」，只能寫「已記住位置，需要時會再問一次」。
 * 誠實說明比假裝無縫重要——使用者從 APK 過來，期待的是「永遠免問」，
 * 做不到就要當場講，而不是等他之後發現每次都要按一下。
 */
export function FolderSettingsScreen() {
  const {strings: s, notes, upsertNote} = useApp();
  const showSnackbar = useSnackbar();
  const [info, setInfo] = useState<FolderInfo | null>(null);
  const [files, setFiles] = useState<FolderFile[]>([]);
  const [busy, setBusy] = useState(false);

  const refresh = useCallback(async () => {
    const current = await currentFolder();
    setInfo(current);
    if (current?.writable) {
      try {
        setFiles(await readFolderNotes());
      } catch {
        setFiles([]);
      }
    } else {
      setFiles([]);
    }
  }, []);

  useEffect(() => {
    void refresh().catch(() => showSnackbar(s.msgNoPersistablePermission));
  }, [refresh]);

  const pick = async () => {
    setBusy(true);
    try {
      const chosen = await chooseFolder();
      if (chosen) {
        setInfo(chosen);
        showSnackbar(chosen.label);
        await refresh();
      }
    } catch (error) {
      // 使用者按取消也會走到這裡（AbortError）；那不是錯誤，不該跳錯誤訊息。
      const name = error instanceof Error ? error.name : '';
      if (name !== 'AbortError') {
        showSnackbar(s.msgNoPersistablePermission);
      }
    } finally {
      setBusy(false);
    }
  };

  /*
   * 匯出成單一 .md 檔。
   *
   * 這段原本在 `SettingsScreen.tsx` 的一個對話框裡，那個對話框只為
   * 「這個位置不支援長期授權」而存在——拆掉對話框之後這段就沒入口了。
   * 移到這裡更合理：使用者是在「資料夾」這一頁決定筆記要放哪、
   * 以及要不要帶走。
   */
  const exportBundle = () => {
    try {
      const text = notes
        .map(
          note =>
            `# ${note.title.trim() || s.untitled}\n\n${note.content.trim()}\n`,
        )
        .join('\n---\n\n');
      const blob = new Blob([text], {type: 'text/markdown;charset=utf-8'});
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement('a');
      anchor.href = url;
      anchor.download = 'docbox-notes.md';
      document.body.appendChild(anchor);
      anchor.click();
      anchor.remove();
      // 立刻 revoke 會讓 Safari 下載到空檔案；留 10 秒足夠它開始讀 blob。
      window.setTimeout(() => URL.revokeObjectURL(url), 10_000);
    } catch (error) {
      showSnackbar(
        s.msgExportFailed(
          error instanceof Error ? error.message : String(error),
        ),
      );
    }
  };

  const exportToFolder = async () => {
    setBusy(true);
    try {
      for (const note of notes) {
        await writeFolderNote(note.title.trim() || s.untitled, note.content);
      }
      // 沒有專門的「已寫入 N 份」字串，用既有的計數字串拼；比硬塞一個中文句子好。
      showSnackbar(`${notes.length} ${s.allNotes}`);
      await refresh();
    } catch {
      showSnackbar(s.msgExportFailed(s.changeFolder));
    } finally {
      setBusy(false);
    }
  };

  const [folders, setFolders] = useState(listFolders);
  const [pending, setPending] = useState<ShelfFolder>();
  const counts = folderBookCounts();
  async function manageBooks(
    action: 'add' | 'scan' | 'remove',
    folder?: ShelfFolder,
  ) {
    setBusy(true);
    try {
      if (action === 'remove' && folder) {
        setPending(undefined);
        await removeFolder(folder.id);
        return;
      }
      const tally = folder
        ? await scanFolder(folder.id, s.libraryUntitledBook)
        : (await importFolder(s.libraryUntitledBook))?.tally;
      if (tally)
        showSnackbar(
          [
            tally.added
              ? s.librarySyncAdded(tally.added)
              : s.libraryScanNothing,
            tally.failed ? `${s.libraryImportFailed} (${tally.failed})` : '',
          ]
            .filter(Boolean)
            .join(' · '),
        );
    } catch (error) {
      showSnackbar(
        error instanceof FolderError
          ? s.libraryFolderDenied
          : s.libraryScanFailed,
      );
    } finally {
      setFolders(listFolders());
      setBusy(false);
    }
  }
  async function importNotes() {
    setBusy(true);
    try {
      const {importDocument} = await import('../data/import');
      let added = 0;
      for (const file of files) {
        const note = await importDocument(new File([file.text], file.name), '');
        if (
          notes.some(n => n.title === note.title && n.content === note.content)
        )
          continue;
        if (!(await upsertNote(note))) throw Error();
        added++;
      }
      showSnackbar(`${s.importDocument} · ${added}`);
    } catch {
      showSnackbar(s.editorSaveFailed);
    } finally {
      setBusy(false);
    }
  }
  const supported = hasDirectoryPicker();
  return (
    <SettingsDetailScaffold title={s.manageFolders} onBack={goBack}>
      <DetailSection title={s.notesFolder}>
        <SegmentedListGroup
          rows={[
            {
              icon: 'sd_card',
              title:
                info?.mode === 'native'
                  ? s.changeFolder
                  : supported
                    ? s.chooseFolder
                    : s.appStorage,
              subtitle: info?.mode === 'native' ? info.label : s.appStorage,
              enabled: supported && !busy,
              onClick: () => void pick(),
            },
            ...(info?.mode === 'native'
              ? [
                  {
                    icon: 'remove',
                    title: s.unlinkFolder,
                    enabled: !busy,
                    onClick: () =>
                      void forgetFolder()
                        .then(refresh)
                        .catch(() =>
                          showSnackbar(s.msgNoPersistablePermission),
                        ),
                  },
                ]
              : []),
            ...(files.length
              ? [
                  {
                    icon: 'description',
                    title: s.importDocument,
                    subtitle: `${files.length}`,
                    enabled: !busy,
                    onClick: () => void importNotes(),
                  },
                ]
              : []),
            ...(notes.length && info?.mode === 'native'
              ? [
                  {
                    icon: 'save_alt',
                    title: s.export,
                    subtitle: `${info.label} · ${notes.length}`,
                    enabled: !busy,
                    onClick: () => void exportToFolder(),
                  },
                ]
              : []),
            ...(notes.length
              ? [
                  {
                    icon: 'download',
                    title: s.export,
                    subtitle: 'docbox-notes.md',
                    enabled: !busy,
                    onClick: exportBundle,
                  },
                ]
              : []),
          ]}
          hint={supported ? s.folderExplainNative : s.folderExplainFallback}
        />
      </DetailSection>
      <DetailSection title={s.booksFolder}>
        <SegmentedListGroup
          rows={[
            ...folders.map(folder => ({
              icon: 'folder_open',
              title: folder.name || s.libraryFolderFallback,
              subtitle: s.libraryFolderBooks(counts[folder.id] ?? 0),
              showChevron: false,
              trailing: (
                <>
                  {folder.persistent && (
                    <IconButton
                      icon="refresh"
                      label={`${s.libraryScan} · ${folder.name}`}
                      disabled={busy}
                      onClick={() => void manageBooks('scan', folder)}
                    />
                  )}
                  <IconButton
                    icon="delete"
                    label={`${s.unlinkFolder} · ${folder.name}`}
                    disabled={busy}
                    onClick={() => setPending(folder)}
                  />
                </>
              ),
            })),
            {
              icon: 'folder_open',
              title: s.libraryNewFolder,
              enabled: !busy,
              onClick: () => void manageBooks('add'),
            },
          ]}
          hint={s.libraryScanHint}
        />
        {busy && <BookLoading label={s.dictionaryImporting} />}
      </DetailSection>
      <Dialog
        open={!!pending}
        title={pending?.name || s.libraryFolderFallback}
        onClose={() => setPending(undefined)}
        actions={
          <>
            <Button variant="text" onClick={() => setPending(undefined)}>
              {s.cancel}
            </Button>
            <Button
              variant="text"
              onClick={() => void manageBooks('remove', pending)}
            >
              {s.unlinkFolder}
            </Button>
          </>
        }
      >
        {s.libraryRemoveFolderHint}
      </Dialog>
      {files.length > 0 && (
        <DetailSection title={info?.label ?? s.notesFolder}>
          <div className="settings-file-list">
            {files.map(file => (
              <div key={file.name} className="settings-file-row">
                <Icon name="description" size={20} />
                <span className="t-body-medium">{file.name}</span>
                <span className="t-label-small settings-file-size">{`${file.text.length}`}</span>
              </div>
            ))}
          </div>
        </DetailSection>
      )}
    </SettingsDetailScaffold>
  );
}
