/**
 * 閱讀器畫面（`#/reader/<bookId>`）。
 *
 * 手機版的閱讀器是一個塞了手寫引擎的 WebView；這裡把「引擎」與「介面」拆開：
 * `src/reader/engine.ts` 只管版面與手勢，這個檔案只管介面與設定。
 * 兩者唯一的接點是 `onProgress` / `onChapterChange` 兩個回呼。
 *
 * 幾個刻意的決定：
 * 1. **開書時介面是收起來的**（`chromeVisible` 預設 false）。閱讀器第一秒要給的是
 *    正文，不是工具列；要看工具列點一下畫面中間就好。
 * 2. 進度存在 localStorage 的 `docbox.readingProgress`，key 用「書名|作者|章節數」。
 *    書的 id 是「檔名＋大小」的雜湊，換一個版本的檔案就會變；而閱讀進度是跟著
 *    **這本書的內容**走的，用書名當 key 才不會換個檔案就從頭開始。
 * 3. 字級是真的改 `font-size`。`-webkit-text-size-adjust` 在
 *    `width=device-width` 的 viewport 下會被瀏覽器忽略，改了也沒用。
 */
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useApp} from '../state/app';
import {goBack, navigate, useRoute} from '../shell';
import {
  READER_LINE_HEIGHT_MAX,
  READER_LINE_HEIGHT_MIN,
  READER_MARGIN_MAX,
  READER_MARGIN_MIN,
  READER_MARGIN_STEP,
  READER_TEXT_SCALE_MAX,
  READER_TEXT_SCALE_MIN,
  READER_TEXT_SCALE_STEP,
  READING_PALETTES,
  READING_THEMES,
  type ReaderMode,
  type ReadingTheme,
} from '../settings/model';
import {
  MarkdownRenderer,
  applyCornerQuotes,
  previewCss,
} from '../preview/renderer';
import {
  BottomSheet,
  Button,
  IconButton,
  RadioRow,
  Spinner,
  Switch,
} from '../ui/components';
import {Icon} from '../ui/Icon';
import {
  loadShelf,
  openBook,
  type BookFormat,
  type LoadedBook,
} from '../data/books';
import {
  ReaderEngine,
  type ReaderProgress,
  type ReaderStyle,
} from '../reader/engine';
import './library.css';

const PROGRESS_KEY = 'docbox.readingProgress';
const PROGRESS_MAX_ENTRIES = 80;
const PROGRESS_DEBOUNCE_MS = 700;
const STATS_TICK_MS = 5000;

/**
 * 可查詞的選取長度上限。
 *
 * 24 是「一個詞或一個短語」的合理上界：再長就不會是辭書裡的詞條，
 * 硬查只會得到「未收錄」，反而讓使用者以為辭書壞了。
 */
const LOOKUP_MAX_CHARS = 24;
/** 浮動鈕與選取之間的間距（px）。 */
const LOOKUP_BUTTON_GAP = 10;

interface SavedProgress {
  chapter: number;
  fraction: number;
  updatedAt: number;
}

type SavedProgressMap = Record<string, SavedProgress>;

function readProgressMap(): SavedProgressMap {
  try {
    const raw = localStorage.getItem(PROGRESS_KEY);
    if (!raw) return {};
    const parsed: unknown = JSON.parse(raw);
    return parsed && typeof parsed === 'object'
      ? (parsed as SavedProgressMap)
      : {};
  } catch {
    return {};
  }
}

/**
 * 寫回進度並裁到 80 筆。
 *
 * 為什麼要裁：localStorage 有 5MB 上限，但真正的問題是**每次寫入都要序列化整包**。
 * 讀者可能累積幾百本書，不裁的話翻一頁就會卡一下。
 */
function writeProgressMap(map: SavedProgressMap): void {
  const entries = Object.entries(map)
    .sort((a, b) => b[1].updatedAt - a[1].updatedAt)
    .slice(0, PROGRESS_MAX_ENTRIES);
  try {
    localStorage.setItem(
      PROGRESS_KEY,
      JSON.stringify(Object.fromEntries(entries)),
    );
  } catch {
    // 配額滿了就算了：進度不是資料，掉了頂多回到上一次的位置。
  }
}

function progressKey(
  title: string,
  author: string,
  chapterCount: number,
): string {
  return `${title}|${author}|${chapterCount}`;
}

export function ReaderScreen() {
  const route = useRoute();
  const bookId = route.bookId ?? '';
  const {settings, strings: s, updateSettings} = useApp();

  const [book, setBook] = useState<LoadedBook | null>(null);
  const [format, setFormat] = useState<BookFormat>('txt');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [chromeVisible, setChromeVisible] = useState(false);
  const [progress, setProgress] = useState<ReaderProgress>({
    page: 1,
    pages: 1,
    fraction: 0,
  });
  const [chapterIndex, setChapterIndex] = useState(0);
  const [chapterTitle, setChapterTitle] = useState('');
  const [sheet, setSheet] = useState<'' | 'toc' | 'theme' | 'layout' | 'font'>(
    '',
  );
  const [overflowOpen, setOverflowOpen] = useState(false);
  const [barWidth, setBarWidth] = useState(() => window.innerWidth);
  /**
   * 選取後浮出來的「查詞」小按鈕。
   *
   * `x`/`y` 是視窗座標（fixed 定位），不是書頁內的座標 —— 按鈕掛在 `.reader-root`
   * 而不是書頁裡，才不會被 `overflow: hidden` 與分欄裁掉。
   */
  const [lookupAnchor, setLookupAnchor] = useState<{
    word: string;
    x: number;
    y: number;
  } | null>(null);
  /** 已按下「查詞」的詞；非 null 就開面板。 */
  const [lookupWord, setLookupWord] = useState<string | null>(null);

  const hostRef = useRef<HTMLDivElement>(null);
  const engineRef = useRef<ReaderEngine | null>(null);
  const rendererRef = useRef<MarkdownRenderer | null>(null);
  const pendingRestore = useRef<SavedProgress | null>(null);
  const saveTimer = useRef(0);
  const latest = useRef({chapter: 0, fraction: 0});

  const palette = READING_PALETTES[settings.readerTheme];
  const style: ReaderStyle = useMemo(
    () => ({
      mode: settings.readerMode,
      vertical: settings.readerVertical,
      textScale: settings.readerTextScale,
      lineHeightTenths: settings.readerLineHeightTenths,
      margin: settings.readerMargin,
      font: settings.readerFont === 'system' ? '' : settings.readerFont,
    }),
    [
      settings.readerMode,
      settings.readerVertical,
      settings.readerTextScale,
      settings.readerLineHeightTenths,
      settings.readerMargin,
      settings.readerFont,
    ],
  );

  // ── 開書
  useEffect(() => {
    let alive = true;
    setLoading(true);
    setError('');
    const shelf = loadShelf();
    const record = shelf.find(entry => entry.id === bookId);
    if (record) setFormat(record.format);

    let dispose: (() => void) | undefined;
    openBook(bookId)
      .then(loaded => {
        if (!alive) return loaded.dispose?.();
        dispose = loaded.dispose;
        setBook(loaded);
        const saved =
          readProgressMap()[
            progressKey(
              loaded.metadata.title,
              loaded.metadata.author,
              loaded.chapterCount,
            )
          ];
        pendingRestore.current = saved ?? null;
        setChapterIndex(saved?.chapter ?? 0);
      })
      .catch((err: unknown) => {
        if (!alive) return;
        setError(err instanceof Error ? err.message : s.readerOpenFailed);
      })
      .finally(() => {
        if (alive) setLoading(false);
      });

    // 閱讀統計：只記「有在看」的時間，所以靠頁面可見性而不是開著就計時。
    return () => {
      dispose?.();
      alive = false;
    };
  }, [bookId, s.readerOpenFailed]);

  // ── 掛引擎
  useEffect(() => {
    const host = hostRef.current;
    if (!host || !book) return;

    const engine = new ReaderEngine(style);
    engineRef.current = engine;
    const restore = pendingRestore.current;

    engine.mount(host, {
      chapterCount: book.chapterCount,
      initialChapter: restore?.chapter ?? 0,
      initialFraction: restore?.fraction ?? 0,
      style,
      loadChapter: index => book.readChapter(index),
      renderChapter: (stage, chapter) => {
        if (format === 'md') {
          // .md 章節的 html 欄位放的是原始 Markdown；交給共用的渲染器，
          // 這樣書櫃、筆記、閱讀器的 Markdown 長得一模一樣。
          if (!rendererRef.current)
            rendererRef.current = new MarkdownRenderer();
          const renderer = rendererRef.current;
          renderer.applyConfig({showToc: false, tocTitle: s.readerContents});
          renderer.render(stage, chapter.html, {
            showToc: false,
            headingAnchors: false,
            tocTitle: s.readerContents,
            copyLabel: s.copySelection,
            copiedLabel: s.copied,
          });
        } else {
          stage.innerHTML = chapter.html;
        }
        if (settings.readerCornerQuotes) applyCornerQuotes(stage);
      },
      onProgress: next => {
        setProgress(next);
        latest.current = {
          chapter: engine.chapterIndex,
          fraction: next.fraction,
        };
        scheduleSave();
      },
      onChapterChange: (index, title) => {
        setChapterIndex(index);
        setChapterTitle(title);
        latest.current = {chapter: index, fraction: 0};
        scheduleSave();
      },
      onToggleChrome: () => setChromeVisible(visible => !visible),
      onLoadingChange: setLoading,
    });

    return () => {
      engine.destroy();
      engineRef.current = null;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [book, format]);

  // ── 樣式變更
  useEffect(() => {
    engineRef.current?.setStyle(style);
  }, [style]);

  // ── 章節內連結（EPUB 的「見第 3 章」）改成翻章而不是離開畫面
  useEffect(() => {
    const host = hostRef.current;
    if (!host) return;
    const onClick = (event: MouseEvent) => {
      const target = (event.target as HTMLElement | null)?.closest?.(
        'a[data-chapter]',
      );
      if (!(target instanceof HTMLElement)) return;
      const index = Number(target.dataset.chapter ?? '');
      if (!Number.isFinite(index)) return;
      event.preventDefault();
      engineRef.current?.goChapter(index);
    };
    host.addEventListener('click', onClick);
    return () => host.removeEventListener('click', onClick);
  }, [book]);

  /**
   * ── 選取 → 浮動「查詞」鈕
   *
   * 監聽整份文件而不是書頁容器：選取結束（手指放開）時焦點可能已經跑到別處，
   * 只聽 `selectionchange` 收不到「使用者放開了」這個時間點，按鈕會在拖曳途中
   * 一直跟著跳。`pointerup`／`touchend` 才是「選好了」的訊號。
   *
   * 條件（與 Android 的 `ReaderSelectionMenu` 一致）：1–24 個字、不含換行。
   * 太長的選取沒有一個合理的「詞」可以查，硬查只會得到「未收錄」。
   */
  useEffect(() => {
    const evaluate = () => {
      const selection = window.getSelection();
      if (!selection || selection.isCollapsed || selection.rangeCount === 0) {
        setLookupAnchor(null);
        return;
      }
      const text = selection.toString().trim();
      if (!text || text.length > LOOKUP_MAX_CHARS || text.includes('\n')) {
        setLookupAnchor(null);
        return;
      }
      const range = selection.getRangeAt(0);
      // 只認書頁裡的選取：頂欄、底部彈層的選取不該跳出查詞鈕。
      if (!hostRef.current?.contains(range.commonAncestorContainer)) {
        setLookupAnchor(null);
        return;
      }
      const rect = range.getBoundingClientRect();
      if (rect.width === 0 && rect.height === 0) {
        setLookupAnchor(null);
        return;
      }
      // 放在選取上方；上方空間不夠就翻到下方。8px 是讓它不要壓到字的間距。
      const above = rect.top - LOOKUP_BUTTON_GAP - 40;
      setLookupAnchor({
        word: text,
        x: Math.min(
          Math.max(rect.left + rect.width / 2, 48),
          window.innerWidth - 48,
        ),
        y: above >= 8 ? above : rect.bottom + LOOKUP_BUTTON_GAP,
      });
    };

    const onSelectionEnd = () => {
      // 等一個 frame：Safari 在 touchend 當下 Selection 還是舊的。
      window.setTimeout(evaluate, 0);
    };
    const onSelectionChange = () => {
      // 選取被收掉時要立刻收按鈕，不然它會孤零零留在畫面上。
      const selection = window.getSelection();
      if (!selection || selection.isCollapsed) setLookupAnchor(null);
    };

    document.addEventListener('pointerup', onSelectionEnd);
    document.addEventListener('keyup', onSelectionEnd);
    document.addEventListener('selectionchange', onSelectionChange);
    return () => {
      document.removeEventListener('pointerup', onSelectionEnd);
      document.removeEventListener('keyup', onSelectionEnd);
      document.removeEventListener('selectionchange', onSelectionChange);
    };
  }, []);

  // 換章時選取已經失效，按鈕要跟著收掉，否則會指向不存在的文字。
  useEffect(() => {
    setLookupAnchor(null);
  }, [chapterIndex, book, format]);

  /** 按下浮動鈕：收起按鈕與瀏覽器自己的選取highlight，改開面板。 */
  const startLookup = useCallback(() => {
    const anchor = lookupAnchor;
    if (!anchor) return;
    setLookupAnchor(null);
    window.getSelection()?.removeAllRanges();
    setLookupWord(anchor.word);
  }, [lookupAnchor]);

  const closeLookup = useCallback(() => setLookupWord(null), []);

  // ── 進度存檔（防抖 700ms）
  const flushProgress = useCallback(() => {
    if (!book) return;
    const key = progressKey(
      book.metadata.title,
      book.metadata.author,
      book.chapterCount,
    );
    const map = readProgressMap();
    map[key] = {
      chapter: latest.current.chapter,
      fraction: latest.current.fraction,
      updatedAt: Date.now(),
    };
    writeProgressMap(map);
  }, [book]);

  const scheduleSave = useCallback(() => {
    if (saveTimer.current) window.clearTimeout(saveTimer.current);
    saveTimer.current = window.setTimeout(() => {
      saveTimer.current = 0;
      flushProgress();
    }, PROGRESS_DEBOUNCE_MS);
  }, [flushProgress]);

  // 離開畫面、切到別的 App 都要把最後的位置寫下去；防抖的 700ms 內重新整理就會掉。
  useEffect(() => {
    const onHide = () => {
      if (document.visibilityState === 'hidden') flushProgress();
    };
    document.addEventListener('visibilitychange', onHide);
    window.addEventListener('pagehide', flushProgress);
    return () => {
      document.removeEventListener('visibilitychange', onHide);
      window.removeEventListener('pagehide', flushProgress);
      flushProgress();
      if (saveTimer.current) window.clearTimeout(saveTimer.current);
    };
  }, [flushProgress]);

  // ── 閱讀計時：每 5 秒的可見時間記一次
  useEffect(() => {
    if (!settings.statsTrackReading) return;
    const timer = window.setInterval(() => {
      if (document.visibilityState !== 'visible') return;
      // stats 模組可能還沒載入或不存在；閱讀本身不該因為統計失敗而報錯。
      void import('../data/stats')
        .then(mod => mod.recordReading(STATS_TICK_MS / 1000))
        .catch(() => undefined);
    }, STATS_TICK_MS);
    return () => window.clearInterval(timer);
  }, [settings.statsTrackReading]);

  // ── 底部工具列寬度：決定要不要收進「更多」
  useEffect(() => {
    const onResize = () => setBarWidth(window.innerWidth);
    window.addEventListener('resize', onResize);
    return () => window.removeEventListener('resize', onResize);
  }, []);

  const totalChapters = book?.chapterCount ?? 0;
  const overall =
    totalChapters > 0 ? (chapterIndex + progress.fraction) / totalChapters : 0;
  const paged = settings.readerMode === 'paged';

  // 六格 × 48px 加上每格 2px 的間距；視窗比這個窄就把字級／直排收進溢出選單。
  const sixSlots = 6 * 48 + 5 * 2;
  const overflow = barWidth - 32 < sixSlots;

  const stepScale = (delta: number) => {
    const next = Math.min(
      READER_TEXT_SCALE_MAX,
      Math.max(
        READER_TEXT_SCALE_MIN,
        settings.readerTextScale + delta * READER_TEXT_SCALE_STEP,
      ),
    );
    updateSettings({readerTextScale: next});
  };

  const open = (next: typeof sheet) => () => setSheet(next);

  /**
   * 每個動作一格。48×48 是 M3 的最小觸控目標；CJK 的兩字標籤（「字號」）只有 32px 寬，
   * 沒有這個下限就會縮成一排點不到的按鈕。
   */
  const actionButton = (
    icon: string,
    label: string,
    onClick: () => void,
    extended?: {disabled?: boolean; sub?: string; pressed?: boolean},
  ) => (
    <button
      type="button"
      className="reader-action"
      onClick={onClick}
      disabled={extended?.disabled}
      aria-label={label}
      aria-pressed={extended?.pressed}
      title={label}
    >
      <Icon name={icon} />
      {extended?.sub ? (
        <span className="reader-action-label">{extended.sub}</span>
      ) : null}
    </button>
  );

  return (
    <div
      className="reader-root"
      style={
        {
          // 紙張四色以行內變數注入：切主題不必換 CSS 檔，也不會跟 M3 角色色打架。
          '--reader-surface': palette.surface,
          '--reader-on-surface': palette.onSurface,
          '--reader-on-surface-variant': palette.onSurfaceVariant,
          '--reader-topbar': palette.topBar,
          '--reader-bottombar': palette.bottomBar,
          '--reader-accent': palette.accent,
        } as React.CSSProperties
      }
    >
      <style>{previewCss}</style>

      <div ref={hostRef} className="reader-viewport" />

      {loading ? (
        <div className="reader-loading">
          <Spinner />
        </div>
      ) : null}

      {error ? (
        <div className="reader-loading">
          <div
            className="t-body-large"
            style={{padding: 24, textAlign: 'center'}}
          >
            {s.readerOpenFailed}
            <div className="t-body-small" style={{marginTop: 8}}>
              {error}
            </div>
          </div>
        </div>
      ) : null}

      {/*
        浮動「查詞」鈕。掛在這裡而不是書頁裡：書頁是分欄容器（`overflow: hidden`），
        按鈕放進去會在某幾欄被裁掉。`fixed` 定位配視窗座標就沒有這個問題。
      */}
      {lookupAnchor ? (
        <button
          type="button"
          className="reader-lookup-fab"
          style={{left: lookupAnchor.x, top: lookupAnchor.y}}
          onClick={startLookup}
        >
          <Icon name="search" size={18} />
          <span>{s.lookUp}</span>
        </button>
      ) : null}

      <header
        className={`reader-topbar ${chromeVisible ? '' : 'hidden'}`.trim()}
      >
        <IconButton icon="arrow_back" label={s.back} onClick={goBack} />
        <div className="reader-title-wrap">
          <div className="t-title-medium reader-title">
            {book?.metadata.title ?? ''}
          </div>
          <div className="t-body-small reader-subtitle">{chapterTitle}</div>
        </div>
      </header>

      <footer
        className={`reader-bottombar ${chromeVisible ? '' : 'hidden'}`.trim()}
      >
        <div className="reader-meta-row">
          <span className="t-label-medium">
            {s.readerChapter(chapterIndex + 1)} / {totalChapters}
          </span>
          <span className="spacer" />
          <span className="t-label-medium">
            {paged
              ? s.readerProgress(progress.page, progress.pages)
              : `${Math.round(progress.fraction * 100)}%`}
          </span>
        </div>

        {/* 進度線用整本書的比例，不是單章：讀者想知道的是「還有多厚」。 */}
        <div
          className="reader-progressline"
          role="progressbar"
          aria-valuenow={Math.round(overall * 100)}
          aria-valuemin={0}
          aria-valuemax={100}
        >
          <i style={{width: `${Math.max(0, Math.min(1, overall)) * 100}%`}} />
        </div>

        <div className="reader-actions">
          {actionButton('list', s.readerContents, open('toc'))}
          {actionButton('palette', s.theme, open('theme'))}
          {actionButton('tune', s.readerLayout, open('layout'))}
          {actionButton('text_fields', s.font, open('font'))}
          {overflow ? (
            actionButton('more_vert', s.more, () => setOverflowOpen(true))
          ) : (
            <>
              {actionButton(
                'swap_horiz',
                settings.readerVertical
                  ? s.readerModeScrollHorizontal
                  : s.readerModeScrollVertical,
                () =>
                  updateSettings({readerVertical: !settings.readerVertical}),
                {pressed: settings.readerVertical},
              )}
              {/* 第六格是 A− / 目前倍率 / A+：三個熱區合成一格，才不會為了塞兩個
                    按鈕把整排擠到低於 48px 而失去觸控目標。 */}
              <div className="reader-action reader-scale-slot">
                <button
                  type="button"
                  className="reader-scale-button"
                  onClick={() => stepScale(-1)}
                  disabled={settings.readerTextScale <= READER_TEXT_SCALE_MIN}
                  aria-label={`${s.readerFontSize} −`}
                >
                  A−
                </button>
                <span className="reader-action-label">
                  {settings.readerTextScale}%
                </span>
                <button
                  type="button"
                  className="reader-scale-button"
                  onClick={() => stepScale(1)}
                  disabled={settings.readerTextScale >= READER_TEXT_SCALE_MAX}
                  aria-label={`${s.readerFontSize} ＋`}
                >
                  A+
                </button>
              </div>
            </>
          )}
        </div>
      </footer>

      {/* ── 目錄 */}
      <BottomSheet
        open={sheet === 'toc'}
        onClose={() => setSheet('')}
        title={s.readerContents}
      >
        <div className="toc-sheet-list">
          {book?.toc.map((entry, index) => (
            <button
              type="button"
              key={`${entry.chapter}-${index}`}
              className={`toc-row ${entry.chapter === chapterIndex ? 'current' : ''}`.trim()}
              style={{paddingLeft: 16 + (entry.depth ?? 0) * 16}}
              onClick={() => {
                setSheet('');
                engineRef.current?.goChapter(entry.chapter);
              }}
            >
              <span className="toc-row-title t-body-medium">{entry.title}</span>
            </button>
          ))}
        </div>
      </BottomSheet>

      {/* ── 主題 */}
      <BottomSheet
        open={sheet === 'theme'}
        onClose={() => setSheet('')}
        title={s.theme}
      >
        <div className="theme-swatches-row">
          {READING_THEMES.map(theme => (
            <ThemeSwatch
              key={theme}
              theme={theme}
              label={themeLabel(theme, s)}
              selected={settings.readerTheme === theme}
              onClick={() => updateSettings({readerTheme: theme})}
            />
          ))}
        </div>
      </BottomSheet>

      {/* ── 版面 */}
      <BottomSheet
        open={sheet === 'layout'}
        onClose={() => setSheet('')}
        title={s.readerLayout}
      >
        <div className="sheet-rows">
          <RadioRow
            selected={settings.readerMode === 'paged'}
            label={s.readerModePaged}
            onClick={() => updateSettings({readerMode: 'paged'})}
          />
          <RadioRow
            selected={
              settings.readerMode === 'scroll' && !settings.readerVertical
            }
            label={s.readerModeScrollVertical}
            onClick={() =>
              updateSettings({readerMode: 'scroll', readerVertical: false})
            }
          />
          <RadioRow
            selected={
              settings.readerMode === 'scroll' && settings.readerVertical
            }
            label={s.readerModeScrollHorizontal}
            onClick={() =>
              updateSettings({readerMode: 'scroll', readerVertical: true})
            }
          />
        </div>

        <Stepper
          label={s.readerLineHeight}
          value={`${(settings.readerLineHeightTenths / 10).toFixed(1)}`}
          onMinus={() =>
            updateSettings({
              readerLineHeightTenths: Math.max(
                READER_LINE_HEIGHT_MIN,
                settings.readerLineHeightTenths - 1,
              ),
            })
          }
          onPlus={() =>
            updateSettings({
              readerLineHeightTenths: Math.min(
                READER_LINE_HEIGHT_MAX,
                settings.readerLineHeightTenths + 1,
              ),
            })
          }
          minusDisabled={
            settings.readerLineHeightTenths <= READER_LINE_HEIGHT_MIN
          }
          plusDisabled={
            settings.readerLineHeightTenths >= READER_LINE_HEIGHT_MAX
          }
        />

        <Stepper
          label={s.readerMargin}
          value={`${settings.readerMargin}`}
          onMinus={() =>
            updateSettings({
              readerMargin: Math.max(
                READER_MARGIN_MIN,
                settings.readerMargin - READER_MARGIN_STEP,
              ),
            })
          }
          onPlus={() =>
            updateSettings({
              readerMargin: Math.min(
                READER_MARGIN_MAX,
                settings.readerMargin + READER_MARGIN_STEP,
              ),
            })
          }
          minusDisabled={settings.readerMargin <= READER_MARGIN_MIN}
          plusDisabled={settings.readerMargin >= READER_MARGIN_MAX}
        />

        <div className="stepper">
          <span className="stepper-label t-body-large">
            {s.readerCornerQuotes}
            <span
              className="t-body-small"
              style={{display: 'block', color: 'var(--md-on-surface-variant)'}}
            >
              {s.readerCornerQuotesHint}
            </span>
          </span>
          <Switch
            checked={settings.readerCornerQuotes}
            onChange={next => updateSettings({readerCornerQuotes: next})}
            label={s.readerCornerQuotes}
          />
        </div>
      </BottomSheet>

      {/* ── 字型 */}
      <BottomSheet
        open={sheet === 'font'}
        onClose={() => setSheet('')}
        title={s.font}
      >
        <div className="sheet-rows">
          <RadioRow
            selected={settings.readerFont === 'system'}
            label={s.systemFont}
            onClick={() => updateSettings({readerFont: 'system'})}
          />
          {importedFonts().map(font => (
            <RadioRow
              key={font}
              selected={settings.readerFont === font}
              label={font}
              onClick={() => updateSettings({readerFont: font})}
            />
          ))}
        </div>
        <div
          className="t-body-small"
          style={{
            padding: '8px 16px 16px',
            color: 'var(--md-on-surface-variant)',
          }}
        >
          {importedFonts().length === 0
            ? `${s.fontLibrary}：${s.fontEmpty}`
            : s.fontImportHint}
        </div>
      </BottomSheet>

      {/* ── 溢出：小螢幕放不下六格時，字級與其他動作收在這裡 */}
      <BottomSheet
        open={overflowOpen}
        onClose={() => setOverflowOpen(false)}
        title={s.more}
      >
        <Stepper
          label={s.readerFontSize}
          value={`${settings.readerTextScale}%`}
          onMinus={() => stepScale(-1)}
          onPlus={() => stepScale(1)}
          minusDisabled={settings.readerTextScale <= READER_TEXT_SCALE_MIN}
          plusDisabled={settings.readerTextScale >= READER_TEXT_SCALE_MAX}
        />
        <div className="sheet-rows">
          <RadioRow
            selected={settings.readerVertical}
            label={s.readerModeScrollHorizontal}
            onClick={() => updateSettings({readerVertical: true})}
          />
          <RadioRow
            selected={!settings.readerVertical}
            label={s.readerModeScrollVertical}
            onClick={() => updateSettings({readerVertical: false})}
          />
        </div>
      </BottomSheet>

      {/* ── 查詞 */}
      <DictionarySheet word={lookupWord} onClose={closeLookup} />
    </div>
  );
}

function ThemeSwatch({
  theme,
  label,
  selected,
  onClick,
}: {
  theme: ReadingTheme;
  label: string;
  selected: boolean;
  onClick: () => void;
}) {
  const palette = READING_PALETTES[theme];
  return (
    <button
      type="button"
      className={`theme-swatch ${selected ? 'selected' : ''}`.trim()}
      style={{background: palette.surface, color: palette.onSurface}}
      aria-label={label}
      aria-pressed={selected}
      onClick={onClick}
    >
      {/* 標籤要包一層 span：CSS 用絕對定位把它壓在圓點下方，直接放文字會被當成圓內內容而換行。 */}
      <span>{label}</span>
    </button>
  );
}

function Stepper({
  label,
  value,
  onMinus,
  onPlus,
  minusDisabled,
  plusDisabled,
}: {
  label: string;
  value: string;
  onMinus: () => void;
  onPlus: () => void;
  minusDisabled?: boolean;
  plusDisabled?: boolean;
}) {
  const {strings: s} = useApp();
  return (
    <div className="stepper">
      <span className="stepper-label t-body-large">{label}</span>
      <IconButton
        icon="close"
        label={`${label} −`}
        onClick={onMinus}
        disabled={minusDisabled}
      />
      <span className="stepper-value t-body-large">{value}</span>
      <IconButton
        icon="add"
        label={`${label} ＋`}
        onClick={onPlus}
        disabled={plusDisabled}
      />
      <span hidden>{s.done}</span>
    </div>
  );
}

type Strings = ReturnType<typeof useApp>['strings'];

function themeLabel(theme: ReadingTheme, s: Strings): string {
  switch (theme) {
    case 'plain':
      return s.readerThemePlain;
    case 'tinted':
      return s.readerThemeTinted;
    case 'dim':
      return s.readerThemeDim;
    case 'ink':
      return s.readerThemeInk;
    default:
      return s.readerThemeDefault;
  }
}

/**
 * 匯入的字型清單。
 *
 * 字型倉庫（匯入、刪除、@font-face 註冊）不在這個畫面負責的範圍內，
 * 這裡只讀既有的清單；沒有那個模組時就只剩系統字型，介面照樣可用。
 */
function importedFonts(): string[] {
  try {
    const raw = localStorage.getItem('docbox.fonts');
    if (!raw) return [];
    const parsed: unknown = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed
      .map(entry => {
        if (typeof entry === 'string') return entry;
        if (entry && typeof entry === 'object' && 'name' in entry)
          return String((entry as {name: unknown}).name);
        return '';
      })
      .filter(Boolean);
  } catch {
    return [];
  }
}

/**
 * 查詞面板。
 *
 * 與 Android 的 `DictionaryLookupSheet` 同一個職責，但這裡只查**使用者匯入**的辭書：
 * Android 版內建六本近 100MB 的辭書，PWA 沒有把它們塞進安裝包，所以沒有匯入任何
 * 辭書時就老實說「未收錄」，並告訴使用者去哪裡匯入 —— 假裝查不到比明說更糟。
 *
 * `src/data/dictionary.ts` 由另一個代理維護（匯入／持久化那一半）。
 * 這裡只用它的三個查詢函式，而且用**動態 import + try/catch**：那個模組還沒落地、
 * 或日後改簽名時，閱讀器只是查不到詞，不會整個畫面白掉。
 */
function DictionarySheet({
  word,
  onClose,
}: {
  word: string | null;
  onClose: () => void;
}) {
  const {strings: s} = useApp();
  const [phase, setPhase] = useState<'idle' | 'loading' | 'done'>('idle');
  const [hits, setHits] = useState<Array<{dict: string; entry: string}>>([]);
  const [near, setNear] = useState<string[]>([]);
  /** 真正的查詢字（面板自己會把選取收成一個詞）；按建議詞時會換。 */
  const [term, setTerm] = useState('');
  /**
   * 面板處理的每一個 `word` 只查一次。用 ref 記住已經查過的詞，才不會因為
   * 父層重繪（例如閱讀計時每 5 秒跳一次進度）就重新查一遍。
   */
  const queriedRef = useRef('');

  useEffect(() => {
    if (!word) {
      queriedRef.current = '';
      setPhase('idle');
      setHits([]);
      setNear([]);
      setTerm('');
      return;
    }
    const key = `${word}`;
    if (queriedRef.current === key) return;
    queriedRef.current = key;

    let alive = true;
    setPhase('loading');
    setTerm(word);

    void (async () => {
      try {
        const dict = await import('../data/dictionary');
        const dicts = await dict.loadUserDictionaries();
        if (!alive) return;
        const results = await dict.lookupAll(dicts, word);
        if (!alive) return;
        setHits(results);
        // 只有查不到時才需要建議詞：查到了還列一堆相近詞只是雜訊。
        setNear(dicts.length > 0 ? dict.suggestions(dicts, word) : []);
      } catch {
        // 模組不在、或 localStorage 壞掉：當成「一本辭書都沒有」。
        if (!alive) return;
        setHits([]);
        setNear([]);
      } finally {
        if (alive) setPhase('done');
      }
    })();

    return () => {
      alive = false;
    };
  }, [word]);

  /** 按建議詞：只換查詢字，不關面板。 */
  const pickSuggestion = useCallback((next: string) => {
    setTerm(next);
    setPhase('loading');
    void (async () => {
      try {
        const dict = await import('../data/dictionary');
        const dicts = await dict.loadUserDictionaries();
        setHits(await dict.lookupAll(dicts, next));
        setNear(dicts.length > 0 ? dict.suggestions(dicts, next) : []);
      } catch {
        setHits([]);
        setNear([]);
      } finally {
        setPhase('done');
      }
    })();
  }, []);

  return (
    <BottomSheet open={word !== null} onClose={onClose} title={s.lookUp}>
      <div className="dict-sheet">
        {/* 選到的字放大顯示：使用者要能確認「查的是不是我選的那個詞」。 */}
        <div className="dict-headword t-headline-small">
          {term || word || ''}
        </div>

        {phase === 'loading' ? (
          <div className="dict-status">
            <Spinner />
          </div>
        ) : hits.length > 0 ? (
          <div className="dict-hits">
            {hits.map((hit, index) => (
              <div className="dict-hit" key={`${hit.dict}-${index}`}>
                <div className="t-label-medium dict-hit-source">{hit.dict}</div>
                {/* 釋義可選取複製：查到的例句、譯名常被拿去做筆記。 */}
                <div className="t-body-medium dict-hit-entry">{hit.entry}</div>
              </div>
            ))}
          </div>
        ) : (
          <div className="dict-empty">
            <div className="t-title-medium">
              {s.dictionaryNoResult(term || word || '')}
            </div>
            {near.length > 0 ? (
              <>
                <div className="t-label-medium dict-subhead">
                  {s.dictionarySuggestions}
                </div>
                <div className="dict-chips">
                  {near.map(candidate => (
                    <button
                      type="button"
                      key={candidate}
                      className="dict-chip"
                      onClick={() => pickSuggestion(candidate)}
                    >
                      {candidate}
                    </button>
                  ))}
                </div>
              </>
            ) : (
              /* 沒有任何匯入的辭書時，下一步就是去設定頁匯入一本。 */
              <div className="t-body-small dict-hint">
                {s.dictionaryImportHint}
              </div>
            )}
          </div>
        )}

        <div className="dict-footer">
          <Button
            variant="text"
            icon="menu_book"
            onClick={() => {
              onClose();
              navigate('/settings/dictionaries');
            }}
          >
            {s.dictionaryManage}
          </Button>
        </div>
      </div>
    </BottomSheet>
  );
}

export type {ReaderMode};
