/**
 * Markdown 渲染 + 後處理。
 *
 * 移植自 `DocBox/preview-engine/entry.js`。這不是「重新設計一個好看的預覽」，
 * 而是把同一套 markdown-it 設定、同一個 sanitize 白名單、同一個目錄產生規則搬過來，
 * 這樣同一份 `.md` 在手機與 PWA 上排出來的字是同一份。
 *
 * 三個必須一致的細節：
 *
 * 1. **外掛組合**：task-lists / footnote / mark / sub / sup / attrs / deflist / anchor。
 *    少一個，使用者的筆記就會從「支援」變成「不支援」。
 * 2. **sanitize 白名單**：只拿掉會執行、會外連、會改骨架的標籤，其餘內聯 HTML 保留。
 *    因為這份 Markdown 是使用者自己寫的，刪太多等於刪他的內容。
 * 3. **目錄門檻 >= 2 個標題**才插入。一個標題就插目錄只是多一塊噪音。
 */

import MarkdownIt from 'markdown-it';
import taskLists from 'markdown-it-task-lists';
import footnote from 'markdown-it-footnote';
import mark from 'markdown-it-mark';
import sub from 'markdown-it-sub';
import sup from 'markdown-it-sup';
import attrs from 'markdown-it-attrs';
import deflist from 'markdown-it-deflist';
import anchor from 'markdown-it-anchor';
import hljs from 'highlight.js/lib/common';
// 直接沿用 App 的預覽樣式表：兩邊排出來才會是同一份。檔名刻意保持 .css。
import previewCss from './preview.css?inline';

// ---------------------------------------------------------------- 數學語法

interface MdState {
  src: string;
  pos: number;
  posMax: number;
  push: (type: string, tag: string, nesting: number) => {content: string};
}

function mathInlineRule(state: MdState, silent: boolean): boolean {
  const src = state.src;
  const pos = state.pos;
  if (src.charCodeAt(pos) !== 36) return false;
  if (src.charCodeAt(pos + 1) === 36) return false;
  let end = pos + 1;
  while (end < state.posMax) {
    const c = src.charCodeAt(end);
    if (c === 10) return false;
    if (c === 36 && src.charCodeAt(end - 1) !== 92) break;
    end++;
  }
  if (end >= state.posMax || src.charCodeAt(end) !== 36) return false;
  if (end === pos + 1) return false;
  if (!silent)
    state.push('math_inline', 'span', 0).content = src.slice(pos + 1, end);
  state.pos = end + 1;
  return true;
}

interface MdBlockState {
  bMarks: number[];
  eMarks: number[];
  tShift: number[];
  src: string;
  push: (
    type: string,
    tag: string,
    nesting: number,
  ) => {content: string; map?: number[]};
  line: number;
}

function mathBlockRule(
  state: MdBlockState,
  startLine: number,
  endLine: number,
  silent: boolean,
): boolean {
  const start = state.bMarks[startLine] + state.tShift[startLine];
  const max = state.eMarks[startLine];
  const first = state.src.slice(start, max).trim();
  if (first.slice(0, 2) !== '$$') return false;
  if (silent) return true;

  const singleLine = first.length > 2 && first.slice(-2) === '$$';
  const lines: string[] = [];
  let next = startLine;
  let closed = singleLine;

  if (singleLine) {
    lines.push(first.slice(2, -2));
  } else {
    if (first.length > 2) lines.push(first.slice(2));
    next = startLine + 1;
    while (next < endLine) {
      const s = state.bMarks[next] + state.tShift[next];
      const e = state.eMarks[next];
      const line = state.src.slice(s, e).trim();
      if (line.slice(-2) === '$$') {
        const tail = line.slice(0, -2).trim();
        if (tail) lines.push(tail);
        closed = true;
        break;
      }
      lines.push(state.src.slice(s, e));
      next++;
    }
  }
  if (!closed) return false;
  state.line = next + 1;
  const token = state.push('math_block', 'div', 0);
  token.content = lines.join('\n');
  token.map = [startLine, state.line];
  return true;
}

// ---------------------------------------------------------------- 實例

export interface PreviewConfig {
  flavor: 'GITHUB' | 'COMMONMARK';
  showToc: boolean;
  syntaxHighlight: boolean;
  headingAnchors: boolean;
  /** 目錄標題文字。Android 版寫死「目錄」，PWA 版跟隨介面語言。 */
  tocTitle: string;
}

const baseConfig: PreviewConfig = {
  flavor: 'GITHUB',
  showToc: true,
  syntaxHighlight: true,
  headingAnchors: false,
  tocTitle: '目錄',
};

function buildMd(flavor: 'GITHUB' | 'COMMONMARK', syntaxHighlight: boolean) {
  const md = new MarkdownIt(
    flavor === 'COMMONMARK' ? 'commonmark' : 'default',
    {
      html: true,
      linkify: true,
      typographer: false,
      breaks: flavor !== 'COMMONMARK',
      highlight: syntaxHighlight
        ? (str: string, lang: string) => {
            if (!lang) return '';
            const language = lang.toLowerCase().split(/\s+/)[0];
            if (!language || !hljs.getLanguage(language)) return '';
            try {
              return hljs.highlight(str, {language, ignoreIllegals: true})
                .value;
            } catch {
              return '';
            }
          }
        : undefined,
    },
  );
  md.use(taskLists, {enabled: true, label: true});
  md.use(footnote);
  md.use(mark);
  md.use(sub);
  md.use(sup);
  md.use(attrs);
  md.use(deflist);
  md.use(anchor, {
    level: [1, 2, 3, 4, 5, 6],
    slugify: (s: string) => slugify(s),
  });

  md.inline.ruler.after('emphasis', 'math_inline', mathInlineRule as never);
  md.block.ruler.after('blockquote', 'math_block', mathBlockRule as never, {
    alt: ['paragraph', 'reference', 'blockquote', 'list'],
  });
  /*
   * 公式的輸出**必須保留分隔符**，不能只吐純文字。
   *
   * 這是踩過的坑：原本輸出 `<span class="math-inline">a^2+b^2</span>`，
   * 看起來很乾淨，但 MathJax 是靠 `$…$` / `$$…$$` 認公式的——
   * 分隔符被我們拿掉了，它就掃不到任何東西，`typesetPromise()` 回得來
   * 但一個 `mjx-container` 都不會產生。畫面因此永遠是原始 LaTeX 文字。
   *
   * 保留 `$` 也讓「沒載到 MathJax」的情況更誠實：使用者看到的就是
   * 他自己輸入的 `$a^2$`，而不是被剝掉符號後看起來像壞掉的 `a^2`。
   */
  md.renderer.rules.math_inline = (tokens, idx) =>
    `<span class="math-inline">$${escapeHtml(tokens[idx].content)}$</span>`;
  md.renderer.rules.math_block = (tokens, idx) =>
    `<div class="math-block">$$${escapeHtml(tokens[idx].content)}$$</div>`;
  return md;
}

export function escapeHtml(s: string): string {
  return String(s)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

/** 標題 slug。保留中日韓字，讓 `#前言` 的錨點是可讀的。 */
function slugify(text: string): string {
  return (
    text
      .trim()
      .toLowerCase()
      .replace(/\s+/g, '-')
      .replace(/[^\p{L}\p{N}\-_]/gu, '') || 'section'
  );
}

// ---------------------------------------------------------------- 後處理

const BLOCKED_TAGS =
  'script,iframe,frame,frameset,object,embed,applet,link,meta,base,form';
const URL_ATTRS: Record<string, 1> = {
  href: 1,
  src: 1,
  action: 1,
  formaction: 1,
  'xlink:href': 1,
};
const BAD_URL = /^\s*(javascript|vbscript|data:text\/html)/i;

function sanitizeHtml(root: HTMLElement): void {
  root.querySelectorAll(BLOCKED_TAGS).forEach(node => {
    node.parentNode?.removeChild(node);
  });
  root.querySelectorAll('*').forEach(el => {
    const attributes = el.attributes;
    if (!attributes || !attributes.length) return;
    for (let i = attributes.length - 1; i >= 0; i--) {
      const name = attributes[i].name.toLowerCase();
      const value = attributes[i].value || '';
      if (name.indexOf('on') === 0 || name === 'srcdoc') {
        el.removeAttribute(attributes[i].name);
      } else if (URL_ATTRS[name] && BAD_URL.test(value)) {
        el.removeAttribute(attributes[i].name);
      }
    }
    if (el.tagName === 'STYLE' && /@import/i.test(el.textContent || '')) {
      el.textContent = (el.textContent || '').replace(/@import[^;]*;/gi, '');
    }
  });
}

export interface PostProcessOptions {
  showToc: boolean;
  headingAnchors: boolean;
  tocTitle: string;
  copyLabel: string;
  copiedLabel: string;
}

function postProcess(root: HTMLElement, opts: PostProcessOptions): void {
  sanitizeHtml(root);

  root.querySelectorAll('table').forEach(table => {
    if (
      table.parentNode &&
      (table.parentNode as HTMLElement).classList?.contains('table-wrap')
    )
      return;
    const wrapper = document.createElement('div');
    wrapper.className = 'table-wrap';
    table.parentNode?.insertBefore(wrapper, table);
    wrapper.appendChild(table);
  });

  const headings: {level: number; id: string; text: string}[] = [];
  root.querySelectorAll('h1,h2,h3,h4,h5,h6').forEach((heading, i) => {
    const level = Number(heading.tagName.charAt(1));
    let id = slugify(heading.textContent || '');
    if (!id) id = `section-${i}`;
    let suffix = 2;
    while (root.querySelector(`#${CSS.escape(id)}`)) {
      id = `${slugify(heading.textContent || '')}-${suffix}`;
      suffix++;
    }
    heading.id = id;
    headings.push({level, id, text: heading.textContent || ''});
    if (opts.headingAnchors) {
      const anchorEl = document.createElement('a');
      anchorEl.className = 'heading-anchor';
      anchorEl.href = `#${id}`;
      anchorEl.textContent = '#';
      heading.appendChild(anchorEl);
    }
  });

  if (opts.showToc && headings.length >= 2) {
    const nav = document.createElement('nav');
    nav.className = 'toc';
    const title = document.createElement('div');
    title.className = 'toc-title';
    title.textContent = opts.tocTitle;
    nav.appendChild(title);
    const list = document.createElement('ul');
    headings.forEach(h => {
      const li = document.createElement('li');
      li.className = `toc-l${Math.min(h.level, 3)}`;
      const link = document.createElement('a');
      link.href = `#${h.id}`;
      link.textContent = h.text;
      li.appendChild(link);
      list.appendChild(li);
    });
    nav.appendChild(list);
    root.insertBefore(nav, root.firstChild);
  }

  root.querySelectorAll('a[href]').forEach(a => {
    const href = a.getAttribute('href') || '';
    if (/^\s*(javascript|data|vbscript):/i.test(href)) {
      a.removeAttribute('href');
      return;
    }
    a.setAttribute('rel', 'noopener noreferrer');
    if (/^https?:\/\//i.test(href)) a.setAttribute('target', '_blank');
  });

  root.querySelectorAll('img').forEach(img => {
    img.setAttribute('loading', 'lazy');
    img.addEventListener('error', () => img.classList.add('img-broken'));
  });

  // 程式碼複製鈕。Android 版靠 `window.AndroidClipboard` 橋接；PWA 直接用
  // navigator.clipboard，所以這個按鈕在這裡才真的能用。
  root.querySelectorAll('pre').forEach(pre => {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'copy-btn';
    btn.textContent = opts.copyLabel;
    btn.addEventListener('click', () => {
      const code = pre.querySelector('code') || pre;
      const text = code.textContent || '';
      const done = () => {
        btn.textContent = opts.copiedLabel;
        setTimeout(() => {
          btn.textContent = opts.copyLabel;
        }, 1500);
      };
      if (navigator.clipboard?.writeText) {
        navigator.clipboard
          .writeText(text)
          .then(done)
          .catch(() => {});
      } else {
        const ta = document.createElement('textarea');
        ta.value = text;
        document.body.appendChild(ta);
        ta.select();
        try {
          document.execCommand('copy');
          done();
        } catch {
          /* 剪貼簿不可用就安靜失敗，不擋閱讀 */
        }
        document.body.removeChild(ta);
      }
    });
    pre.appendChild(btn);
  });
}

// ---------------------------------------------------------------- 公開 API

/**
 * 渲染器。一個實例可以被多個畫面共用 —— markdown-it 的實例是無狀態的，
 * 真正有狀態的只有 `postProcess` 讀的設定。
 */
export class MarkdownRenderer {
  private mdGithub;
  private mdCommonMark;
  private cfg: PreviewConfig = {...baseConfig};

  constructor() {
    this.mdGithub = buildMd('GITHUB', true);
    this.mdCommonMark = buildMd('COMMONMARK', true);
  }

  applyConfig(next: Partial<PreviewConfig>): void {
    this.cfg = {...this.cfg, ...next};
  }

  /** 把 Markdown 渲染進容器。回傳渲染後的根元素，方便呼叫端補 MathJax 排版。 */
  render(
    container: HTMLElement,
    markdown: string,
    opts: PostProcessOptions,
  ): HTMLElement {
    const md =
      this.cfg.flavor === 'COMMONMARK' ? this.mdCommonMark : this.mdGithub;
    container.innerHTML = md.render(String(markdown || ''));
    postProcess(container, opts);
    return container;
  }
}

export {previewCss};

// ---------------------------------------------------------------- 直角引號

const EAST_ASIAN = /[\u3040-\u30ff\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]/;
const SKIP_TAGS = new Set(['SCRIPT', 'STYLE', 'CODE', 'PRE', 'TEXTAREA']);

/**
 * 彎引號改排直角引號（“” → 「」）。
 *
 * 為什麼在渲染後做、而不是改 Markdown 原文：原文是使用者自己的檔案，改了就是改內容；
 * 而行內 `code` 與圍籬程式碼裡的引號必須原樣，只有渲染出來的文字節點才分得清哪個是正文。
 *
 * 與閱讀器（`CornerQuotes.kt`）的差別：那邊按**整章**判斷，因為一本書是排版好的成品，
 * 一章之內引號要統一；這邊按**文字節點**判斷，因為筆記是一段段寫的，
 * 而且目錄標題是硬編碼的中文，用它判斷整篇會把所有英文段落的引號也帶走。
 */
export function applyCornerQuotes(root: HTMLElement): void {
  const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null);
  let node: Node | null;
  while ((node = walker.nextNode())) {
    const parent = node.parentNode as HTMLElement | null;
    if (!parent || SKIP_TAGS.has(parent.tagName)) continue;
    const text = node.nodeValue || '';
    // 這一段沒有漢字／假名就放過：純西文的引號本來就該是彎的。
    if (!EAST_ASIAN.test(text)) continue;
    const next = text.replace(/\u201c/g, '「').replace(/\u201d/g, '」');
    if (next !== text) node.nodeValue = next;
  }
}
