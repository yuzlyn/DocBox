import { Button } from "./ui";
import { createPortal } from "react-dom";
import { useIsPresent, motion } from "motion/react";
import { useReducedMotion } from "./cult/utils";
import { useWindowFullScreen } from "./useWindowFullScreen";
import { EditorMenu } from "./EditorMenu";
import { SmoothCaret } from "./SmoothCaret";
import { LayoutPanel, WritingOptions } from "./Layout";
import { guidePattern, useHorizontalWheel, verticalPages } from "./flow";
import { HaloInput, HaloTextarea } from "@/components/ui/halo-input";
import { useStrings, format as interpolate } from "./i18n";
import {
  useState,
  useEffect,
  useRef,
  useDeferredValue,
  useMemo,
  useLayoutEffect,
} from "react";
import {
  ArrowLeft20Regular,
  TextBold20Regular,
  TextItalic20Regular,
  TextBulletListLtr20Regular,
  TextQuote20Regular,
  Code20Regular,
  Image20Regular,
  DocumentPdf20Regular,
  Save20Regular,
  ArrowExport20Regular,
  Edit20Regular,
  BookOpen20Regular,
  PanelLeft20Regular,
  ArrowUndo20Regular,
  ArrowRedo20Regular,
  FullScreenMaximize20Regular,
  FullScreenMinimize20Regular,
  Highlight20Regular,
  TaskListLtr20Regular,
  Options20Regular,
  TextDirectionVertical20Regular,
} from "@fluentui/react-icons";
import { renderMarkdown, typeset } from "./markdown";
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
  type Layout,
  type Settings,
  type Health,
  type Profile,
} from "./api";
import { Icon, Modal, type Feedback } from "./ui";

export function sanitize(
  html: string,
  resolve: (src: string) => string,
  markdown = false,
) {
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
  if (markdown) typeset(fragment);
  const box = document.createElement("div");
  box.append(fragment);
  return box.innerHTML;
}
type Props = Feedback & {
  editorBar: HTMLDivElement;
  fullScreen: boolean;
  setFullScreen: (enabled: boolean) => void;
  note: Note;
  draft?: Note;
  health: Health | null;
  profile: Profile;
  settings: Settings;
  patch: (changes: Partial<Settings>) => Promise<void>;
  onFontChange: (file: string | null | undefined) => void;
  onSaved: (n: Note) => void;
  close: () => void;
};
export function Editor({
  editorBar,
  fullScreen,
  setFullScreen,
  note,
  draft,
  health,
  profile,
  settings,
  patch,
  onFontChange,
  onSaved,
  close,
  run,
  notify,
}: Props) {
  const ui = useStrings();
  const present = useIsPresent();
  const [value, setValue] = useState(note),
    [recover, setRecover] = useState(!!draft),
    [exporting, setExport] = useState(false);
  const [mode, setMode] = useState(0),
    [status, setStatus] = useState<"saved" | "saving" | "unsaved" | "failed">(
      "saved",
    );
  const preview = useRef<HTMLDivElement>(null);
  const [layoutOpen, setLayoutOpen] = useState(false);
  const reduced = useReducedMotion();
  const windowMode = useWindowFullScreen(setFullScreen, reduced);
  const entering = useRef<Promise<void> | null>(null);
  useEffect(() => {
    if (window.desktop) return;
    const sync = () => setFullScreen(!!document.fullscreenElement);
    sync();
    document.addEventListener("fullscreenchange", sync);
    return () => document.removeEventListener("fullscreenchange", sync);
  }, [setFullScreen]);
  async function toggleFullScreen() {
    if (window.desktop) return windowMode.toggle();
    try {
      if (entering.current || document.fullscreenElement) {
        await entering.current;
        if (document.fullscreenElement) await document.exitFullscreen();
      } else {
        entering.current = document.documentElement.requestFullscreen({
          navigationUI: "hide",
        });
        await entering.current;
      }
    } catch (error) {
      notify(error instanceof Error ? error.message : String(error));
    } finally {
      entering.current = null;
      setFullScreen(!!document.fullscreenElement);
    }
  }
  const vertical = value.verticalLayout ?? settings.verticalLayout;
  const guide = value.writingGuide ?? settings.writingGuide;
  const preset = value.backgroundPreset ?? settings.noteBackgroundPreset;
  const image =
    health &&
    settings.noteBackground !== "none" &&
    settings.noteBackground &&
    !value.backgroundPreset
      ? fileUrl(settings.noteBackground)
      : "";
  const ink = image
    ? (value.backgroundInk ?? settings.noteBackgroundInk)
    : "auto";
  const dark =
    ink === "light" ||
    (ink === "auto" &&
      (preset === "ink" ||
        preset === "graphite" ||
        (preset === "default" &&
          document.documentElement.classList.contains("dark"))));
  const guides = guidePattern(guide, vertical, dark);
  const ruler = useRef<HTMLDivElement>(null);
  const area = useRef<HTMLTextAreaElement>(null),
    paper = useRef<HTMLDivElement>(null);
  const latest = useRef(note),
    saved = useRef(note),
    timer = useRef<number>(0);
  const pending = useRef(Promise.resolve());
  const dirty = () => saved.current !== latest.current;
  const id = byId(note.id);
  useHorizontalWheel(area, vertical ? -1 : 0);
  useHorizontalWheel(preview, vertical ? -1 : 0);
  function syncScroll() {
    const source = area.current,
      target = preview.current;
    if (!source || mode === 2) return;
    if (ruler.current)
      ruler.current.style.transform = `translateX(${-source.scrollLeft}px)`;
    if (!target) return;
    if (vertical)
      target.scrollLeft =
        ((target.scrollWidth - target.clientWidth) * source.scrollLeft) /
        Math.max(1, source.scrollWidth - source.clientWidth);
    else
      target.scrollTop =
        ((target.scrollHeight - target.clientHeight) * source.scrollTop) /
        Math.max(1, source.scrollHeight - source.clientHeight);
  }
  useLayoutEffect(() => {
    const source = area.current;
    if (!source) return;
    const observer = new ResizeObserver(([entry]) => {
      if (ruler.current) {
        const height =
          guide === "grid"
            ? entry.contentRect.height
            : source.clientHeight - 16;
        ruler.current.style.height = `${height}px`;
      }
      syncScroll();
    });
    observer.observe(source);
    return () => observer.disconnect();
  }, [mode, vertical, guide, settings.showLineNumbers]);
  // A single writer prevents slow saves from overwriting later revisions.
  function save() {
    clearTimeout(timer.current);
    pending.current = pending.current
      .catch(() => {})
      .then(async () => {
        const n = latest.current;
        if (!dirty()) return;
        setStatus("saving");
        const textChanged =
          n.title !== saved.current.title ||
          n.content !== saved.current.content;
        let result: Note = {
          ...n,
          title: n.title.trim() || ui.untitled,
          lastModified: textChanged ? Date.now() : saved.current.lastModified,
        };
        if (health) {
          const keys = [
            "verticalLayout",
            "writingGuide",
            "backgroundPreset",
            "backgroundInk",
            "noteFont",
          ] as const;
          const changes = keys.filter((key) => n[key] !== saved.current[key]);
          if (changes.length)
            result = await api<Note>(
              "notes/layout" + id,
              "PATCH",
              Object.fromEntries(changes.map((key) => [key, n[key] ?? null])),
            );
          if (textChanged) {
            result = {
              ...result,
              title: n.title.trim() || ui.untitled,
              content: n.content,
            };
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
        }
        onSaved(result);
        saved.current = n;
        if (!dirty()) {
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
  function changeLayout(changes: Layout) {
    if ("noteFont" in changes) onFontChange(changes.noteFont);
    change({ ...latest.current, ...changes });
  }
  function history(command: "undo" | "redo") {
    area.current?.focus();
    document.execCommand(command);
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
      if (
        !present ||
        recover ||
        exporting ||
        e.isComposing ||
        e.defaultPrevented
      )
        return;
      if (e.key === "Escape") {
        if (e.repeat) return;
        if (
          fullScreen ||
          windowMode.phase.current ||
          entering.current ||
          document.fullscreenElement
        )
          void toggleFullScreen();
        else if (layoutOpen) setLayoutOpen(false);
        else back();
      }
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
  function replaceSelection(text: string, offset = text.length, length = 0) {
    const field = area.current;
    if (!field) return;
    const { selectionStart, selectionEnd } = field;
    field.focus();
    if (!document.execCommand("insertText", false, text)) {
      field.setRangeText(text, selectionStart, selectionEnd, "end");
      change({ ...latest.current, content: field.value });
    }
    const start = selectionStart + offset;
    field.setSelectionRange(start, start + length);
  }
  function wrap(start: string, end = start, placeholder = ui.text) {
    const field = area.current;
    if (!field) return;
    const middle =
      field.value.slice(field.selectionStart, field.selectionEnd) ||
      placeholder;
    replaceSelection(start + middle + end, start.length, middle.length);
  }
  function insertImage() {
    run(async () => {
      const [path] = await choose(ui, "png jpg jpeg webp gif");
      if (!path) return;
      const result = await post<{ alt: string; markdownPath: string }>(
        "notes/image" + id,
        { path },
      );
      replaceSelection(`![${result.alt}](${encodeURI(result.markdownPath)})`);
    });
  }
  const deferredContent = useDeferredValue(value.content);
  const deferred = exporting ? value.content : deferredContent;
  const html = useMemo(
    () =>
      mode === 0 && !exporting
        ? ""
        : sanitize(
            renderMarkdown(deferred),
            (src) => attachment(health, note.id, src),
            true,
          ),
    [deferred, mode, exporting],
  );
  useLayoutEffect(syncScroll, [html, vertical, mode]);
  const lines = useMemo(
    () =>
      vertical && settings.showLineNumbers
        ? value.content.split("\n").map((line, index) => (
            <div key={index} data-line={index + 1}>
              {line || "\u200b"}
            </div>
          ))
        : null,
    [vertical, settings.showLineNumbers, value.content],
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
  const avatar =
    settings.cardEnabled &&
    settings.cardShowAvatar &&
    profile.avatarPath &&
    fileUrl(profile.avatarPath);
  const cardView = (signature || avatar) && (
    <div className="signature">
      {avatar && <img alt="" src={avatar} className="avatar" />}
      <span>{signature}</span>
    </div>
  );
  async function exportTo(format: string) {
    await save();
    await Promise.all(
      Array.from(paper.current?.querySelectorAll("img") || [], (im) =>
        im.decode().catch(() => {}),
      ),
    );
    const title = latest.current.title.trim() || ui.untitled;
    await document.fonts.ready;
    if (format === "pdf") {
      const pages =
        vertical && paper.current ? verticalPages(paper.current) : null;
      try {
        if (window.desktop) {
          const path = await window.desktop.pdf(title);
          if (path) notify(interpolate(ui.exported, path));
        } else window.print();
      } finally {
        pages?.remove();
      }
    } else if (format === "png") {
      const { toPng } = await import("html-to-image");
      const link = document.createElement("a");
      link.download = title + ".png";
      link.href = await toPng(paper.current!, {
        pixelRatio: 1.5,
        style: { position: "static", left: "0", right: "auto" },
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
        cardPosition: settings.cardPosition,
      });
      notify(interpolate(ui.exported, out.path));
    } else {
      const a = document.createElement("a");
      a.href = URL.createObjectURL(
        new Blob(
          [
            signature && settings.cardPosition === "before"
              ? `${signature}\n\n---\n\n`
              : "",
            latest.current.content,
            signature && settings.cardPosition !== "before"
              ? `\n\n---\n\n${signature}`
              : "",
          ],
          { type: "text/markdown" },
        ),
      );
      a.download = title + ".md";
      a.click();
      setTimeout(() => URL.revokeObjectURL(a.href), 2000);
    }
    setExport(false);
  }
  return (
    <section className="editor" data-fullscreen={fullScreen}>
      {present &&
        createPortal(
          <motion.div
            className="row editorHead"
            initial={reduced ? false : { opacity: 0 }}
            animate={{ opacity: 1 }}
            transition={{ duration: reduced ? 0 : 0.15 }}
          >
            <Icon label={ui.backNotes} onClick={back}>
              <ArrowLeft20Regular />
            </Icon>
            <HaloInput
              innerRowClassName="titleRow"
              className="title ellipsis"
              aria-label={ui.noteTitle}
              title={value.title}
              value={value.title}
              placeholder={ui.untitled}
              onChange={(event) =>
                change({ ...value, title: event.target.value })
              }
            />
            <div className="grow" />
            <small aria-live="polite">{ui[status]}</small>
            {window.desktop &&
              value.sourceFormat === "pdf" &&
              value.sourceUri && (
                <Icon
                  label={ui.originalPdf}
                  onClick={() =>
                    run(async () => {
                      const error = await window.desktop!.openPdf(
                        value.sourceUri!,
                      );
                      if (error) notify(error);
                    })
                  }
                >
                  <DocumentPdf20Regular />
                </Icon>
              )}
            <Icon label={ui.save} onClick={() => run(save)}>
              <Save20Regular />
            </Icon>
            <Button onClick={() => setExport(true)}>
              <ArrowExport20Regular />
              {ui.exportFile}
            </Button>
          </motion.div>,
          editorBar,
        )}
      <div
        className="writing"
        data-paper={preset}
        data-ink={ink}
        style={{
          backgroundImage: image ? `url("${image}")` : undefined,
          fontFamily: 'NoteFont, "Segoe UI", sans-serif',
        }}
      >
        <div className="panes" data-vertical={vertical} data-guide={guide}>
          <EditorMenu
            area={area}
            hidden={mode === 2}
            wrap={wrap}
            replaceSelection={replaceSelection}
            insertImage={health ? insertImage : undefined}
            notify={notify}
          >
            {lines && (
              <div className="rulerClip" aria-hidden>
                <div className="lineRuler" ref={ruler}>
                  {lines}
                </div>
              </div>
            )}
            <HaloTextarea
              ref={area}
              style={{ backgroundImage: guides }}
              onScroll={syncScroll}
              autoFocus
              placeholder={ui.startWriting}
              value={value.content}
              onChange={(e) => change({ ...value, content: e.target.value })}
            />
            {!reduced && mode !== 2 && present && (
              <SmoothCaret area={area} vertical={vertical} guide={guide} />
            )}
          </EditorMenu>
          {mode !== 0 && (
            <div
              ref={preview}
              className="prose"
              style={{ backgroundImage: guides }}
              dangerouslySetInnerHTML={{ __html: html }}
            />
          )}
        </div>
      </div>
      <LayoutPanel open={layoutOpen}>
        <WritingOptions
          settings={settings}
          update={(changes) => run(() => patch(changes))}
          note={{ value, change: changeLayout, online: !!health, notify }}
        />
      </LayoutPanel>
      <div className="row status">
        <small>Markdown</small>
        <div className="row format">
          {mode !== 2 && (
            <>
              <Icon label={ui.undo} onClick={() => history("undo")}>
                <ArrowUndo20Regular />
              </Icon>
              <Icon label={ui.redo} onClick={() => history("redo")}>
                <ArrowRedo20Regular />
              </Icon>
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
              <Icon label={ui.highlight} onClick={() => wrap("==")}>
                <Highlight20Regular />
              </Icon>
              <Icon label={ui.taskList} onClick={() => wrap("- [ ] ", "")}>
                <TaskListLtr20Regular />
              </Icon>
              {health && (
                <Icon label={ui.insertImage} onClick={insertImage}>
                  <Image20Regular />
                </Icon>
              )}
            </>
          )}
          <div className="grow" />
          <Icon
            label={ui.vertical}
            active={vertical}
            onClick={() => changeLayout({ verticalLayout: !vertical })}
          >
            <TextDirectionVertical20Regular />
          </Icon>
          <Icon
            label={ui.layout}
            active={layoutOpen}
            onClick={() => setLayoutOpen(!layoutOpen)}
          >
            <Options20Regular />
          </Icon>
          {[Edit20Regular, PanelLeft20Regular, BookOpen20Regular].map(
            (I, i) => (
              <Icon
                label={[ui.edit, ui.split, ui.read][i]}
                key={i}
                active={mode === i}
                onClick={() => setMode(i)}
              >
                <I />
              </Icon>
            ),
          )}
        </div>
        <small>
          {ui.count(value.content.length, ui.character, ui.characters)}
        </small>
        <Icon
          label={ui.focusMode}
          active={fullScreen}
          onClick={toggleFullScreen}
        >
          {fullScreen ? (
            <FullScreenMinimize20Regular />
          ) : (
            <FullScreenMaximize20Regular />
          )}
        </Icon>
      </div>
      {present && recover && draft && (
        <Modal title={ui.foundDraft} close={close}>
          <p>
            {draft.title} ·{" "}
            {ui.count(draft.content.length, ui.character, ui.characters)}
          </p>
          <footer>
            <Button
              onClick={() =>
                run(async () => {
                  await api("notes/draft" + id, "DELETE");
                  setRecover(false);
                })
              }
            >
              {ui.discardDraft}
            </Button>
            <Button
              className="primary"
              onClick={() => {
                setRecover(false);
                change(draft);
              }}
            >
              {ui.restoreDraft}
            </Button>
          </footer>
        </Modal>
      )}
      {exporting && (
        <>
          <div
            ref={paper}
            className="print prose"
            data-vertical={vertical}
            data-guide={guide}
          >
            <h1>{value.title}</h1>
            {settings.cardPosition === "before" && cardView}
            <div
              style={{ backgroundImage: guidePattern(guide, vertical, false) }}
              dangerouslySetInnerHTML={{ __html: html }}
            />
            {settings.cardPosition !== "before" && cardView}
          </div>
          <Modal title={ui.exportNote} close={() => setExport(false)}>
            {(health
              ? ["markdown", "txt", "docx", "pdf", "png"]
              : ["markdown", "pdf", "png"]
            ).map((x) => (
              <Button
                key={x}
                className="flat choice"
                onClick={() => run(() => exportTo(x))}
              >
                {x.toUpperCase()}
              </Button>
            ))}
          </Modal>
        </>
      )}
    </section>
  );
}
