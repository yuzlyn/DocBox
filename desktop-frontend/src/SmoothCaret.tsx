import {useLayoutEffect, useRef, type RefObject} from 'react';
import {animate, motion, useMotionValue} from 'motion/react';
import type {Settings} from './api';

export function SmoothCaret({
  area,
  vertical,
  guide,
  shape,
  blink,
  duration,
}: {
  area: RefObject<HTMLTextAreaElement | null>;
  vertical: boolean;
  guide: string;
  shape: Settings['caretShape'];
  blink: boolean;
  duration: number;
}) {
  const mirror = useRef<HTMLDivElement>(null);
  const caret = useRef<HTMLSpanElement>(null);
  const horizontal = useMotionValue(0);
  const down = useMotionValue(0);

  useLayoutEffect(() => {
    const field = area.current!;
    const copy = mirror.current!;
    const cursor = caret.current!;
    const text = document.createTextNode('');
    const range = document.createRange();
    copy.replaceChildren(text);
    let composing = false;
    let previous: string | undefined;
    let frame = 0;
    let immediate = true;

    function hide() {
      cursor.hidden = true;
      delete field.dataset.smooth;
      horizontal.stop();
      down.stop();
    }
    function draw() {
      frame = 0;
      if (
        composing ||
        document.activeElement !== field ||
        !document.hasFocus() ||
        field.selectionStart !== field.selectionEnd ||
        !field.clientWidth
      )
        return hide();
      const value = field.value;
      if (previous !== value) {
        text.data = !value || value.endsWith('\n') ? value + '\u200b' : value;
        previous = value;
      }
      copy.style.width = `${field.clientWidth}px`;
      copy.style.height = `${field.clientHeight}px`;
      const offset = field.selectionStart;
      range.setStart(text, offset);
      range.setEnd(text, offset + (value[offset] === '\n' ? 1 : 0));
      const position = range.getClientRects().item(0);
      const bounds = copy.getBoundingClientRect();
      if (!bounds.width || !bounds.height || !position) return hide();
      const scaleX = copy.clientWidth / bounds.width;
      const scaleY = copy.clientHeight / bounds.height;
      const left = (position.left - bounds.left) * scaleX - field.scrollLeft;
      const top = (position.top - bounds.top) * scaleY - field.scrollTop;
      if (
        left < 0 ||
        left >= field.clientWidth ||
        top < 0 ||
        top >= field.clientHeight
      )
        return hide();
      const targetX = Math.round(
        left + (vertical ? (position.width * scaleX - 20) / 2 : 0),
      );
      const targetY = Math.round(
        top + (vertical ? 0 : (position.height * scaleY - 20) / 2),
      );
      if (shape !== 'BAR') {
        let advance = guide === 'grid' ? 20 : 16;
        if (
          guide !== 'grid' &&
          offset < value.length &&
          value[offset] !== '\n'
        ) {
          const length = value.codePointAt(offset)! > 0xffff ? 2 : 1;
          range.setEnd(text, offset + length);
          const glyph = range.getClientRects().item(0);
          if (glyph)
            advance = vertical ? glyph.height * scaleY : glyph.width * scaleX;
        }
        cursor.style.setProperty(
          '--advance',
          `${Math.max(3, Math.round(advance))}px`,
        );
      }
      if (cursor.hidden || immediate || !duration) {
        horizontal.jump(targetX);
        down.jump(targetY);
      } else {
        const transition = {
          duration: duration / 1000,
          ease: 'easeOut',
        } as const;
        animate(horizontal, targetX, transition);
        animate(down, targetY, transition);
      }
      immediate = false;
      cursor.hidden = false;
      field.dataset.smooth = '';
      for (const blink of cursor.getAnimations()) blink.currentTime = 0;
    }
    function update() {
      if (!frame) frame = requestAnimationFrame(draw);
    }
    function align() {
      immediate = true;
      update();
    }
    function start() {
      composing = true;
      hide();
    }
    function end() {
      composing = false;
      align();
    }
    const events = {
      focus: align,
      blur: hide,
      scroll: align,
      input: update,
      selectionchange: update,
      compositionstart: start,
      compositionend: end,
    };
    const resize = new ResizeObserver(align);
    resize.observe(field);
    for (const [name, handler] of Object.entries(events))
      field.addEventListener(name, handler);
    window.addEventListener('focus', align);
    window.addEventListener('blur', hide);
    document.fonts.addEventListener('loadingdone', align);
    align();
    return () => {
      resize.disconnect();
      cancelAnimationFrame(frame);
      for (const [name, handler] of Object.entries(events))
        field.removeEventListener(name, handler);
      window.removeEventListener('focus', align);
      window.removeEventListener('blur', hide);
      document.fonts.removeEventListener('loadingdone', align);
      hide();
    };
  }, [area, vertical, guide, horizontal, down, duration, shape]);

  return (
    <div className="caretLayer" aria-hidden>
      <div className="caretMirror" ref={mirror} />
      <motion.span
        ref={caret}
        className="smoothCaret"
        data-shape={shape}
        data-blink={blink}
        hidden
        style={{x: horizontal, y: down}}
      />
    </div>
  );
}
