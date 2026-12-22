/**
 * 執行時把 ColorScheme 注入成 CSS 變數。
 *
 * 為什麼走 CSS 變數而不是 React context：M3 的 36 個色角色會被幾百個節點用到，
 * 每個都掛 context 會讓整個樹在換色時重繪；掛在 `:root` 上讓瀏覽器自己重算，
 * React 完全不必參與。
 */

import type {ColorScheme} from './m3';
import {schemeToCssVars} from './m3';

/**
 * 把配色寫進 `<html>` 的 style。
 *
 * `color-scheme` 一起寫，讓瀏覽器原生的表單控制項、滾動條、捲動溢出效果
 * 也知道現在是深色還是淺色——這是純 CSS 變數辦不到的部分。
 */
export function applyScheme(scheme: ColorScheme, isDark: boolean): void {
  const root = document.documentElement;
  if (!isDark && scheme.primary.toLowerCase() === '#396471') {
    scheme = {...scheme, surface: '#f6fafc', surfaceContainer: '#eef1f3'};
  }
  const vars = schemeToCssVars(scheme);
  for (const [name, value] of Object.entries(vars)) {
    root.style.setProperty(name, value);
  }
  root.toggleAttribute(
    'data-cat',
    scheme.primaryContainer.startsWith('color-mix'),
  );
  root.style.colorScheme = isDark ? 'dark' : 'light';
  root.dataset.theme = isDark ? 'dark' : 'light';
}

/** 主題色的 `--md-*` 變數清單，供預覽 iframe 轉發用。 */
export function schemeVars(scheme: ColorScheme): Record<string, string> {
  return schemeToCssVars(scheme);
}
