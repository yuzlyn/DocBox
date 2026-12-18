import { useEffect, type RefObject } from "react";

export function verticalPages(paper: HTMLElement) {
  const stack = document.createElement("div");
  stack.className = "printStack";
  const pageWidth = 644;
  const width =
    paper.scrollWidth - parseFloat(getComputedStyle(paper).paddingRight) * 2;
  for (let offset = 0; offset < width; offset += pageWidth) {
    const page = document.createElement("div");
    const copy = paper.cloneNode(true) as HTMLElement;
    copy.style.right = `${-offset}px`;
    copy.style.width = `${width}px`;
    page.style.width = `${pageWidth}px`;
    page.append(copy);
    stack.append(page);
  }
  document.body.append(stack);
  return stack;
}

export function useHorizontalWheel(
  ref: RefObject<HTMLElement | null>,
  direction: number,
) {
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
      const unit =
        event.deltaMode === 1
          ? 28
          : event.deltaMode === 2
            ? element.clientWidth
            : 1;
      element.scrollLeft += direction * event.deltaY * unit;
    }
    element.addEventListener("wheel", scroll, { passive: false });
    return () => element.removeEventListener("wheel", scroll);
  });
}

export function guidePattern(guide: string, vertical: boolean, dark: boolean) {
  if (guide !== "grid" && guide !== "ruled") return undefined;
  const width = vertical ? 28 : 20;
  const height = vertical ? 20 : 28;
  const path =
    guide === "grid"
      ? vertical
        ? "M4 0H24V20H4Z"
        : "M0 4H20V24H0Z"
      : vertical
        ? "M1 0V20"
        : "M0 27.5H20";
  const tile = `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}"><path d="${path}" fill="none" stroke="${dark ? "white" : "black"}" stroke-opacity=".16"/></svg>`;
  return `url("data:image/svg+xml,${encodeURIComponent(tile)}")`;
}
