import {useLayoutEffect, useRef, type RefObject} from 'react';
import {useApp} from '../state/app';

// Measure a collapsed selection in the same writing mode as the native editor.
// Keep the native caret during IME composition and for very large documents.
export function Caret({
  target,
}: {
  target: RefObject<HTMLTextAreaElement | null>;
}) {
  const {
    settings: {caretShape, caretBlink, caretDuration},
  } = useApp();
  const cursor = useRef<HTMLSpanElement>(null);
  useLayoutEffect(() => {
    const el = target.current!;
    const mark = cursor.current!;
    const mirror = document.createElement('div');
    const point = document.createElement('span');
    const before = document.createTextNode('');
    const after = document.createTextNode('');
    mirror.append(before, point, after);
    mirror.setAttribute('aria-hidden', 'true');
    document.body.append(mirror);
    let composing = false;
    let frame = 0;
    function render() {
      frame = 0;
      el.style.caretColor = '';
      if (
        composing ||
        document.activeElement !== el ||
        el.selectionStart !== el.selectionEnd ||
        el.value.length > 100000
      ) {
        mark.hidden = true;
        return;
      }
      const style = getComputedStyle(el);
      const vertical = style.writingMode === 'vertical-rl';
      mirror.style.cssText =
        'position:fixed;top:0;left:0;visibility:hidden;overflow:hidden;white-space:pre-wrap;overflow-wrap:break-word;box-sizing:border-box';
      // 啟用直排字形時 Chromium 可能回傳空白的 font 簡寫，逐項複製才能跟正文同欄換行。
      for (const key of [
        'font-family',
        'font-size',
        'font-style',
        'font-weight',
        'font-stretch',
        'font-feature-settings',
        'font-variation-settings',
        'font-kerning',
        'font-variant-ligatures',
        'line-height',
        'letter-spacing',
        'word-spacing',
        'padding',
        'writing-mode',
        'text-orientation',
        'tab-size',
        'text-align',
        'direction',
        'white-space',
        'word-break',
        'overflow-wrap',
        'line-break',
      ]) {
        mirror.style.setProperty(key, style.getPropertyValue(key));
      }
      mirror.style.width = el.clientWidth + 'px';
      mirror.style.height = el.clientHeight + 'px';
      before.data = el.value.slice(0, el.selectionStart);
      after.data = el.value.slice(el.selectionStart);
      point.textContent = after.data ? '' : '\u200b';
      const pos = point.getBoundingClientRect();
      const size = parseFloat(style.fontSize);
      const bar = caretShape === 'bar';
      const underline = caretShape === 'underline';
      let x = el.offsetLeft + pos.left - el.scrollLeft;
      let y = el.offsetTop + pos.top - el.scrollTop;
      if (underline) vertical ? (x += size - 2) : (y += size - 2);
      Object.assign(mark.style, {
        width: (vertical ? underline : bar) ? '2px' : size + 'px',
        height: (vertical ? bar : underline) ? '2px' : size + 'px',
        transform: 'translate(' + x + 'px,' + y + 'px)',
      });
      el.style.caretColor = 'transparent';
      mark.hidden = false;
    }
    function schedule(event?: Event) {
      if (event?.type === 'compositionstart') composing = true;
      if (event?.type === 'compositionend') composing = false;
      if (!frame) frame = requestAnimationFrame(render);
    }
    const events = [
      'focus',
      'blur',
      'input',
      'scroll',
      'selectionchange',
      'compositionstart',
      'compositionend',
    ];
    events.forEach(name => el.addEventListener(name, schedule));
    const observer = new ResizeObserver(() => schedule());
    observer.observe(el);
    schedule();
    return () => {
      cancelAnimationFrame(frame);
      observer.disconnect();
      events.forEach(name => el.removeEventListener(name, schedule));
      mirror.remove();
      el.style.caretColor = '';
    };
  }, [target, caretShape]);
  return (
    <span
      hidden
      aria-hidden
      ref={cursor}
      className={`editor-caret ${caretShape} ${caretBlink ? 'blink' : ''}`}
      style={{transitionDuration: caretDuration + 'ms'}}
    />
  );
}
