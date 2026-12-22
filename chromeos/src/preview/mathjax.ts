/**
 * 按需載入 MathJax。
 *
 * 為什麼要按需：
 * `tex-svg.js` 是 2.1 MB（gzip 後 664 KB）。它只在**筆記含公式**時才
 * 有意義，而多數筆記沒有。把它塞進首屏等同讓所有人為少數人的需求付費。
 *
 * 為什麼不也用 npm 安裝：
 * MathJax 的 bundler 版本需要額外設定（components、tex 擴充），
 * 而 `tex-svg.js` 是官方出的單檔全包版，直接 `<script>` 進去就有
 * 完整的 `window.MathJax`。用 CDN 換成本地檔案都一樣，本地版離線可用。
 *
 * 關鍵設計：**同一個頁面只載入一次**。重複插入 script 會讓 MathJax
 * 重新初始化，把已經排好的公式全部重排，還可能與舊實例打架。
 */

type MathJax = {
  tex?: {
    inlineMath?: string[][];
    displayMath?: string[][];
    processEscapes?: boolean;
  };
  options?: {skipHtmlTags?: string[]};
  startup?: {promise?: Promise<void>; typeset?: boolean};
  typesetPromise?: (elements?: Element[]) => Promise<void>;
  typesetClear?: (elements?: Element[]) => void;
};

declare global {
  interface Window {
    MathJax?: MathJax;
  }
}

/** 這個 URL 對應 `public/tex-svg.js`（Vite 會原樣複製到 dist 根目錄）。 */
const MATHJAX_SRC = '/tex-svg.js';

let loading: Promise<MathJax | null> | null = null;

/** 筆記裡有沒有「值得排版」的公式語法。用最寬鬆的判斷，寧可多載不要漏排。 */
export function hasMath(text: string): boolean {
  // $$...$$（區塊）或 $...$（行內），或 LaTeX 的分隔符寫法。
  return (
    /\$\$[\s\S]+?\$\$/.test(text) ||
    /\$[^$\n]+?\$/.test(text) ||
    /\\\(|\\\[/.test(text)
  );
}

/**
 * 載入 MathJax 並等它初始化完成。
 * 回傳 `null` 代表載入失敗（離線、檔案缺失）——呼叫端必須能接受這件事，
 * 不要讓一個公式把整個預覽卡死。
 */
export function loadMathJax(): Promise<MathJax | null> {
  if (typeof window === 'undefined') return Promise.resolve(null);
  if (window.MathJax?.typesetPromise) return Promise.resolve(window.MathJax);
  if (loading) return loading;

  loading = new Promise(resolve => {
    const existing = document.querySelector<HTMLScriptElement>(
      `script[src="${MATHJAX_SRC}"]`,
    );
    if (existing) {
      // 已經有人在載了，等它的 load 或直接看有沒有現成的。
      if (window.MathJax?.startup?.promise) {
        void window.MathJax.startup.promise.then(() =>
          resolve(window.MathJax ?? null),
        );
        return;
      }
      existing.addEventListener('load', () => resolve(window.MathJax ?? null), {
        once: true,
      });
      existing.addEventListener('error', () => resolve(null), {once: true});
      return;
    }

    /*
     * 設定必須在 script 載入**之前**寫進 window.MathJax，它會在初始化時讀取，
     * 載入之後再改就來不及了。
     *
     * `tex.inlineMath` / `displayMath` 要跟 renderer 輸出的分隔符一致
     * （renderer 吐 `$…$` 與 `$$…$$`）。MathJax 預設也認這兩組，
     * 但明寫出來，未來改分隔符時才會記得兩邊一起改。
     *
     * `skipHtmlTags` 一定要含 pre/code：不然程式碼區塊裡的 `$` 會被當成公式，
     * 那是最常見的「隨手貼一段 shell 就整頁亂掉」。
     */
    window.MathJax = {
      tex: {
        inlineMath: [
          ['$', '$'],
          ['\\(', '\\)'],
        ],
        displayMath: [
          ['$$', '$$'],
          ['\\[', '\\]'],
        ],
        processEscapes: true,
      },
      options: {
        skipHtmlTags: [
          'script',
          'noscript',
          'style',
          'textarea',
          'pre',
          'code',
        ],
      },
      startup: {typeset: false},
    } as MathJax;

    const script = document.createElement('script');
    script.src = MATHJAX_SRC;
    script.async = true;
    script.addEventListener('load', () => {
      const mj = window.MathJax;
      if (!mj?.startup?.promise) {
        resolve(mj ?? null);
        return;
      }
      // `startup.promise` 是 MathJax 自己初始化完成的訊號；
      // 有了它才能呼叫 typesetPromise。
      void mj.startup.promise.then(() => resolve(window.MathJax ?? null));
    });
    script.addEventListener('error', () => resolve(null));
    document.head.appendChild(script);
  });

  return loading;
}

/** 對指定元素排版。載入失敗就安靜跳過，公式以原始文字呈現。 */
export async function typeset(elements: Element[]): Promise<boolean> {
  const mj = await loadMathJax();
  if (!mj?.typesetPromise) return false;
  try {
    mj.typesetClear?.(elements);
    await mj.typesetPromise(elements);
    return true;
  } catch {
    return false;
  }
}
