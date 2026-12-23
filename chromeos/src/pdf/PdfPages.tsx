import {
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import type {PDFDocumentProxy, RenderTask} from 'pdfjs-dist';
import {loadPdf} from './loadPdf';
import {useHorizontalWheel} from './useHorizontalWheel';
import './pages.css';

type Props = {
  id: string;
  file: Blob | string;
  settings: {pdfMode: string; pdfMargin: number; pdfRightToLeft: boolean};
  title: string;
  loading: ReactNode;
  fallback: ReactNode;
  blocked: boolean;
};

export function PdfPages(props: Props) {
  const [doc, setDoc] = useState<PDFDocumentProxy>();
  const [failed, fail] = useState(false);
  useEffect(() => {
    let live = true;
    let task: Awaited<ReturnType<typeof loadPdf>> | undefined;
    setDoc(undefined);
    fail(false);
    void (async () => {
      task = await loadPdf(props.file);
      if (!live) {
        await task.destroy();
        return;
      }
      const pdf = await task.promise;
      if (live) setDoc(pdf);
    })().catch(() => {
      if (live) fail(true);
    });
    return () => {
      live = false;
      void task?.destroy();
    };
  }, [props.file]);
  if (failed) return props.fallback;
  return doc ? <Viewport {...props} doc={doc} fail={fail} /> : props.loading;
}

function Viewport({
  doc,
  id,
  settings,
  title,
  blocked,
  fail,
}: Props & {doc: PDFDocumentProxy; fail: (value: boolean) => void}) {
  const key = `docbox:pdf-page:${id}`;
  const count = doc.numPages;
  const bound = (n: number) => Math.max(0, Math.min(count - 1, Math.round(n)));
  const [index, set] = useState(() => {
    try {
      return bound(Number(localStorage.getItem(key)) || 0);
    } catch {
      return 0;
    }
  });
  const current = useRef(index);
  const container = useRef<HTMLDivElement>(null);
  const [size, resize] = useState({width: 0, height: 0});
  const {pdfMargin: margin, pdfRightToLeft: rtl, pdfMode: mode} = settings;
  const vertical = mode === 'scroll-v';
  const sign = rtl ? -1 : 1;
  useHorizontalWheel(
    container,
    vertical || blocked ? 0 : sign,
    mode === 'paged' ? delta => go(index + delta) : undefined,
  );
  const distance = vertical ? size.height : size.width;
  useLayoutEffect(() => {
    const element = container.current!;
    const measure = () =>
      resize({width: element.clientWidth, height: element.clientHeight});
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(element);
    return () => observer.disconnect();
  }, []);
  function go(n: number, instant = false) {
    const next = bound(n);
    container.current?.scrollTo({
      top: vertical ? distance * next : 0,
      left: vertical ? 0 : distance * sign * next,
      behavior: instant ? 'instant' : 'auto',
    });
  }
  useLayoutEffect(() => {
    go(current.current, true);
  }, [distance, mode, rtl]);
  useEffect(() => {
    try {
      localStorage.setItem(key, String(index));
    } catch {
      /* Storage is optional. */
    }
  }, [index, key]);
  useEffect(() => {
    function keydown(event: KeyboardEvent) {
      if (
        blocked ||
        event.defaultPrevented ||
        event.ctrlKey ||
        event.altKey ||
        event.metaKey ||
        event.shiftKey ||
        event.isComposing ||
        (event.target as HTMLElement)?.closest?.(
          'input,select,textarea,[role="combobox"],[contenteditable]',
        )
      )
        return;
      const next: Record<string, number> = {
        ArrowRight: index + sign,
        ArrowLeft: index - sign,
        PageDown: index + 1,
        PageUp: index - 1,
        ArrowDown: index + 1,
        ArrowUp: index - 1,
        Home: 0,
        End: count - 1,
      };
      if (Object.hasOwn(next, event.key)) {
        event.preventDefault();
        go(next[event.key]);
      }
    }
    window.addEventListener('keydown', keydown);
    return () => window.removeEventListener('keydown', keydown);
  });
  // Fixed-size slots preserve native scroll, snap and touch inertia. Keep only three canvases live.
  const first = Math.max(index - 1, 0),
    last = Math.min(index + 1, count - 1);
  return (
    <div className="pdf-pages" dir={rtl ? 'rtl' : 'ltr'}>
      <div
        ref={container}
        className="pdf-viewport"
        tabIndex={0}
        role="region"
        aria-label={title}
        data-mode={mode}
        onScroll={e => {
          if (!distance) return;
          const node = e.currentTarget;
          current.current = bound(
            (vertical ? node.scrollTop : Math.abs(node.scrollLeft)) / distance,
          );
          set(current.current);
        }}
        onClick={e => {
          if (blocked) return;
          const x =
            (e.clientX - e.currentTarget.getBoundingClientRect().left) /
            size.width;
          if (x < 0.35 || x > 0.65) go(index + (x < 0.35 ? -sign : sign));
        }}
      >
        {Array.from({length: count}, (_, n) => (
          <div
            key={n}
            className="pdf-page"
            data-page={n + 1}
            style={{padding: margin}}
          >
            {n >= first && n <= last && size.width > 0 && (
              <PageCanvas
                doc={doc}
                number={n + 1}
                width={size.width - 2 * margin}
                height={size.height - 2 * margin}
                fail={fail}
              />
            )}
          </div>
        ))}
      </div>
      <div className="pdf-progress">
        <input
          aria-label={title}
          type="range"
          min={1}
          max={count}
          value={index + 1}
          onChange={e => go(e.currentTarget.valueAsNumber - 1, true)}
        />
        <output dir="ltr">
          {index + 1} / {count}
        </output>
      </div>
    </div>
  );
}

function PageCanvas({
  doc,
  number,
  width,
  height,
  fail,
}: {
  doc: PDFDocumentProxy;
  number: number;
  width: number;
  height: number;
  fail: (value: boolean) => void;
}) {
  const host = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (width <= 0 || height <= 0) return;
    let live = true,
      render: RenderTask | undefined;
    const request = doc.getPage(number);
    void request
      .then(async page => {
        if (!live) return;
        const base = page.getViewport({scale: 1});
        const fit = Math.min(width / base.width, height / base.height);
        const scale = Math.min(
          fit * devicePixelRatio,
          4096 / Math.max(base.width, base.height),
        );
        const viewport = page.getViewport({scale});
        const canvas = document.createElement('canvas');
        canvas.width = Math.ceil(viewport.width);
        canvas.height = Math.ceil(viewport.height);
        canvas.style.width = `${base.width * fit}px`;
        canvas.style.height = `${base.height * fit}px`;
        render = page.render({canvas, viewport});
        await render.promise;
        if (live) host.current?.replaceChildren(canvas);
      })
      .catch(() => {
        if (live) fail(true);
      });
    return () => {
      live = false;
      render?.cancel();
      void request.then(page => page.cleanup()).catch(() => {});
    };
  }, [doc, number, width, height, fail]);
  return <div className="pdf-image" ref={host} />;
}
