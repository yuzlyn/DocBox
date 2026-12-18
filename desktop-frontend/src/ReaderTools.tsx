import {
  useEffect,
  useImperativeHandle,
  useRef,
  useState,
  type Ref,
  type RefObject,
} from "react";
import { HaloProgress } from "@/components/ui/halo-progress";
import { HaloCard } from "@/components/ui/halo-card";
import {
  ChevronLeft20Regular,
  ChevronRight20Regular,
} from "@fluentui/react-icons";
import { Button, Icon, Modal, Choice, type Feedback } from "./ui";
import { format, useStrings } from "./i18n";
import { api, choose, post } from "./api";

export function lookupDirection(text: string, language = "") {
  const french = /^fr/i.test(language);
  if (/\p{Script=Han}/u.test(text)) {
    if (french) return "zh-fr";
    return /^en/i.test(language) ? "zh-en" : "zh-zh";
  }
  return french ? "fr-zh" : "en-zh";
}

function glyphAt(view: HTMLElement, touch: Touch) {
  const caret = document.caretRangeFromPoint(touch.clientX, touch.clientY);
  const node = caret?.startContainer;
  if (!caret || !(node instanceof Text) || !view.contains(node) || !node.length)
    return;
  const segmenter = new Intl.Segmenter(undefined, { granularity: "grapheme" });
  const segments = segmenter.segment(node.data);
  for (const offset of [caret.startOffset, caret.startOffset - 1]) {
    const part = segments.containing(offset);
    if (!part) continue;
    const range = document.createRange();
    range.setStart(node, part.index);
    range.setEnd(node, part.index + part.segment.length);
    const rect = range.getBoundingClientRect();
    if (
      touch.clientX >= rect.left - 1 &&
      touch.clientX <= rect.right + 1 &&
      touch.clientY >= rect.top - 1 &&
      touch.clientY <= rect.bottom + 1
    )
      return range;
  }
}

export function TouchLoupe({
  viewport,
  vertical,
}: {
  viewport: RefObject<HTMLDivElement | null>;
  vertical: boolean;
}) {
  const [point, setPoint] = useState<{
    left: number;
    top: number;
    glyph: string;
  }>();
  useEffect(() => {
    const view = viewport.current;
    if (!view) return;
    let delay = 0;
    let start: Touch | undefined;
    let anchor: Range | undefined;
    function reset() {
      window.clearTimeout(delay);
      start = undefined;
      anchor = undefined;
      setPoint(undefined);
    }
    function extend(touch: Touch) {
      if (!view) return;
      const target = glyphAt(view, touch);
      if (!target) return;
      anchor ??= target;
      const backwards =
        target.compareBoundaryPoints(Range.START_TO_START, anchor) < 0;
      const first = backwards ? target : anchor;
      const last = backwards ? anchor : target;
      window
        .getSelection()
        ?.setBaseAndExtent(
          first.startContainer,
          first.startOffset,
          last.endContainer,
          last.endOffset,
        );
      const rect = view.parentElement!.getBoundingClientRect();
      const left = touch.clientX - rect.left;
      const top = touch.clientY - rect.top;
      const side = vertical || top < 116;
      setPoint({
        left: Math.max(
          4,
          Math.min(
            rect.width - 76,
            left + (side ? (left > 128 ? -120 : 48) : -36),
          ),
        ),
        top: Math.max(4, Math.min(rect.height - 76, top - (side ? 36 : 112))),
        glyph: target.toString(),
      });
    }
    function begin(event: TouchEvent) {
      reset();
      if (event.touches.length !== 1) return;
      start = event.touches[0];
      delay = window.setTimeout(() => {
        if (start) extend(start);
      }, 380);
    }
    function move(event: TouchEvent) {
      if (!start) return;
      const touch = event.touches[0];
      if (anchor) {
        if (event.cancelable) event.preventDefault();
        extend(touch);
      } else if (
        Math.hypot(
          touch.clientX - start.clientX,
          touch.clientY - start.clientY,
        ) > 8
      )
        reset();
    }
    function finish(event: TouchEvent) {
      if (anchor && event.cancelable) event.preventDefault();
      reset();
    }
    function context(event: MouseEvent) {
      if (anchor) event.preventDefault();
    }
    view.addEventListener("touchstart", begin, { passive: true });
    view.addEventListener("touchmove", move, { passive: false });
    view.addEventListener("touchend", finish, { passive: false });
    view.addEventListener("touchcancel", reset);
    view.addEventListener("contextmenu", context);
    return () => {
      window.clearTimeout(delay);
      view.removeEventListener("touchstart", begin);
      view.removeEventListener("touchmove", move);
      view.removeEventListener("touchend", finish);
      view.removeEventListener("touchcancel", reset);
      view.removeEventListener("contextmenu", context);
    };
  }, [viewport, vertical]);
  return (
    point && (
      <HaloCard
        padding="none"
        interactive={false}
        aria-hidden
        className="readerLoupe"
        style={{ left: point.left, top: point.top }}
      >
        {point.glyph}
      </HaloCard>
    )
  );
}

export type ContentsEntry = {
  chapter: number;
  title: string;
  anchor?: string | null;
  depth?: number;
};

export function Contents({
  entries,
  active,
  count,
  jump,
  close,
}: {
  entries: ContentsEntry[];
  active: number;
  count: number;
  jump: (entry: ContentsEntry) => void;
  close: () => void;
}) {
  const ui = useStrings();
  const list = useRef<HTMLDivElement>(null);
  useEffect(() => {
    list.current
      ?.querySelector('[aria-current="location"]')
      ?.scrollIntoView({ block: "center" });
  }, []);
  const items: ContentsEntry[] = entries.length
    ? entries
    : Array.from({ length: count }, (_, index) => ({
        chapter: index,
        title: format(ui.chapterNumber, index + 1),
      }));
  return (
    <Modal title={ui.contents} close={close}>
      <div className="readerContents" ref={list}>
        {items.map((entry, index) => (
          <Button
            key={index}
            className="flat"
            aria-current={index === active ? "location" : undefined}
            onClick={() => jump(entry)}
          >
            <span
              style={{ paddingInlineStart: Math.min(6, entry.depth ?? 0) * 14 }}
            >
              {entry.title || format(ui.chapterNumber, entry.chapter + 1)}
            </span>
          </Button>
        ))}
      </div>
    </Modal>
  );
}

type ReadingPosition = { current: number; total: number; fraction: number };
export type ProgressHint = (position: ReadingPosition, show: boolean) => void;

export function ReadingProgress({
  ref,
  chapter,
  count,
  vertical,
  chrome,
  go,
  turn,
}: {
  ref: Ref<ProgressHint>;
  chapter: number;
  count: number;
  vertical: boolean;
  chrome: boolean;
  go: (chapter: number) => void;
  turn: (delta: number) => void;
}) {
  const ui = useStrings();
  const [position, setPosition] = useState<ReadingPosition>();
  const [visible, setVisible] = useState(false);
  const hide = useRef(0);
  useEffect(() => () => window.clearTimeout(hide.current), []);
  useImperativeHandle(
    ref,
    () => (next, show) => {
      setPosition(next);
      if (!show) return;
      setVisible(true);
      window.clearTimeout(hide.current);
      hide.current = window.setTimeout(() => setVisible(false), 1400);
    },
    [],
  );
  const { current, total, fraction } = position ?? {
    current: 0,
    total: 0,
    fraction: 0,
  };
  const chapterPercent = `${ui.inChapter} ${Math.round(fraction * 100)}%`;
  const bookPercent = `${ui.inBook} ${(((chapter + fraction) * 100) / count).toFixed(1)}%`;
  return (
    <div className="row center readerBottom" data-visible={visible}>
      <HaloProgress
        className="readingProgress"
        value={fraction * 100}
        aria-label={ui.readingProgress}
        aria-valuetext={`${chapterPercent}, ${bookPercent}`}
        data-vertical={vertical}
        data-visible={visible}
        trackClassName="readingTrack"
        indicatorClassName="readingFill"
      />
      <div className="row chapterSteps" inert={!chrome}>
        <Icon
          label={ui.previous}
          disabled={!chapter}
          onClick={() => go(chapter - 1)}
        >
          <ChevronLeft20Regular />
        </Icon>
        <span>
          {ui.chapter} {chapter + 1} / {count}
        </span>
        <Icon
          label={ui.next}
          disabled={chapter + 1 >= count}
          onClick={() => go(chapter + 1)}
        >
          <ChevronRight20Regular />
        </Icon>
      </div>
      <div
        className="row pageSteps"
        inert={!chrome}
        dir={vertical ? "rtl" : "ltr"}
      >
        <Icon
          label={ui.prevPage}
          disabled={!position || (!chapter && (total === 1 || fraction === 0))}
          onClick={() => turn(-1)}
        >
          {vertical ? <ChevronRight20Regular /> : <ChevronLeft20Regular />}
        </Icon>
        <span dir="ltr">
          {ui.chapterPage} {position ? `${current + 1} / ${total}` : "…"}
        </span>
        <Icon
          label={ui.nextPage}
          disabled={
            !position ||
            (chapter === count - 1 && current === total - 1 && fraction === 1)
          }
          onClick={() => turn(1)}
        >
          {vertical ? <ChevronLeft20Regular /> : <ChevronRight20Regular />}
        </Icon>
      </div>
      <div className="row readerPercent">
        <span>{position ? chapterPercent : "…"}</span>
        <span>{position ? bookPercent : "…"}</span>
      </div>
    </div>
  );
}

export function ReaderFont({
  value,
  change,
  notify,
  run,
}: Feedback & {
  value: string;
  change: (name: string) => Promise<void>;
}) {
  const ui = useStrings();
  const [fonts, setFonts] = useState<
    { fileName: string; displayName: string }[]
  >([]);
  const [revision, setRevision] = useState(0);
  useEffect(() => {
    let live = true;
    api<{ fonts: typeof fonts }>("fonts")
      .then((result) => {
        if (live) setFonts(result.fonts);
      })
      .catch((error) => notify(error.message));
    return () => {
      live = false;
    };
  }, [revision]);
  return (
    <div className="row readerFont">
      <Choice
        aria-label={ui.bookFont}
        value={value}
        onValueChange={(name) => run(() => change(name))}
      >
        <option value="system">{ui.systemFont}</option>
        {fonts.map((font) => (
          <option key={font.fileName} value={font.fileName}>
            {font.displayName}
          </option>
        ))}
      </Choice>
      <Button
        onClick={() =>
          run(async () => {
            const [path] = await choose(ui, "ttf otf");
            if (!path) return;
            const { fileName } = await post<{ fileName: string }>(
              "fonts/import",
              { path },
            );
            setRevision((current) => current + 1);
            await change(fileName);
          })
        }
      >
        {ui.importFont}
      </Button>
    </div>
  );
}
