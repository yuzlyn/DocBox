/**
 * 閱讀器的版面引擎。
 *
 * Android 版是手寫在 WebView 裡的 JS；這裡移植的是**行為**，不是程式碼：
 *
 * 1. 兩種運動模型。`paged` 用 CSS 多欄排版，一頁 = 一欄，靠 `scrollLeft` 換頁；
 *    `scroll` 就是自然捲動。直排（vertical-rl）時捲動軸整個轉 90°。
 * 2. 幻影頁（phantom page）：舞台左右各留**整整一頁**的留白。
 *    沒有它，「拖過頭」會撞到捲動邊界然後彈回原位，手感像卡住；
 *    有它，拖過頭只是停在下一頁／上一頁的空白上，放手再歸位，跟紙本書一樣。
 * 3. 翻頁動畫只動合成層：先把 `scrollLeft` **瞬間**跳到目標頁，再對外層 wrapper
 *    套 `translate3d(±delta)` 並用 220ms 過渡回 0。文字在動畫期間完全沒有重新排版，
 *    所以不會有「翻頁時字會跳」的廉價感。
 * 4. 捲動模式用 rAF 手動補間（240ms），不用 `scroll-behavior: smooth`——
 *    後者在主執行緒忙的時候會直接卡住不動，而且不能中途改目標。
 * 5. 點擊分區 左 30% 上一頁 / 右 30% 下一頁 / 中間 40% 換出介面；
 *    直排時左右**反過來**（因為書是往左翻的）。
 * 6. 只有翻頁模式支援拖曳：6px 內不定軸，超過就鎖定單軸，避免斜著拖時頁面亂跳；
 *    拖超過 0.28 頁或速度 ≥ 0.25 px/ms 的甩動才算翻頁。
 */

import {fitSingleImage} from '../singleImage';
import type {ReaderMode} from '../settings/model';

export interface ReaderStyle {
  mode: ReaderMode;
  /** 直排（vertical-rl）。 */
  vertical: boolean;
  /** 字級百分比，100 = 基準 16px。 */
  textScale: number;
  /** 行距，單位是 0.1（13 = 1.3 倍）。 */
  lineHeightTenths: number;
  /** 頁邊留白（px）。 */
  margin: number;
  /** 字型家族；空字串 = 用介面預設。 */
  font: string;
}

export interface ReaderProgress {
  /** 從 1 起算的頁碼（給使用者看的那個）。 */
  page: number;
  pages: number;
  /** 這一章的讀取比例 0–1。 */
  fraction: number;
}

export interface ChapterContent {
  html: string;
  title: string;
}

export interface ReaderEngineOptions {
  chapterCount: number;
  initialChapter?: number;
  /** 初次開啟時要回到的比例（0–1）。只有第一本的第一章會用到它。 */
  initialFraction?: number;
  style: ReaderStyle;
  loadChapter(index: number): Promise<ChapterContent> | ChapterContent;
  /**
   * 把一章的內容放進舞台。預設是 `stage.innerHTML = html`；
   * 有共用 MarkdownRenderer 的呼叫端會覆寫它（一般書是現成 HTML，只有 .md 要渲染）。
   */
  renderChapter?(
    stage: HTMLElement,
    chapter: ChapterContent,
    index: number,
  ): void;
  onProgress?(progress: ReaderProgress): void;
  onChapterChange?(index: number, title: string): void;
  onToggleChrome?(): void;
  onLoadingChange?(loading: boolean): void;
  onChapterError?(error: unknown, index: number): void;
}

const TURN_MS = 220;
const TURN_EASE = 'cubic-bezier(.22,.61,.36,1)';
const GLIDE_MS = 240;
const DRAG_LOCK_PX = 6;
const SWIPE_RATIO = 0.28;
const FLICK_VELOCITY = 0.25;
const BASE_FONT_PX = 17;

export class ReaderEngine {
  private host: HTMLElement | null = null;
  private scroller!: HTMLElement;
  private wrap!: HTMLElement;
  private stage!: HTMLElement;
  private opts: ReaderEngineOptions | null = null;

  private style: ReaderStyle;
  private chapter = 0;
  private page = 0;
  private pages = 1;

  /** 一頁的寬度（＝每次換頁要移動的距離）。 */
  private step = 0;
  /** 直排時 scrollLeft 是負值（RTL 捲動原點在右邊）。 */
  private rtl = false;
  /** 舞台左右各自留的內距（＝設定的頁邊留白）。 */
  private side = 0;
  /** 第 0 頁在捲動軸上的位置。橫排是正一頁，直排則要反推（內容從右邊開始）。 */
  private origin = 0;

  private dragStart: {x: number; y: number; t: number} | null = null;
  private dragAxis: 'x' | 'y' | null = null;
  private dragging = false;
  private loadingToken = 0;
  /** 只在第一次開章時生效的「回到上次位置」比例。 */
  private pendingFraction: number | null = null;
  private turnTimer = 0;
  private glideFrame = 0;
  private resizeObserver: ResizeObserver | null = null;
  private destroyed = false;

  constructor(style: ReaderStyle) {
    this.style = style;
  }

  // ------------------------------------------------------------ 生命週期

  mount(host: HTMLElement, opts: ReaderEngineOptions): void {
    this.host = host;
    this.opts = opts;
    this.style = {...opts.style};

    host.classList.add('reader-viewport');
    host.innerHTML = '';

    this.scroller = document.createElement('div');
    this.scroller.className = 'reader-scroller';

    this.wrap = document.createElement('div');
    this.wrap.className = 'reader-wrap';

    this.stage = document.createElement('div');
    this.stage.className = 'reader-stage';
    this.stage.id = 'content'; // preview.css 的閱讀字體規則掛在 #content 上
    this.stage.classList.add('content');

    this.wrap.appendChild(this.stage);
    this.scroller.appendChild(this.wrap);
    host.appendChild(this.scroller);

    this.pendingFraction =
      typeof opts.initialFraction === 'number' ? opts.initialFraction : null;
    this.applyStyle(this.style);
    this.attach();

    // 章節要非同步載入，先開第一頁。
    void this.openChapter(opts.initialChapter ?? 0, 'start');
  }

  destroy(): void {
    this.destroyed = true;
    this.detach();
    this.cancelTurn();
    this.cancelGlide();
    if (this.resizeObserver) this.resizeObserver.disconnect();
    this.resizeObserver = null;
    if (this.host) this.host.innerHTML = '';
    this.host = null;
    this.opts = null;
  }

  // ------------------------------------------------------------ 樣式與量測

  setStyle(style: ReaderStyle): void {
    const needsLayout =
      style.mode !== this.style.mode ||
      style.vertical !== this.style.vertical ||
      style.textScale !== this.style.textScale ||
      style.lineHeightTenths !== this.style.lineHeightTenths ||
      style.margin !== this.style.margin ||
      style.font !== this.style.font;
    this.style = {...style};
    this.applyStyle(style);
    if (needsLayout) this.repaginate();
  }

  private get paged() {
    return (
      this.style.mode === 'paged' ||
      this.stage.classList.contains('singleImagePage')
    );
  }

  private applyStyle(style: ReaderStyle): void {
    if (!this.host) return;
    const reading = this.paged;
    this.host.dataset.mode = reading ? 'paged' : 'scroll';
    this.host.classList.toggle('is-paged', reading);
    this.host.classList.toggle('is-scroll', !reading);
    this.host.classList.toggle('is-vertical', style.vertical);

    // 翻頁模式兩個方向都不給瀏覽器自己捲（換頁由 scrollLeft 控制）；
    // 捲動模式只開一個軸，直排時那個軸是水平的。
    this.scroller.style.overflowX = reading
      ? 'hidden'
      : style.vertical
        ? 'auto'
        : 'hidden';
    this.scroller.style.overflowY = reading
      ? 'hidden'
      : style.vertical
        ? 'hidden'
        : 'auto';

    // 字級一定要是真的 font-size，不能靠 -webkit-text-size-adjust：
    // viewport 設了 width=device-width 之後瀏覽器就忽略它了。
    const fontSize = (BASE_FONT_PX * style.textScale) / 100;
    this.stage.style.fontSize = `${fontSize}px`;
    this.stage.style.lineHeight = String(style.lineHeightTenths / 10);
    this.stage.style.fontFamily = style.font || '';
    this.host.style.setProperty('--reader-font-size', `${fontSize}px`);
    this.host.style.setProperty('--reader-margin', `${style.margin}px`);
  }

  /** 量測視窗並重算欄寬／頁寬。 */
  private measureViewport(): {span: number; length: number} {
    const rect = this.scroller.getBoundingClientRect();
    // 直排時「一頁」是橫向的一條，所以頁寬看的是寬度；橫排也一樣。
    // 兩者的差別只在文字在頁內是從上往下還是從左往右排。
    return {
      span: Math.max(160, Math.round(rect.width)),
      length: Math.max(160, Math.round(rect.height)),
    };
  }

  /**
   * 重新排版。
   *
   * 關鍵：**水平分頁要用 `column-count`，不能用 `column-width`。**
   * 用 `column-width` 時瀏覽器會自己決定實際欄寬（會把餘數吸掉、也可能多排一欄），
   * 每頁的 `scrollLeft` 就會累積誤差，翻到後面會愈翻愈偏。
   * 這裡先用 column-width 試排一次算出頁數，再用 column-count 把它鎖死。
   */
  repaginate(): void {
    if (!this.host || !this.stage) return;
    this.cancelTurn();
    const keep = this.page;

    if (!this.paged) {
      this.pages = 1;
      this.step = 0;
      this.wrap.style.paddingInline = '';
      this.stage.style.width = '';
      this.stage.style.height = '';
      this.stage.style.columnCount = '';
      this.stage.style.columnWidth = '';
      this.stage.style.columnGap = '';
      this.stage.style.paddingInline = '0px';
      this.stage.style.paddingBlock = '';
      this.stage.style.columnCount = '';
      this.stage.style.columnWidth = '';
      this.stage.style.writingMode = this.style.vertical
        ? 'vertical-rl'
        : 'horizontal-tb';
      this.stage.style.paddingTop = '';
      this.stage.style.paddingBottom = '';
      this.side = 0;
      this.publish();
      return;
    }

    const {span, length} = this.measureViewport();
    const margin = this.style.margin;
    const gap = margin * 2;
    const pageWidth = Math.max(80, span - gap);
    this.rtl = this.style.vertical;
    this.step = span;

    // 左右留白做在舞台的內容盒裡：欄寬固定 span - gap，欄距 gap，
    // 再各補 margin 的內距，第一欄才會從留白處開始而不是貼著螢幕邊。
    this.side = margin;

    const stage = this.stage;
    if (stage.classList.contains('singleImagePage')) {
      stage.style.width = `${span}px`;
      stage.style.height = `${length}px`;
      this.wrap.style.paddingInline = `${span}px`;
      this.pages = 1;
      this.side = this.page = 0;
      this.origin = this.measureOrigin(span, 0);
      this.scrollToPage(0, false);
      this.publish();
      return;
    }
    stage.style.writingMode = this.style.vertical
      ? 'vertical-rl'
      : 'horizontal-tb';
    stage.style.textOrientation = this.style.vertical ? 'mixed' : '';
    stage.style.columnGap = `${gap}px`;
    stage.style.columnFill = 'auto';
    stage.style.paddingInline = this.style.vertical ? '' : `${margin}px`;
    stage.style.paddingTop = this.style.vertical ? `${margin}px` : '';
    stage.style.paddingBottom = this.style.vertical ? `${margin}px` : '';
    stage.style.height = `${length}px`;

    /*
     * 直排走另一條路。
     *
     * CSS 分欄的「欄寬」是**行內尺寸**：橫排是寬、直排是高。在 vertical-rl 裡
     * 分欄會沿行內軸（上下）疊出一堆扁欄，跟「一頁是一條橫向的紙」正好相反，
     * 實測 column-count 只會讓段落漲成整個容器寬、完全不分頁。
     * 所以直排不用分欄：把高度鎖成視窗高，讓文字自然往下排、滿了就換行往左走，
     * 舞台的寬度就是整章的總長，頁數 = 總寬 ÷ 一頁。
     */
    if (this.style.vertical) {
      stage.style.columnCount = '';
      stage.style.columnWidth = '';
      stage.style.paddingLeft = '';
      stage.style.paddingRight = '';
      stage.style.width = 'auto';
      void stage.offsetWidth;
      // 舞台是 content-box 之外的東西嗎？不是：這裡量的是含內距的外框，
      // 直排的左右留白交給外層 wrap，舞台本身沒有水平內距。
      const natural = Math.max(pageWidth, stage.getBoundingClientRect().width);
      const trial = Math.max(1, Math.ceil(natural / this.step - 0.02));
      stage.style.width = `${trial * this.step}px`;
      void stage.offsetWidth;
      this.pages = trial;
      this.wrap.style.paddingInline = `${span}px`;
      void this.stage.offsetWidth;
      this.origin = this.measureOrigin(span, margin);
      this.page = Math.min(Math.max(0, keep), this.pages - 1);
      this.scrollToPage(this.page, false);
      this.publish();
      return;
    }

    // ── 試排：把分欄完全關掉，只固定「行長」那一軸，量出整章的自然長度。
    stage.style.columnCount = '';
    stage.style.columnWidth = '';
    stage.style.width = `${pageWidth}px`;
    stage.style.height = 'auto';
    void stage.offsetWidth;

    const cs = getComputedStyle(stage);
    const padBlock = parseFloat(cs.paddingTop) + parseFloat(cs.paddingBottom);
    const rect = stage.getBoundingClientRect();
    const lineLen = Math.max(80, length - padBlock);
    const natural = rect.height - padBlock;
    const trial = Math.max(1, Math.ceil(natural / lineLen - 0.02));

    // ── 鎖定：用 column-count 把欄數固定住，一頁剛好等於 step。
    stage.style.height = `${length}px`;
    stage.style.columnCount = String(trial);
    stage.style.width = `${trial * this.step - gap + this.side * 2}px`;
    void stage.offsetWidth;
    this.pages = trial;

    // 幻影頁：舞台左右各一頁的留白，讓「拖過頭」有地方停。
    this.wrap.style.paddingInline = `${span}px`;
    void this.stage.offsetWidth;

    this.origin = this.measureOrigin(span, margin);
    this.page = Math.min(Math.max(0, keep), this.pages - 1);
    this.scrollToPage(this.page, false);
    this.publish();
  }

  // ------------------------------------------------------------ 章節

  async openChapter(
    index: number,
    at: 'start' | 'end' | number,
  ): Promise<void> {
    const opts = this.opts;
    if (!opts || this.destroyed) return;
    if (index < 0 || index >= opts.chapterCount) return;

    const token = ++this.loadingToken;
    opts.onLoadingChange?.(true);
    let chapter: ChapterContent;
    try {
      chapter = await opts.loadChapter(index);
    } catch (error) {
      if (!this.destroyed && token === this.loadingToken) {
        opts.onLoadingChange?.(false);
        opts.onChapterError?.(error, index);
      }
      return;
    }
    // 使用者可能已經又翻了兩章；舊的結果直接丟掉，否則會把畫面搶回去。
    if (token !== this.loadingToken || this.destroyed || !this.host) return;

    this.cancelTurn();
    this.chapter = index;
    this.page = 0;
    this.stage.innerHTML = '';
    const renderer = opts.renderChapter;
    if (renderer) renderer(this.stage, chapter, index);
    else this.stage.innerHTML = chapter.html;

    const image = fitSingleImage(this.stage);
    this.applyStyle(this.style);
    this.repaginate();
    if (!this.paged) this.scroller.scrollTo(0, 0);
    if (image) {
      try {
        await image.decode();
      } catch (error) {
        if (!this.destroyed && token === this.loadingToken) {
          opts.onLoadingChange?.(false);
          opts.onChapterError?.(error, index);
        }
        return;
      }
      if (token !== this.loadingToken || this.destroyed || !this.host) return;
    }

    let target =
      at === 'start'
        ? 0
        : at === 'end'
          ? Math.max(0, this.pages - 1)
          : Math.min(at, Math.max(0, this.pages - 1));

    // 「回到上次位置」只在第一次開章生效；之後使用者的翻頁不能被它蓋掉。
    const restore = this.pendingFraction;
    if (restore !== null && index === (opts.initialChapter ?? 0)) {
      this.pendingFraction = null;
      if (!this.paged) {
        const scrollable = this.style.vertical
          ? this.scroller.scrollWidth - this.scroller.clientWidth
          : this.scroller.scrollHeight - this.scroller.clientHeight;
        if (this.style.vertical)
          this.scroller.scrollLeft = -(scrollable * restore);
        else this.scroller.scrollTop = scrollable * restore;
      } else {
        target = Math.round(restore * Math.max(0, this.pages - 1));
      }
    }

    if (this.paged) this.scrollToPage(target, false);
    opts.onLoadingChange?.(false);
    opts.onChapterChange?.(index, chapter.title);
    this.publish();
  }

  goChapter(index: number): void {
    if (index === this.chapter && this.page === 0) return;
    void this.openChapter(index, 'start');
  }

  get chapterIndex(): number {
    return this.chapter;
  }

  // ------------------------------------------------------------ 換頁

  next(): void {
    if (!this.opts) return;
    if (!this.paged) {
      this.glideBy(this.style.vertical ? -1 : 1);
      return;
    }
    if (this.page < this.pages - 1) this.scrollToPage(this.page + 1, true);
    else if (this.chapter < this.opts.chapterCount - 1)
      void this.openChapter(this.chapter + 1, 'start');
  }

  prev(): void {
    if (!this.opts) return;
    if (!this.paged) {
      this.glideBy(this.style.vertical ? 1 : -1);
      return;
    }
    if (this.page > 0) this.scrollToPage(this.page - 1, true);
    else if (this.chapter > 0) void this.openChapter(this.chapter - 1, 'end');
  }

  goTop(): void {
    void this.openChapter(0, 'start');
  }

  /** 重新回到目前這一章的頁首（換行距／字型後想回到段首時用）。 */
  reload(): void {
    void this.openChapter(this.chapter, 'start');
  }

  state(): ReaderProgress & {chapter: number; mode: ReaderMode} {
    return {
      page: this.page + 1,
      pages: this.pages,
      fraction: this.fractionOf(),
      chapter: this.chapter,
      mode: this.style.mode,
    };
  }

  private fractionOf(): number {
    if (!this.paged) {
      const scrollable = this.style.vertical
        ? this.scroller.scrollWidth - this.scroller.clientWidth
        : this.scroller.scrollHeight - this.scroller.clientHeight;
      if (scrollable <= 0) return 0;
      const lived = this.style.vertical
        ? Math.abs(this.scroller.scrollLeft)
        : this.scroller.scrollTop;
      return clamp01(lived / scrollable);
    }
    if (this.pages <= 1) return 0;
    return clamp01(this.page / (this.pages - 1));
  }

  private publish(): void {
    this.opts?.onProgress?.({
      page: this.page + 1,
      pages: this.pages,
      fraction: this.fractionOf(),
    });
  }

  /**
   * 量出「第 0 頁」在捲動軸上的位置。
   *
   * 橫排時內容從左邊開始，第一頁固定是正一頁（左邊那一頁是幻影）。
   * 直排時內容從**右邊**開始，捲動軸的方向相反，位置只能從實際版面反推：
   * 把舞台的右緣對齊「視窗寬度 − 頁邊留白」，那個 scrollLeft 就是第一頁。
   * 用量的而不是算的，是因為瀏覽器對 vertical-rl 的 column 邊界取整不一致。
   */
  private measureOrigin(span: number, margin: number): number {
    if (!this.rtl) return this.step;
    const scRect = this.scroller.getBoundingClientRect();
    const stageRect = this.stage.getBoundingClientRect();
    const wanted = scRect.left + span - margin;
    return this.scroller.scrollLeft + (stageRect.right - wanted);
  }

  /** 第 i 頁在捲動軸上的位置（含幻影頁）。 */
  private offsetFor(index: number): number {
    if (this.rtl) return this.origin - this.step * index;
    return this.step * (index + 1);
  }

  private scrollToPage(index: number, animate: boolean): void {
    const clamped = Math.min(Math.max(0, index), Math.max(0, this.pages - 1));
    const from = this.currentOffset();
    const to = this.offsetFor(clamped);
    this.page = clamped;
    if (animate && Math.abs(to - from) > 1) this.animateTurn(from, to);
    else this.scroller.scrollLeft = to;
    this.publish();
  }

  private currentOffset(): number {
    return this.scroller.scrollLeft;
  }

  /**
   * 翻頁動畫。
   *
   * 先瞬間把捲動位置跳到新頁（文字因此不會在中間被重排），
   * 再讓 wrapper 從「反方向的一頁外」滑回 0。整個過程只有 transform 在動，
   * 屬於合成執行緒的工作，主執行緒再忙也不會掉格。
   */
  private animateTurn(from: number, to: number): void {
    this.cancelTurn();
    const delta = to - from;
    this.scroller.scrollLeft = to;
    this.wrap.style.transition = 'none';
    this.wrap.style.transform = `translate3d(${delta}px, 0, 0)`;
    void this.wrap.offsetWidth; // 強制一次樣式計算，否則下面這步會被瀏覽器合併掉
    this.wrap.style.transition = `transform ${TURN_MS}ms ${TURN_EASE}`;
    this.wrap.style.transform = 'translate3d(0, 0, 0)';
    this.turnTimer = window.setTimeout(() => {
      this.wrap.style.transition = '';
      this.wrap.style.transform = '';
      this.turnTimer = 0;
    }, TURN_MS + 20);
  }

  private cancelTurn(): void {
    if (this.turnTimer) {
      window.clearTimeout(this.turnTimer);
      this.turnTimer = 0;
    }
    if (this.wrap) {
      this.wrap.style.transition = '';
      this.wrap.style.transform = '';
    }
  }

  private cancelGlide(): void {
    if (this.glideFrame) {
      cancelAnimationFrame(this.glideFrame);
      this.glideFrame = 0;
    }
  }

  /** 捲動模式的一次「換頁」＝平滑捲動 90% 可視高度的距離。 */
  private glideBy(direction: 1 | -1): void {
    const vertical = this.style.vertical;
    const amount = 0.9;
    if (vertical) {
      const target =
        this.scroller.scrollLeft +
        direction * amount * this.scroller.clientWidth;
      this.glideTo(target, 'x');
    } else {
      const from = this.scroller.scrollTop;
      const max = this.scroller.scrollHeight - this.scroller.clientHeight;
      const target = from + direction * amount * this.scroller.clientHeight;
      if (direction > 0 && from >= max - 2) {
        if (this.opts && this.chapter < this.opts.chapterCount - 1) {
          this.glideTo(max, 'y');
        }
        return;
      }
      if (direction < 0 && from <= 2 && this.chapter > 0) {
        this.glideTo(0, 'y');
        return;
      }
      this.glideTo(target, 'y');
    }
  }

  /**
   * rAF 補間。
   *
   * 不用 `scroll-behavior: smooth`：主執行緒一忙它就停住，
   * 而且沒有辦法在連續點擊時改目標（會排隊變成一次很久的捲動）。
   */
  private glideTo(target: number, axis: 'x' | 'y'): void {
    this.cancelGlide();
    const scroller = this.scroller;
    const from = axis === 'x' ? scroller.scrollLeft : scroller.scrollTop;
    const span =
      axis === 'x'
        ? scroller.scrollWidth - scroller.clientWidth
        : scroller.scrollHeight - scroller.clientHeight;
    const to =
      axis === 'x' && this.rtl
        ? Math.min(0, target)
        : Math.min(span, Math.max(0, target));
    const distance = to - from;
    if (Math.abs(distance) < 1) return;
    const started = performance.now();

    const tick = (now: number) => {
      const k = Math.min(1, (now - started) / GLIDE_MS);
      const eased = 1 - (1 - k) * (1 - k);
      if (axis === 'x') scroller.scrollLeft = from + distance * eased;
      else scroller.scrollTop = from + distance * eased;
      if (k < 1) {
        this.glideFrame = requestAnimationFrame(tick);
      } else {
        this.glideFrame = 0;
        this.publish();
      }
    };
    this.glideFrame = requestAnimationFrame(tick);
  }

  // ------------------------------------------------------------ 手勢

  private attach(): void {
    this.scroller.addEventListener('pointerdown', this.onPointerDown);
    this.scroller.addEventListener('pointermove', this.onPointerMove);
    this.scroller.addEventListener('pointerup', this.onPointerUp);
    this.scroller.addEventListener('pointercancel', this.onPointerCancel);
    this.scroller.addEventListener('scroll', this.onScroll, {passive: true});

    if (typeof ResizeObserver !== 'undefined') {
      this.resizeObserver = new ResizeObserver(() => {
        // 只有尺寸真的變了才重排；手機的網址列收合會連續觸發，重排一次就夠。
        this.repaginate();
      });
      this.resizeObserver.observe(this.scroller);
    }
  }

  private detach(): void {
    if (!this.scroller) return;
    this.scroller.removeEventListener('pointerdown', this.onPointerDown);
    this.scroller.removeEventListener('pointermove', this.onPointerMove);
    this.scroller.removeEventListener('pointerup', this.onPointerUp);
    this.scroller.removeEventListener('pointercancel', this.onPointerCancel);
    this.scroller.removeEventListener('scroll', this.onScroll);
  }

  private onScroll = (): void => {
    if (this.paged) {
      // 翻頁模式的捲動位置只有我們自己會改；但在 RTL／瀏覽器回彈時仍可能被動到，
      // 這裡只同步頁碼，不做任何版面工作。
      const index = this.indexFromOffset(this.currentOffset());
      if (index !== this.page) {
        this.page = index;
        this.publish();
      }
      return;
    }
    this.publish();
  };

  private indexFromOffset(offset: number): number {
    if (this.step <= 0) return 0;
    const raw = this.rtl ? this.origin - offset : offset - this.step;
    const index = Math.round(raw / this.step);
    return Math.min(Math.max(0, index), Math.max(0, this.pages - 1));
  }

  private onPointerDown = (event: PointerEvent): void => {
    if (event.button !== 0) return;
    this.cancelTurn();
    this.dragStart = {x: event.clientX, y: event.clientY, t: performance.now()};
    this.dragAxis = null;
    this.dragging = false;
  };

  private onPointerMove = (event: PointerEvent): void => {
    if (!this.dragStart) return;
    const dx = event.clientX - this.dragStart.x;
    const dy = event.clientY - this.dragStart.y;

    if (!this.dragAxis) {
      if (Math.abs(dx) < DRAG_LOCK_PX && Math.abs(dy) < DRAG_LOCK_PX) return;
      // 6px 之後才鎖軸：太早鎖會讓想垂直捲動的人一碰就往旁邊翻。
      this.dragAxis = Math.abs(dx) >= Math.abs(dy) ? 'x' : 'y';
    }
    if (this.dragAxis !== 'x') return;
    if (!this.paged) return;

    this.dragging = true;
    this.wrap.style.transition = 'none';
    this.wrap.style.transform = `translate3d(${dx}px, 0, 0)`;
  };

  private onPointerUp = (event: PointerEvent): void => {
    const start = this.dragStart;
    this.dragStart = null;
    if (!start) return;

    const dx = event.clientX - start.x;
    const dy = event.clientY - start.y;
    const elapsed = Math.max(1, performance.now() - start.t);

    if (this.dragging) {
      this.dragging = false;
      this.wrap.style.transition = '';
      this.wrap.style.transform = '';
      const speed = Math.abs(dx) / elapsed;
      const passed = Math.abs(dx) > this.step * SWIPE_RATIO;
      const flick = Math.abs(dx) > 24 && speed >= FLICK_VELOCITY;
      if (passed || flick) {
        this.swipeTurn(dx);
      } else {
        // 沒過門檻：把手感補回來，不要留下位移。
        this.scrollToPage(this.page, false);
      }
      return;
    }

    if (Math.abs(dx) > DRAG_LOCK_PX || Math.abs(dy) > DRAG_LOCK_PX) return;
    this.tapAt(event.clientX);
  };

  private onPointerCancel = (): void => {
    this.dragStart = null;
    this.dragging = false;
    this.wrap.style.transform = '';
    if (this.paged) this.scrollToPage(this.page, false);
  };

  private swipeTurn(dx: number): void {
    // 直排時「往前翻」是往右拖，所以方向要反過來。
    const forward = this.style.vertical ? dx > 0 : dx < 0;
    if (forward) this.next();
    else this.prev();
  }

  private tapAt(clientX: number): void {
    if (!this.host) return;
    const rect = this.host.getBoundingClientRect();
    if (rect.width <= 0) return;
    const ratio = (clientX - rect.left) / rect.width;
    // 直排時書往左翻，左邊那一條是「下一頁」。
    const leftIsNext = this.style.vertical;
    if (ratio < 0.3) {
      if (leftIsNext) this.next();
      else this.prev();
    } else if (ratio > 0.7) {
      if (leftIsNext) this.prev();
      else this.next();
    } else {
      this.opts?.onToggleChrome?.();
    }
  }
}

function clamp01(value: number): number {
  if (Number.isNaN(value)) return 0;
  return Math.min(1, Math.max(0, value));
}
