import {useEffect, useRef, type RefObject} from 'react';
export function useHorizontalWheel(
  ref: RefObject<HTMLElement | null>,
  direction: number,
  turn?: (delta: number) => void,
) {
  const last = useRef(-Infinity);
  useEffect(() => {
    const element = ref.current;
    if (!element || !direction) return;
    function scroll(event: WheelEvent) {
      if (
        !element ||
        event.ctrlKey ||
        event.shiftKey ||
        Math.abs(event.deltaX) >= Math.abs(event.deltaY)
      )
        return;
      event.preventDefault();
      if (turn) {
        if (event.deltaY && event.timeStamp - last.current > 240)
          turn(Math.sign(event.deltaY));
        last.current = event.timeStamp;
        return;
      }
      const unit =
        event.deltaMode === 1
          ? 28
          : event.deltaMode === 2
            ? element.clientWidth
            : 1;
      element.scrollLeft += direction * event.deltaY * unit;
    }
    element.addEventListener('wheel', scroll, {passive: false});
    return () => element.removeEventListener('wheel', scroll);
  });
}
