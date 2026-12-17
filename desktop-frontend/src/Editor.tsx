import { useStrings, format as interpolate } from "./i18n";
import { useState, useEffect, useRef, useDeferredValue, useMemo } from "react";
import {
  ArrowLeft20Regular,
  TextBold20Regular,
  TextItalic20Regular,
  TextBulletListLtr20Regular,
  TextQuote20Regular,
  Code20Regular,
  Image20Regular,
  Save20Regular,
  ArrowExport20Regular,
  Edit20Regular,
  BookOpen20Regular,
  PanelLeft20Regular,
} from "@fluentui/react-icons";
import { marked } from "marked";
import DOMPurify from "dompurify";
import {
  attachment,
  api,
  byId,
  choose,
  post,
  fileUrl,
  record,
  type Note,
  type Settings,
  type Health,
  type Profile,
} from "./api";
import { Icon, Modal, type Feedback } from "./ui";

export function sanitize(html: string, resolve: (src: string) => string) {
  const fragment = DOMPurify.sanitize(html, {
    RETURN_DOM_FRAGMENT: true,
    USE_PROFILES: { html: true },
    FORBID_TAGS: [
      "style",
      "form",
      "button",
      "textarea",
      "select",
      "audio",
      "video",
      "source",
      "object",
    ],
    FORBID_ATTR: [
      "style",
      "srcset",
      "class",
      "name",
      "id",
      "autofocus",
      "tabindex",
    ],
  });
  if (!fragment) return "";
  for (const item of fragment.querySelectorAll("li")) {
    if (item.firstChild?.nodeName === "INPUT")
      (item.firstChild as HTMLInputElement).replaceWith(
        (item.firstChild as HTMLInputElement).checked ? "☑ " : "☐ ",
      );
  }
  for (const input of fragment.querySelectorAll("input")) input.remove();
  for (const img of fragment.querySelectorAll("img")) {
    const src = resolve(img.getAttribute("src") || "");
    if (src) img.src = src;
    else img.remove();
  }
  for (const a of fragment.querySelectorAll("a")) {
    a.title = a.getAttribute("href") || "";
    a.removeAttribute("href");
  }
  const box = document.createElement("div");
  box.append(fragment);
  return box.innerHTML;
}
type Props = Feedback & {
  note: Note;
  draft?: Note;
  health: Health | null;
  profile: Profile;
  settings: Settings;
  onSaved: (n: Note) => void;
  close: () => void;
};
export function Editor({
  note,
  draft,
  health,
  profile,
  settings,
  onSaved,
  close,
  run,
  notify,
}: Props) {
  const ui = useStrings();
  const [value, setValue] = useState(note),
    [recover, setRecover] = useState(!!draft),
    [exporting, setExport] = useState(false);
  const [mode, setMode] = useState(0),
    [status, setStatus] = useState<"saved" | "saving" | "unsaved" | "failed">(
      "saved",
    );
  const preview = useRef<HTMLDivElement>(null);
  const area = useRef<HTMLTextAreaElement>(null),
    paper = useRef<HTMLDivElement>(null);
  const latest = useRef(note),
    saved = useRef(note),
    timer = useRef<number>(0);
  const pending = useRef(Promise.resolve());
  const dirty = () => saved.current !== latest.current;
  const id = byId(note.id);
  // A single writer prevents slow saves from overwriting later revisions.
  function save() {
    clearTimeout(timer.current);
    pending.current = pending.current
      .catch(() => {})
      .then(async () => {
        const n = latest.current;
        if (!dirty()) return;
        setStatus("saving");
        let result = {
          ...n,
          title: n.title.trim() || ui.untitled,
          lastModified: Date.now(),
        };
        if (health) {
          const payload = { title: result.title, content: result.content };
          await api("notes/draft" + id, "PUT", payload);
          const response = await api<{ state: string; note: Note }>(
            "notes/item" + id,
            "PUT",
            payload,
          );
          if (
            !["SAVED", "IDLE"].includes(response.state) ||
            !response.note ||
            response.note.title !== result.title ||
            response.note.content !== n.content
          )
            throw Error(ui.saveError);
          result = response.note;
          record(settings, "e", n.id, result.title);
        }
        onSaved(result);
        saved.current = n;
        if (!dirty() && n.title !== result.title) {
          latest.current = saved.current = result;
          setValue(result);
        }
        setStatus(dirty() ? "unsaved" : "saved");
      })
      .catch((e) => {
        setStatus("failed");
        throw e;
      });
    return pending.current;
  }
  function change(n: Note) {
    latest.current = n;
    setValue(n);
    setStatus("unsaved");
    clearTimeout(timer.current);
    timer.current = window.setTimeout(
      () => save().catch((e) => notify(e.message)),
      650,
    );
  }
  function back() {
    run(async () => {
      await save();
      if (!dirty()) close();
    });
  }
  useEffect(() => {
    const prevent = (e: BeforeUnloadEvent) => {
      if (dirty()) {
        e.preventDefault();
        e.returnValue = true;
      }
    };
    window.addEventListener("beforeunload", prevent);
    return () => {
      clearTimeout(timer.current);
      window.removeEventListener("beforeunload", prevent);
    };
  }, []);
  useEffect(() => {
    function key(e: KeyboardEvent) {
      if (recover || exporting) return;
      if (e.key === "Escape") back();
      if (e.ctrlKey && e.key === "s") {
        e.preventDefault();
        run(save);
      }
      if (
        e.ctrlKey &&
        ["b", "i"].includes(e.key) &&
        document.activeElement === area.current
      ) {
        e.preventDefault();
        wrap(e.key === "b" ? "**" : "*");
      }
    }
    window.addEventListener("keydown", key);
    return () => window.removeEventListener("keydown", key);
  });
  function wrap(start: string, end = start, placeholder = ui.text) {
    const field = area.current;
    if (!field) return;
    const { selectionStart: a, selectionEnd: b, value: text } = field;
    const middle = text.slice(a, b) || placeholder;
    field.focus();
    field.setRangeText(start + middle + end, a, b, "end");
    change({ ...latest.current, content: field.value });
    field.setSelectionRange(a + start.length, a + start.length + middle.length);
  }
  const deferredContent = useDeferredValue(value.content);
  const deferred = exporting ? value.content : deferredContent;
  const html = useMemo(
    () =>
      mode === 0 && !exporting
        ? ""
        : sanitize(marked.parse(deferred, { async: false }), (src) =>
            attachment(health, note.id, src),
          ),
    [deferred, mode, exporting],
  );
  const signature = settings.cardEnabled
    ? [
        settings.cardShowNickname !== false && profile.nickname,
        settings.cardShowEmail !== false && profile.email,
        settings.cardShowGithub !== false && profile.github,
      ]
        .filter(Boolean)
        .join("\n")
    : "";
  async function exportTo(format: string) {
    await save();
    await Promise.all(
      Array.from(paper.current?.querySelectorAll("img") || [], (im) =>
        im.decode().catch(() => {}),
      ),
    );
    const title = latest.current.title.trim() || ui.untitled;
    if (format === "pdf") {
      if (window.desktop) {
        const path = await window.desktop.pdf(title);
        if (path) notify(interpolate(ui.exported, path));
      } else window.print();
    } else if (format === "png") {
      const { toPng } = await import("html-to-image");
      const link = document.createElement("a");
      link.download = title + ".png";
      link.href = await toPng(paper.current!, {
        pixelRatio: 1.5,
        style: { position: "static", left: "0" },
      });
      if (window.desktop) {
        const path = await window.desktop.png(title, link.href);
        if (path) notify(interpolate(ui.exported, path));
      } else link.click();
    } else if (health) {
      const card = signature || undefined;
      const out = await post<{ path: string }>("export", {
        id: note.id,
        format,
        card,
      });
      notify(interpolate(ui.exported, out.path));
    } else {
      const a = document.createElement("a");
      a.href = URL.createObjectURL(
        new Blob([latest.current.content], { type: "text/markdown" }),
      );
      a.download = title + ".md";
      a.click();
      setTimeout(() => URL.revokeObjectURL(a.href), 2000);
    }
    setExport(false);
  }
  return (
    <section className="editor">
      <div className="row editorHead">
        <Icon label={ui.backNotes} onClick={back}>
          <ArrowLeft20Regular />
        </Icon>
        <span className="ellipsis">{ui.tag(note.notebookTag)}</span>
        <div className="grow" />
        <small aria-live="polite">{ui[status]}</small>
        <Icon label={ui.save} onClick={() => run(save)}>
          <Save20Regular />
        </Icon>
        <button onClick={() => setExport(true)}>
          <ArrowExport20Regular />
          {ui.exportFile}
        </button>
      </div>
      <div className="row format">
        {mode !== 2 && (
          <>
            <Icon label={ui.bold} onClick={() => wrap("**")}>
              <TextBold20Regular />
            </Icon>
            <Icon label={ui.italic} onClick={() => wrap("*")}>
              <TextItalic20Regular />
            </Icon>
            <Icon label={ui.bulletList} onClick={() => wrap("- ", "")}>
              <TextBulletListLtr20Regular />
            </Icon>
            <Icon label={ui.quote} onClick={() => wrap("> ", "")}>
              <TextQuote20Regular />
            </Icon>
            <Icon label={ui.code} onClick={() => wrap("`")}>
              <Code20Regular />
            </Icon>
            {health && (
              <Icon
                label={ui.insertImage}
                onClick={() =>
                  run(async () => {
                    const [path] = await choose(ui, "png jpg jpeg webp gif");
                    if (!path) return;
                    const result = await post<{
                      alt: string;
                      markdownPath: string;
                    }>("notes/image" + id, { path });
                    wrap(
                      "![" +
                        result.alt +
                        "](" +
                        encodeURI(result.markdownPath) +
                        ")",
                      "",
                      "",
                    );
                  })
                }
              >
                <Image20Regular />
              </Icon>
            )}
          </>
        )}
        <div className="grow" />
        {[Edit20Regular, PanelLeft20Regular, BookOpen20Regular].map((I, i) => (
          <Icon
            label={[ui.edit, ui.split, ui.read][i]}
            key={i}
            active={mode === i}
            onClick={() => setMode(i)}
          >
            <I />
          </Icon>
        ))}
      </div>
      <div
        className="writing"
        style={{
          backgroundImage:
            settings.noteBackground &&
            settings.noteBackground !== "none" &&
            health
              ? 'linear-gradient(var(--veil),var(--veil)),url("' +
                fileUrl(settings.noteBackground) +
                '")'
              : undefined,
          fontFamily: 'NoteFont, "Segoe UI", sans-serif',
        }}
      >
        <input
          className="title"
          aria-label={ui.noteTitle}
          value={value.title}
          placeholder={ui.untitled}
          onChange={(e) => change({ ...value, title: e.target.value })}
        />
        <div className="panes">
          {mode !== 2 && (
            <textarea
              ref={area}
              onScroll={(e) => {
                const source = e.currentTarget,
                  target = preview.current;
                if (target)
                  target.scrollTop =
                    ((target.scrollHeight - target.clientHeight) *
                      source.scrollTop) /
                    Math.max(1, source.scrollHeight - source.clientHeight);
              }}
              autoFocus
              placeholder={ui.startWriting}
              value={value.content}
              onChange={(e) => change({ ...value, content: e.target.value })}
            />
          )}
          {mode !== 0 && (
            <div
              ref={preview}
              className="prose"
              dangerouslySetInnerHTML={{ __html: html }}
            />
          )}
        </div>
      </div>
      <div className="row status">
        <small>Markdown</small>
        <div className="grow" />
        <small>
          {ui.count(value.content.length, ui.character, ui.characters)}
        </small>
      </div>
      {recover && draft && (
        <Modal title={ui.foundDraft} close={close}>
          <p>
            {draft.title} ·{" "}
            {ui.count(draft.content.length, ui.character, ui.characters)}
          </p>
          <footer>
            <button
              onClick={() =>
                run(async () => {
                  await api("notes/draft" + id, "DELETE");
                  setRecover(false);
                })
              }
            >
              {ui.discardDraft}
            </button>
            <button
              className="primary"
              onClick={() => {
                setRecover(false);
                change(draft);
              }}
            >
              {ui.restoreDraft}
            </button>
          </footer>
        </Modal>
      )}
      {exporting && (
        <>
          <div ref={paper} className="print prose">
            <h1>{value.title}</h1>
            <div dangerouslySetInnerHTML={{ __html: html }} />
            {signature && <p style={{ whiteSpace: "pre-line" }}>{signature}</p>}
          </div>
          <Modal title={ui.exportNote} close={() => setExport(false)}>
            {(health
              ? ["markdown", "txt", "docx", "pdf", "png"]
              : ["markdown", "pdf", "png"]
            ).map((x) => (
              <button
                key={x}
                className="flat choice"
                onClick={() => run(() => exportTo(x))}
              >
                {x.toUpperCase()}
              </button>
            ))}
          </Modal>
        </>
      )}
    </section>
  );
}
