import {ReadingOptions} from './ReadingOptions';
import {labels} from '../sources/labels';
/**
 * 設定總覽。
 *
 * 對應 Android 的 `ui/screen/SettingsScreen.kt`。版面照舊：每一組是一張
 * `SegmentedListGroup`，第一列圓角大、中間小，換到手機上也還認得出「這是設定」。
 */

import {useEffect, useState} from 'react';

import {
  APP_LANGUAGES,
  systemDefaultLanguage,
  type NoteBackground,
} from '../settings/model';
import {UpdateSection} from './UpdateSection';
import {goBack, navigate} from '../shell';
import {useApp} from '../state/app';
import {ContentMaxWidthSettings} from '../theme/tokens';
import {
  Appear,
  Constrained,
  ListHint,
  RadioRow,
  Switch,
  SegmentedListGroup,
  Spinner,
  TopAppBar,
  useSnackbar,
} from '../ui/components';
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
}

interface BooksModule {
  rescanLibrary: () => unknown;
}

/**
 * 以 `import.meta.glob` 載入「可能還不存在」的資料模組。
 *
 * 為什麼不用 `await import('../data/books')`：TypeScript 對不存在的模組會直接
 * TS2307，try/catch 攔不到編譯期錯誤（`EditorScreen` 以外的檔案就是這樣掛的）。
 * glob 只在編譯時列出真正存在的檔案，因此模組缺席時這裡丟錯、畫面顯示失敗訊息；
 * 等 `src/data/books.ts` 出現，這個 glob 會自動把它收進來，不必改任何一行。
 */
const DATA_MODULES = import.meta.glob('../data/*.ts');

async function loadDataModule<T>(name: string): Promise<T> {
  const loader = DATA_MODULES[`../data/${name}.ts`];
  if (!loader) throw new Error(`missing data module: ${name}`);
  return (await loader()) as T;
}

/** 系統預設語言對應的 `APP_LANGUAGES` 選項（只為了拿 `nativeName` 塞進提示句）。 */
function systemDefault() {
  const tag = systemDefaultLanguage();
  return APP_LANGUAGES.find(item => item.tag === tag) ?? APP_LANGUAGES[1];
}

/** 底紙 id → 字串鍵。寫成表而不是動態組字串，型別才收得斂。 */
type PresetLabelKey =
  | 'backdropRice'
  | 'backdropCream'
  | 'backdropMint'
  | 'backdropSky'
  | 'backdropRose'
  | 'backdropGraphite'
  | 'backdropInk';

const PRESET_LABEL_KEYS: Record<
  Exclude<NoteBackground, 'default'>,
  PresetLabelKey
> = {
  rice: 'backdropRice',
  cream: 'backdropCream',
  mint: 'backdropMint',
  sky: 'backdropSky',
  rose: 'backdropRose',
  graphite: 'backdropGraphite',
  ink: 'backdropInk',
};

function presetLabel(s: Strings, preset: NoteBackground): string {
  if (preset === 'default') return s.noteBackgroundDefault;
  return s[PRESET_LABEL_KEYS[preset]];
}

// ---------------------------------------------------------------- 畫面
function useReadingControls() {
  const {settings, updateSettings, lang, strings} = useApp();
  const panel = location.hash.split('/').pop();
  const [caret, blink, speed, instant, cover, ...labels] = {
    'zh-TW': [
      '游標',
      '閃爍',
      '移動速度',
      '即時',
      '書籍封面',
      '細線',
      '底線',
      '實心方塊',
      '空心方塊',
      '完整顯示',
      '只顯示大封面',
      '裁切邊框',
      '封面加字',
      '隱藏封面',
    ],
    'zh-CN': [
      '光标',
      '闪烁',
      '移动速度',
      '即时',
      '书籍封面',
      '细线',
      '下划线',
      '实心方块',
      '空心方块',
      '完整显示',
      '只显示大封面',
      '裁切边框',
      '封面加字',
      '隐藏封面',
    ],
    'en-US': [
      'Cursor',
      'Blink',
      'Movement',
      'Instant',
      'Book covers',
      'Bar',
      'Underline',
      'Block',
      'Outline',
      'Fit',
      'Cover only',
      'Crop',
      'Caption',
      'Hide',
    ],
    'fr-FR': [
      'Curseur',
      'Clignoter',
      'Mouvement',
      'Immédiat',
      'Couvertures',
      'Barre',
      'Souligné',
      'Bloc',
      'Contour',
      'Entière',
      'Image seule',
      'Recadrer',
      'Légende',
      'Masquer',
    ],
  }[lang];
  const shapes = ['bar', 'underline', 'filled', 'outline'] as const;
  const covers = ['fit', 'large', 'trim', 'caption', 'hidden'] as const;
  const title =
    panel === 'caret'
      ? caret
      : panel === 'reading'
        ? strings.readerDefaults
        : cover;
  return {
    caretRow: {
      icon: 'edit',
      title: caret,
      subtitle:
        labels[shapes.indexOf(settings.caretShape)] +
        ' · ' +
        (settings.caretDuration ? settings.caretDuration + ' ms' : instant),
      onClick: () => navigate('/settings/caret'),
    },
    coverRow: {
      icon: 'menu_book',
      title: cover,
      subtitle: labels[4 + covers.indexOf(settings.coverStyle)],
      onClick: () => navigate('/settings/cover'),
    },
    detail: (
      <div className="settings-page">
        <TopAppBar title={title} onBack={goBack} backLabel={strings.back} />
        <div className="settings-scroll">
          <Constrained
            maxWidth={ContentMaxWidthSettings}
            className="settings-column"
          >
            {panel === 'reading' ? (
              <>
                {[true, false].map(pdf => (
                  <div
                    role="group"
                    aria-label={pdf ? strings.pdfComics : strings.readerEbooks}
                    key={String(pdf)}
                    className="settings-subgroup"
                  >
                    <div className="t-label-large settings-group-title">
                      {pdf ? strings.pdfComics : strings.readerEbooks}
                    </div>
                    <div className="settings-list">
                      <ReadingOptions
                        pdf={pdf}
                        settings={settings}
                        updateSettings={updateSettings}
                      />
                    </div>
                  </div>
                ))}
              </>
            ) : panel === 'caret' ? (
              <>
                <div className="settings-list">
                  {shapes.map((shape, i) => (
                    <RadioRow
                      key={shape}
                      label={labels[i]}
                      selected={shape === settings.caretShape}
                      onClick={() => updateSettings({caretShape: shape})}
                    />
                  ))}
                  <button
                    type="button"
                    role="switch"
                    aria-checked={settings.caretBlink}
                    className="settings-toggle-row"
                    onClick={() =>
                      updateSettings({caretBlink: !settings.caretBlink})
                    }
                  >
                    <span className="segmented-text segmented-item-title">
                      {blink}
                    </span>
                    <Switch checked={settings.caretBlink} />
                  </button>
                </div>
                <div className="settings-subgroup">
                  <div className="t-label-large settings-group-title">
                    {speed}
                  </div>
                  <div className="settings-list">
                    {[0, 60, 90, 150].map(ms => (
                      <RadioRow
                        key={ms}
                        label={ms ? ms + ' ms' : instant}
                        selected={settings.caretDuration === ms}
                        onClick={() => updateSettings({caretDuration: ms})}
                      />
                    ))}
                  </div>
                </div>
              </>
            ) : (
              <div className="settings-list">
                {covers.map((style, i) => (
                  <RadioRow
                    key={style}
                    label={labels[i + 4]}
                    selected={style === settings.coverStyle}
                    onClick={() => updateSettings({coverStyle: style})}
                  />
                ))}
              </div>
            )}
          </Constrained>
        </div>
      </div>
    ),
  };
}

export function SettingsScreen() {
  // 提示條由外殼的 `AppShell` 統一提供，這裡直接渲染內容即可。
  const controls = useReadingControls();
  return /settings\/(caret|cover|reading)$/.test(location.hash) ? (
    controls.detail
  ) : (
    <SettingsScreenBody {...controls} />
  );
}

function SettingsScreenBody({
  caretRow,
  coverRow,
}: ReturnType<typeof useReadingControls>) {
  const {lang, settings, strings: s, updateSettings, isDark} = useApp();
  const showSnackbar = useSnackbar();

  const [scanning, setScanning] = useState(false);
  const [fonts, setFonts] = useState<FontEntry[]>([]);

  // 字型模組可能還沒接上（`src/data/fonts.ts` 不在），失敗就讓副標退回「系統字體」。
  useEffect(() => {
    let cancelled = false;
    void (async () => {
      try {
        const mod = await loadDataModule<FontsModule>('fonts');
        const list = await mod.listFonts();
        if (!cancelled) setFonts(list);
      } catch {
        /* 沒有字型模組：維持空清單 */
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  const fontSubtitle =
    settings.noteFont === 'system'
      ? s.systemFont
      : (fonts.find(font => font.id === settings.noteFont)?.name ??
        s.systemFont);

  const languageSubtitle =
    settings.language === 'system'
      ? s.languageFollowSystemHint(systemDefault().nativeName)
      : (APP_LANGUAGES.find(item => item.tag === settings.language)
          ?.nativeName ?? systemDefault().nativeName);

  // 跟隨時要順便把「現在實際上是哪一種」說出來，否則使用者永遠不知道系統給了什麼。
  const darkSubtitle =
    settings.darkMode === 'follow-system'
      ? `${s.followSystem} · ${isDark ? s.dark : s.light}`
      : settings.darkMode === 'dark'
        ? s.dark
        : s.light;

  const rescan = async () => {
    if (scanning) return;
    setScanning(true);
    try {
      const mod = await loadDataModule<BooksModule>('books');
      const added = await mod.rescanLibrary();
      showSnackbar(
        typeof added === 'number' && added > 0
          ? s.librarySyncAdded(added)
          : s.libraryScanNothing,
      );
    } catch {
      showSnackbar(s.libraryScanFailed);
    } finally {
      setScanning(false);
    }
  };

  return (
    <div className="settings-page">
      <TopAppBar title={s.settingsTitle} onBack={goBack} backLabel={s.back} />

      <div className="settings-scroll">
        <Constrained
          maxWidth={ContentMaxWidthSettings}
          className="settings-column"
        >
          {/* 1 ── 主題 */}
          <Appear>
            <SegmentedListGroup
              title={s.theme}
              rows={[
                {
                  icon: 'palette',
                  title: s.theme,
                  subtitle:
                    settings.themeMode === 'monet'
                      ? s.monet
                      : settings.themeMode === 'custom-seed'
                        ? s.customMonet
                        : 'Catppuccin ' + settings.themeMode,
                  onClick: () => navigate('/settings/theme'),
                },
                {
                  icon: 'dark_mode',
                  title: s.darkMode,
                  subtitle: darkSubtitle,
                  onClick: () => navigate('/settings/dark'),
                },
                {
                  icon: 'text_fields',
                  title: s.font,
                  subtitle: fontSubtitle,
                  onClick: () => navigate('/settings/fonts'),
                },
                {
                  icon: 'wallpaper',
                  title: s.noteBackgroundPage,
                  subtitle: presetLabel(s, settings.noteBackgroundPreset),
                  onClick: () => navigate('/settings/background'),
                },
              ]}
            />
          </Appear>

          {/* 2 ── 排版 */}
          <Appear>
            <SegmentedListGroup
              title={s.layout}
              rows={[
                {
                  icon: 'swap_vert',
                  title: s.defaultLayout,
                  // 這一列講的是「編輯區的書寫方向」，不是首頁的 noteLayout，別搞混。
                  subtitle: settings.verticalLayout
                    ? s.verticalLayoutLabel
                    : s.horizontalLayout,
                  onClick: () => navigate('/settings/layout'),
                },
                {
                  icon: 'format_list_numbered',
                  title: s.lineNumbersLabel,
                  subtitle: s.lineNumbersSummary,
                  checked: settings.showLineNumbers,
                  onClick: () =>
                    updateSettings({
                      showLineNumbers: !settings.showLineNumbers,
                    }),
                },
                caretRow,
              ]}
            />
          </Appear>

          {/* 3 ── 資料夾 / 詞庫 / 啟動頁 */}
          <Appear>
            <SegmentedListGroup
              title={s.folderSection}
              rows={[
                {
                  icon: 'folder_open',
                  title: s.manageFolders,
                  subtitle: `${s.notesFolder} · ${s.booksFolder}`,
                  onClick: () => navigate('/settings/folders'),
                },
                {
                  icon: 'menu_book',
                  title: labels(lang).manage,
                  subtitle: `${labels(lang).import} · ${labels(lang).update}`,
                  onClick: () => navigate('/settings/sources'),
                },
              ]}
            />
          </Appear>

          {/* 3c ── 詞典（APK 裡是獨立分組，不在資料夾底下） */}
          <Appear>
            <SegmentedListGroup
              title={s.dictionaries}
              rows={[
                {
                  icon: 'menu_book',
                  title: s.dictionaryManage,
                  subtitle: s.dictionarySubtitle,
                  onClick: () => navigate('/settings/dictionaries'),
                },
              ]}
            />
          </Appear>

          <Appear>
            <div className="settings-subgroup">
              <div className="t-label-large settings-group-title">
                {s.startPage}
              </div>
              <div className="settings-list">
                {/* `RadioRow` 對已選中的列本來就不再觸發 onClick，所以「選中就不可點」是免費的。 */}
                {/* 圖示照 APK：Note / MenuBook。 */}
                <RadioRow
                  selected={settings.homeTarget === 'notes'}
                  onClick={() => updateSettings({homeTarget: 'notes'})}
                  label={s.startPageNotes}
                  icon="notes"
                />
                <RadioRow
                  selected={settings.homeTarget === 'library'}
                  onClick={() => updateSettings({homeTarget: 'library'})}
                  label={s.startPageLibrary}
                  icon="menu_book"
                />
                <ListHint>{s.startPageHint}</ListHint>
              </div>
            </div>
          </Appear>

          {/* 4 ── 書庫 */}
          <Appear>
            <SegmentedListGroup
              title={s.library}
              rows={[
                coverRow,
                {
                  icon: 'tune',
                  title: s.readerDefaults,
                  subtitle: s.pdfComics + ' · ' + s.readerEbooks,
                  onClick: () => navigate('/settings/reading'),
                },
                {
                  icon: 'refresh',
                  title: s.libraryScan,
                  subtitle: s.libraryScanHint,
                  showChevron: false,
                  // 掃描是動作不是導覽：不給箭頭，進行中改在列尾轉圈。
                  trailing: scanning ? <Spinner size={18} /> : undefined,
                  onClick: () => {
                    void rescan();
                  },
                },
              ]}
            />
          </Appear>

          {/* 5 ── 書寫輔助線 */}
          <Appear>
            <div className="settings-subgroup">
              <div className="t-label-large settings-group-title">
                {s.writingGuide}
              </div>
              <div className="settings-list">
                {/*
                  `RadioRow` 對已選中的列會吞掉 onClick（避免選出「沒有選項」），
                  但輔助線是可選的：除非能再點一次取消，否則使用者永遠關不掉。

                  原本外面包了一層 <div> 來做「點已選中那條就重設」，
                  但那層 div 會擋住 `.settings-list > :first-child` 的
                  圓角規則，導致這一組的首列永遠是 4px 而不是 20px。
                  改成把重設邏輯放進 onClick，不再包一層。
                */}
                {WRITING_GUIDE_ROWS.map(row => (
                  <RadioRow
                    key={row.value}
                    selected={settings.writingGuide === row.value}
                    onClick={() =>
                      updateSettings({
                        writingGuide:
                          settings.writingGuide === row.value
                            ? 'none'
                            : row.value,
                      })
                    }
                    label={s[row.labelKey]}
                    icon={row.icon}
                  />
                ))}
                <ListHint>{s.guideHint}</ListHint>
              </div>
            </div>
          </Appear>

          {/* 6 ── 統計 */}
          <Appear>
            <SegmentedListGroup
              title={s.stats}
              rows={[
                {
                  icon: 'insights',
                  title: s.statsTitle,
                  // 這裡只是入口，總開關在下一頁，所以副標寫狀態而不是放一個開關。
                  subtitle: settings.statsEnabled
                    ? s.statsEnabledLabel
                    : s.statsDisabled,
                  onClick: () => navigate('/settings/stats'),
                },
              ]}
            />
          </Appear>

          {/* 7 ── 語言 */}
          <Appear>
            <SegmentedListGroup
              title={s.language}
              rows={[
                {
                  icon: 'translate',
                  title: s.language,
                  subtitle: languageSubtitle,
                  onClick: () => navigate('/settings/language'),
                },
              ]}
            />
          </Appear>

          {/* 8 ── 關於（檢查更新由 UpdateSection 自己管：它要 spinner、snackbar 與對話框） */}
          <Appear>
            <UpdateSection />
          </Appear>
        </Constrained>
      </div>
    </div>
  );
}

/** 寫作輔助線的三檔。圖示照 APK 的 SettingsScreen.kt（CheckBoxOutlineBlank / FormatLineSpacing / GridOn）。 */
const WRITING_GUIDE_ROWS = [
  {value: 'none', labelKey: 'guideNone', icon: 'check_box_outline_blank'},
  {value: 'ruled', labelKey: 'guideRuled', icon: 'format_line_spacing'},
  {value: 'grid', labelKey: 'guideGrid', icon: 'grid_on'},
] as const satisfies ReadonlyArray<{
  value: 'none' | 'ruled' | 'grid';
  labelKey: 'guideNone' | 'guideRuled' | 'guideGrid';
  icon: string;
}>;
