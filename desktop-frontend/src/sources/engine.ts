import { parseDocument, DomUtils } from "htmlparser2";
import { root, rows, field, fold } from "./parser";
import { link, page, load, type Source } from "./transport";
export type Chapter = { title: string; url: string };
export type Hit = Chapter & {
  sourceId: string;
  author: string;
  intro?: string;
  format?: string;
  hint?: string;
};
export type Listing = { hit: Hit; files: Hit[]; chapters: Chapter[] };
function format(url: string, hint = "") {
  const types: Record<string, string> = {
    "application/epub+zip": "epub",
    "application/x-mobipocket-ebook": "mobi",
    "application/x-fictionbook+xml": "fb2",
  };
  return (
    url
      .split(/[?#]/)[0]
      .match(/\.(epub|mobi|azw3|fb2)$/i)?.[1]
      ?.toLowerCase() ||
    types[hint] ||
    hint
      .trim()
      .match(/^\.?(epub|mobi|azw3|fb2)$/i)?.[1]
      ?.toLowerCase() ||
    ""
  );
}
function same(s: Source, url: string) {
  if (new URL(url).origin !== new URL(s.base).origin) throw Error("ADDRESS");
  return url;
}
function first(v: string) {
  return v.split("\n")[0];
}
type Relation = { rel: string | string[]; type: string; href: string };
function catalog(text: string) {
  if (text.startsWith("{")) {
    const json = JSON.parse(text);
    type Book = {
      metadata: {
        title: string;
        author: { name: string } | { name: string }[] | string;
      };
      links: Relation[];
    };
    return {
      search: json.links?.find((v: Relation) => v.rel === "search")?.href as
        string | undefined,
      books: ((json.publications || []) as Book[]).map(
        ({ metadata, links }) => ({
          title: metadata.title,
          author:
            typeof metadata.author === "string"
              ? metadata.author
              : [metadata.author].flat()[0]?.name || "",
          links: links || [],
        }),
      ),
    };
  }
  const tree = parseDocument(text, { xmlMode: true });
  return {
    search: field(tree, "feed > link[rel=search]@href"),
    books: rows(tree, "entry").map((item) => ({
      title: field(item, "title@text"),
      author:
        field(item, "author > name@text") ||
        field(item, "content@text").slice(0, 200),
      links: rows(item, "link").map((v) => ({
        href: field(v, "href"),
        type: field(v, "type"),
        rel: field(v, "rel"),
      })),
    })),
  };
}
function acquisitions(
  text: string,
  base: string,
  s: Source,
  subsection = false,
) {
  const { books, search } = catalog(text);
  const results: Hit[] = [];
  for (const { title, author, links } of books)
    for (const item of links) {
      if (!item.href || typeof title !== "string") continue;
      const file = format(item.href, item.type);
      const rel = [item.rel].flat();
      if (
        subsection
          ? !rel.includes("subsection")
          : !file ||
            !rel.some((r) =>
              /^https?:\/\/opds-spec\.org\/acquisition(?:\/open-access)?$/.test(
                r,
              ),
            )
      )
        continue;
      const url = link(item.href, base); // 保留書籍詳情，略過沿用本次查詢的分類頁。
      if (
        subsection &&
        new URL(url).pathname.endsWith("/") &&
        new URL(url).search &&
        [...new URL(url).searchParams].every(
          ([k, v]) => new URL(base).searchParams.get(k) === v,
        )
      )
        continue;
      if (subsection && new URL(url).origin !== new URL(s.base).origin)
        continue;
      results.push({
        title,
        author,
        url,
        format: subsection ? "" : file,
        sourceId: s.id,
      });
    }
  return { results, search };
}
export async function search(s: Source, query: string, num = 1) {
  const key = encodeURIComponent(query.trim());
  const term = fold(query.trim().replace(/^《(.+)》$/, "$1"));
  const expand = (v: string) =>
    v
      .replaceAll("{{key}}", key.replaceAll("%20", "+"))
      .replaceAll("{{keyPath}}", key)
      .replaceAll("{{page}}", String(num))
      .replaceAll("{{startIndex}}", String((num - 1) * s.pageSize + 1));
  const [path, options] = s.searchUrl.split(/,\s*(?=\{)/);
  const opts = options ? JSON.parse(options) : {};
  const result = await page(
    same(s, link(expand(path), s.base)),
    s,
    opts.method?.toUpperCase() === "POST" ? expand(opts.body || "") : undefined,
  );
  if (s.opds) {
    const feed = acquisitions(result.text, result.url, s, s.subsection);
    if (!s.searchUrl && feed.search) {
      let template = feed.search;
      if (!template.includes("{searchTerms")) {
        const desc = await page(same(s, link(template, result.url)), s);
        template = field(
          parseDocument(desc.text, { xmlMode: true }),
          "Url@template",
        );
      }
      if (template.includes("{searchTerms")) {
        const next = await page(
          same(
            s,
            link(
              template
                .replace(/\{searchTerms\??\}/g, key)
                .replace(/\{startPage\??\}/g, String(num)),
              result.url,
            ),
          ),
          s,
        );
        return acquisitions(next.text, next.url, s, s.subsection).results.slice(
          0,
          100,
        );
      }
    }
    return feed.results
      .filter(
        (h) => s.searchUrl || fold(h.title + " " + h.author).includes(term),
      )
      .slice(0, 100);
  }
  const hits = new Map<string, Hit>();
  const list = rows(root(result.text), s.search.bookList);
  for (const row of s.filterLocal ? list : list.slice(0, 100)) {
    const get = (k: string) => field(row, s.search[k]);
    const title = get("name").slice(0, 240),
      author = get("author").slice(0, 200);
    const direct = first(get("downloadUrl"));
    const href = direct || first(get("bookUrl"));
    if (!title || !href) continue;
    if (
      s.filterLocal &&
      !fold(`${title} ${author}`).includes(term) &&
      href.replace(/^\/+|\/+$/g, "") !== term
    )
      continue;
    let url;
    try {
      url = link(href, result.url);
    } catch {
      continue;
    }
    const hint = get("fileFormat"),
      file = format(url, direct ? hint : "");
    if ((direct || hint) && !file && !format("", hint)) continue;
    hits.set(url, {
      title,
      author,
      url,
      sourceId: s.id,
      intro: get("intro").slice(0, 1500),
      format: file,
      hint,
    });
    if (hits.size === 100) break;
  }
  return [...hits.values()];
}
async function* pages(
  s: Source,
  url: string,
  next: string,
  initial?: { url: string; text: string },
) {
  const seen = new Set<string>();
  while (url && !seen.has(url)) {
    if (seen.size >= 20) throw Error("LIMIT");
    seen.add(url);
    const res = initial?.url === url ? initial : await page(url, s);
    const item = root(res.text);
    yield { item, base: res.url };
    const more = first(field(item, next));
    url = more ? link(more, res.url) : "";
  }
}
export async function details(s: Source, hit: Hit): Promise<Listing> {
  const listing: Listing = { hit: { ...hit }, files: [], chapters: [] };
  if (hit.format) {
    listing.files = [hit];
    return listing;
  }
  const res = await page(hit.url, s);
  if (s.opds) {
    const books = acquisitions(res.text, res.url, s).results;
    const book = books.find((v) => v.format === "epub") || books[0];
    if (!book) throw Error("FILE");
    listing.files = [{ ...hit, url: book.url, format: book.format }];
    return listing;
  }
  const item = root(res.text);
  const info = (k: string) => field(item, s.info[k]);
  listing.hit.intro = info("intro").slice(0, 1500) || hit.intro;
  const names = info("volumeNames").split("\n"),
    hint = info("fileFormat") || hit.hint;
  for (const href of new Set(info("downloadUrl").split("\n").filter(Boolean))) {
    const url = link(href, res.url),
      ext = format(url, hint);
    if (!ext) continue;
    listing.files.push({ ...hit, url, format: ext });
    if (listing.files.length > 100) throw Error("LIMIT");
  }
  if (listing.files.length) {
    if (listing.files.length > 1)
      listing.files.forEach(
        (v, i) =>
          (v.title =
            names.length === listing.files.length && names[i]
              ? names[i]
              : `${hit.title} · ${i + 1}`),
      );
    return listing;
  }
  const toc = first(info("tocUrl"));
  if (s.toc.lineList) {
    if (!toc.includes("{{index}}")) throw Error("FILE");
    const at = (i: number) =>
      link(toc.replaceAll("{{index}}", String(i)), res.url);
    const index = await page(at(0), s);
    listing.chapters = field(root(index.text), s.toc.lineList)
      .split("\n")
      .map((x) => x.trim())
      .filter(Boolean)
      .map((title, i) => ({ title, url: at(i + 1) }));
  } else if (!s.toc.chapterList) {
    if (!s.content.content) throw Error("FILE");
    listing.chapters = [
      { title: hit.title, url: toc ? link(toc, res.url) : res.url },
    ];
  } else {
    const chapters = new Map<string, Chapter>();
    for await (const { item, base } of pages(
      s,
      toc ? link(toc, res.url) : res.url,
      s.toc.nextTocUrl,
      res,
    )) {
      for (const v of rows(item, s.toc.chapterList)) {
        const title = field(v, s.toc.chapterName).slice(0, 240),
          href = first(field(v, s.toc.chapterUrl));
        if (!title || !href) continue;
        const url = link(href, base);
        chapters.set(url, { title, url });
        if (chapters.size > 15000) throw Error("LIMIT");
      }
    }
    listing.chapters = [...chapters.values()];
  }
  if (!listing.chapters.length) throw Error("EMPTY");
  if (listing.chapters.length > 15000) throw Error("LIMIT");
  return listing;
}
export async function chapter(s: Source, c: Chapter) {
  let text = "";
  const images = new Set<string>();
  for await (const { item, base } of pages(
    s,
    c.url,
    s.content.nextContentUrl,
  )) {
    const value = field(item, s.content.content);
    const html = /<[a-z][^>]*>/i.test(value);
    if (s.comic) {
      const paths = html
        ? rows(parseDocument(value), "img").map((img) =>
            field(img, "data-src||src"),
          )
        : value.split("\n");
      for (const path of paths.filter(Boolean)) images.add(link(path, base));
      if (images.size > 500) throw Error("LIMIT");
    } else {
      // A plain-text HTML fragment can still contain encoded characters, even without tags.
      const encoded =
        s.content.content.includes("@html") && value.includes("&");
      text +=
        (html || encoded
          ? DomUtils.textContent(
              parseDocument(value.replace(/<br\b[^>]*>|<\/p>/gi, "\n")),
            )
          : value) + "\n";
      if (text.length > 3145728) throw Error("LIMIT");
    }
  }
  if (!text.trim() && !images.size) throw Error("EMPTY");
  return { text: text.trim(), images: [...images] };
}
export async function download(s: Source, file: Hit) {
  const { bytes } = await load(file.url, s, "file");
  const header = new TextDecoder().decode(bytes.slice(0, 2048));
  if (
    !bytes.length ||
    !file.format ||
    (file.format === "epub"
      ? !header.startsWith("PK\x03\x04")
      : file.format === "fb2"
        ? !/<FictionBook\b/i.test(header)
        : !["BOOKMOBI", "TEXtREAd"].includes(
            new TextDecoder().decode(bytes.slice(60, 68)),
          ))
  )
    throw Error("FILE");
  return bytes;
}
