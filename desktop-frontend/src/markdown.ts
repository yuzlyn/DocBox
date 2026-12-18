import MarkdownIt from "markdown-it";
import mark from "markdown-it-mark";
import footnote from "markdown-it-footnote";
import deflist from "markdown-it-deflist";
import tasks from "markdown-it-task-lists";
import sub from "markdown-it-sub";
import sup from "markdown-it-sup";
import attrs from "markdown-it-attrs";
import tex from "markdown-it-texmath";
import katex from "katex";
import "katex/dist/katex.min.css";
import highlight from "highlight.js/lib/common";

const markdown = new MarkdownIt({ html: true, breaks: true })
  .use(mark)
  .use(footnote)
  .use(deflist)
  .use(tasks)
  .use(sub)
  .use(sup)
  .use(attrs, {
    allowedAttributes: ["title", "lang", "dir", "colspan", "rowspan"],
  })
  .use(tex, { engine: katex, delimiters: ["dollars", "brackets"] });

for (const name of [
  "math_inline",
  "math_inline_double",
  "math_block",
  "math_block_eqno",
]) {
  markdown.renderer.rules[name] = (tokens, index) =>
    `<span data-tex="${name.startsWith("math_block") ? "block" : "inline"}">${markdown.utils.escapeHtml(tokens[index].content)}</span>`;
}
markdown.renderer.rules.fence = (tokens, index) => {
  const token = tokens[index];
  const language = markdown.utils.escapeHtml(token.info.trim().split(/\s/)[0]);
  return `<pre><code data-syntax="${language}">${markdown.utils.escapeHtml(token.content)}</code></pre>`;
};

export function renderMarkdown(text: string) {
  return markdown.render(text);
}

export function typeset(fragment: DocumentFragment) {
  for (const element of fragment.querySelectorAll<HTMLElement>(
    "span[data-tex]",
  )) {
    katex.render(element.textContent ?? "", element, {
      displayMode: element.dataset.tex === "block",
      throwOnError: false,
      trust: false,
      maxSize: 20,
      maxExpand: 500,
      output: "html",
    });
  }
  for (const block of fragment.querySelectorAll<HTMLElement>(
    "pre > code[data-syntax]",
  )) {
    const language = block.dataset.syntax;
    if (language && highlight.getLanguage(language))
      block.innerHTML = highlight.highlight(block.textContent ?? "", {
        language,
        ignoreIllegals: true,
      }).value;
  }
}
