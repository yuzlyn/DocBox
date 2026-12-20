import { parseDocument, DomUtils } from "htmlparser2";
import { selectAll } from "css-select";
import { RE2JS } from "re2js";
import type { AnyNode, Element } from "domhandler";
import {
  page,
  link,
  site,
  type Source,
  type Auth,
  type Rules,
} from "./transport";
import table from "./trad-simp.tsv?raw";
const variants = new Map(
  table
    .trim()
    .split(/\r?\n/)
    .map((v) => [v[0], v[2]]),
);
export function fold(text: string) {
  return text
    .toLowerCase()
    .replace(/[\u3400-\u9fff]/g, (c) => variants.get(c) || c);
}
export function root(text: string): unknown {
  return /^[\[{]/.test(text) ? JSON.parse(text) : parseDocument(text);
}
function css(node: unknown, sel: string) {
  const index = sel.match(/\.(\d+)$/)?.[1];
  sel = sel
    .replace(/^@css:/i, "")
    .replace(/^class\./, ".")
    .replace(/^id\./, "#")
    .replace(/^tag\./, "")
    .replace(/\.[0-9]+$/, "")
    .replace(/(\*?=)(\/[^\]]*)\]/g, '$1"$2"]');
  const found = selectAll<AnyNode, Element>(sel, node as AnyNode);
  return index ? found.slice(+index, +index + 1) : found;
}
function values(item: unknown, path: string): unknown[] {
  let data = [item];
  for (const key of path
    .slice(1)
    .replace(/\[(\d+|\*)\]/g, ".$1")
    .split(".")
    .filter(Boolean)) {
    data = data.flatMap((v) =>
      key === "*" && Array.isArray(v)
        ? v
        : v && typeof v === "object" && Object.hasOwn(v, key)
          ? [(v as Record<string, unknown>)[key]]
          : [],
    );
  }
  return data.flat();
}
export function rows(item: unknown, rule: string) {
  for (let part of rule.split("||")) {
    const reverse = part.startsWith("-");
    if (reverse) part = part.slice(1);
    const found = part.startsWith("$") ? values(item, part) : css(item, part);
    if (found.length) return reverse ? found.reverse() : found;
  }
  return [];
}
function read(node: Element, key: string): string {
  if (key === "previousFont") {
    for (let prev = node.prev; prev; prev = prev.prev)
      if ("name" in prev && prev.name === "font")
        return DomUtils.textContent(prev);
    return "";
  }
  if (key === "previousText")
    return node.prev?.type === "text" ? node.prev.data : "";
  if (key === "textNodes")
    return node.children
      .filter((c) => c.type === "text")
      .map((c) => DomUtils.textContent(c))
      .join("\n");
  if (key === "html") return DomUtils.getInnerHTML(node);
  if (key === "text") return DomUtils.textContent(node);
  return node.attribs?.[key.toLowerCase()] || "";
}
const patterns = new Map<string, RE2JS>();
export function field(item: unknown, rule = ""): string {
  for (const part of rule.split("||").filter(Boolean)) {
    const [path, pattern, replacement = ""] = part.split("##");
    let result = "";
    if (path.startsWith("$"))
      result = values(item, path)
        .filter((v) => typeof v === "string" || typeof v === "number")
        .join("\n");
    else {
      const normalized = path.replace(/^@css:/i, "");
      const at = normalized.lastIndexOf("@");
      const key = at < 0 ? normalized : normalized.slice(at + 1);
      const nodes =
        at < 0 ? [item as Element] : css(item, normalized.slice(0, at));
      result = nodes
        .map((n) => read(n, key).trim())
        .filter(Boolean)
        .join("\n");
    }
    if (!result.trim()) continue;
    if (pattern) {
      if (pattern.length > 2048 || replacement.length > 2048)
        throw Error("LIMIT");
      if (patterns.size >= 256) patterns.clear();
      const regex = patterns.get(pattern) || RE2JS.compile(pattern);
      patterns.set(pattern, regex);
      result = regex.matcher(result).replaceAll(replacement, true);
    }
    if (result.trim()) return result.trim();
  }
  return "";
}
function rules(raw: unknown): Rules {
  const parsed = typeof raw === "string" ? JSON.parse(raw) : raw || {};
  if (
    typeof parsed !== "object" ||
    Object.values(parsed).some((v) => typeof v !== "string")
  )
    throw Error("RULE");
  return parsed as Rules;
}
function authRule(auth: Auth | undefined, base: string): Auth | undefined {
  if (!auth) return;
  if (auth.type === "basic") return { type: "basic" };
  const {
    path,
    usernameField,
    passwordField,
    sessionCookie,
    userOrigin,
    defaultOrigin,
    optional,
    fields,
  } = auth;
  if (
    auth.type !== "form" ||
    !path?.startsWith("/") ||
    new URL(path, base).origin !== new URL(base).origin ||
    usernameField === passwordField ||
    [usernameField, passwordField, sessionCookie].some(
      (v) => !v || !/^[\w.-]{1,80}$/.test(v),
    )
  )
    throw Error("RULE");
  if (userOrigin && !new URL(base).hostname.endsWith(".invalid"))
    throw Error("ADDRESS");
  if (
    Object.entries(fields || {}).length > 16 ||
    Object.entries(fields || {}).some(
      ([k, v]) =>
        !/^[\w.-]{1,64}$/.test(k) ||
        /password|cookie|token|secret|authorization/i.test(k) ||
        k === usernameField ||
        k === passwordField ||
        typeof v !== "string" ||
        (v !== "{{origin}}" && !/^[\w.-]{0,64}$/.test(v)),
    )
  )
    throw Error("RULE");
  return {
    type: "form",
    path,
    usernameField,
    passwordField,
    sessionCookie,
    fields,
    userOrigin: !!userOrigin,
    defaultOrigin:
      userOrigin && defaultOrigin ? site(defaultOrigin) : undefined,
    optional: !userOrigin && !!optional,
  };
}
export async function parseSources(input: string) {
  let text = input.trim(),
    subscription = "";
  if (/^https:\/\//i.test(text)) {
    subscription = link(text);
    text = (await page(subscription)).text;
  }
  if (text.length > 32 * 1024 * 1024) throw Error("LIMIT");
  let data;
  if (text.startsWith("<") && subscription) {
    const xml = parseDocument(text, { xmlMode: true });
    if (!css(xml, "feed").length) throw Error("RULE");
    data = { opdsUrl: subscription, name: field(xml, "feed > title@text") };
  } else data = JSON.parse(text);
  if (subscription && (data?.publications || data?.navigation))
    data = { opdsUrl: subscription, name: data.metadata?.title };
  const list = Array.isArray(data) ? data : [data],
    unique = new Map<string, Source>();
  for (const entry of list) {
    try {
      const raw = JSON.stringify(entry);
      if (raw.length > 131072 || /@js:|<js>|"loginUrl"/i.test(raw))
        throw Error("RULE");
      const opds = !!entry.opdsUrl;
      const address = new URL(
        link(entry.opdsUrl || entry.bookSourceUrl || entry.baseUrl),
      );
      const id = (opds ? "opds:" : "") + address.href;
      address.hash = "";
      const search = rules(entry.ruleSearch);
      const name = String(
        entry.bookSourceName || entry.name || (opds ? address.hostname : ""),
      )
        .trim()
        .slice(0, 100);
      if (
        !name ||
        (!opds &&
          (!entry.searchUrl ||
            !search.bookList ||
            !search.name ||
            !search.bookUrl))
      )
        throw Error("RULE");
      const auth = authRule(entry.auth, address.href);
      const src: Source = {
        name,
        base: auth?.defaultOrigin || address.href,
        id,
        subscription,
        enabled: entry.enabled !== false,
        auth,
        opds,
        subsection: !!entry.subsection,
        pageSize: Math.max(1, Math.min(1000, Number(entry.pageSize) || 1)),
        searchUrl: String(entry.searchUrl || ""),
        filterLocal: !!entry.filterLocal,
        comic: entry.type === "comic" || entry.bookSourceType === 2,
        search,
        info: rules(entry.ruleBookInfo),
        toc: rules(entry.ruleToc),
        content: rules(entry.ruleContent),
      };
      if (
        src.searchUrl &&
        new URL(src.searchUrl.split(/,\s*(?=\{)/)[0], src.base).origin !==
          new URL(src.base).origin
      )
        throw Error("ADDRESS");
      unique.set(id, src);
    } catch (e) {
      if (list.length === 1) throw e;
    }
  }
  if (!unique.size) throw Error("RULE");
  if (unique.size > 5000) throw Error("LIMIT");
  return { entries: [...unique.values()], skipped: list.length - unique.size };
}
