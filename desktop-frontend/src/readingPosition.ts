export type Position = {
  chapter: number;
  fraction: number;
  anchor?: string | null;
};

export function measurePosition(
  view: HTMLElement,
  mode: string,
  vertical: boolean,
  fraction: number,
  anchor?: string | null,
) {
  const paged = mode === "paged";
  const horizontal = mode !== "scroll-v";
  const extent = horizontal ? view.scrollWidth : view.scrollHeight;
  const size = Math.max(1, horizontal ? view.clientWidth : view.clientHeight);
  const distance = Math.max(0, extent - size);
  const total = Math.max(1, Math.ceil((extent - 1) / size));
  const layout = `docbox:${mode}:${vertical ? "rtl" : "ltr"}:`;
  const saved = anchor?.startsWith(layout)
    ? anchor.slice(layout.length).split(":").map(Number)
    : [];
  const [page, pages, offset, range] = saved;
  let amount = Math.max(0, Math.min(1, fraction));
  if (
    paged &&
    total > 1 &&
    pages === total &&
    Number.isInteger(page) &&
    page >= 1 &&
    page <= total
  ) {
    amount = (page - 1) / (total - 1);
  } else if (
    !paged &&
    distance > 0 &&
    range === distance &&
    offset >= 0 &&
    offset <= distance
  ) {
    amount = offset / distance;
  }
  const current = Math.round(amount * (total - 1));
  const target = paged ? Math.min(distance, current * size) : amount * distance;
  return {
    current,
    total,
    fraction: total === 1 ? 1 : paged ? current / (total - 1) : amount,
    target,
    anchor: `${layout}${current + 1}:${total}:${target}:${distance}`,
  };
}

export function pendingPosition(key: string): Position | undefined {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return;
    const saved = JSON.parse(raw);
    if (
      Number.isInteger(saved.chapter) &&
      saved.chapter >= 0 &&
      Number.isFinite(saved.fraction) &&
      (saved.anchor == null || typeof saved.anchor === "string")
    )
      return saved;
  } catch {
    return;
  }
}

export function cachePosition(key: string, position: Position) {
  const raw = JSON.stringify(position);
  try {
    localStorage.setItem(key, raw);
  } catch {
    return;
  }
  return () => {
    if (localStorage.getItem(key) === raw) localStorage.removeItem(key);
  };
}
