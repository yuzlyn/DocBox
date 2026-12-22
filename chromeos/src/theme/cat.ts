import type {ColorScheme} from './m3';

// Same role order and accent order as Android ui/theme/Catppuccin.kt
export const palettes = {
  Latte: [
    '#4c4f69',
    '#6c6f85',
    '#bcc0cc',
    '#ccd0da',
    '#eff1f5',
    '#e6e9ef',
    '#dce0e8',
    '#dc8a78',
    '#dd7878',
    '#ea76cb',
    '#8839ef',
    '#d20f39',
    '#e64553',
    '#fe640b',
    '#df8e1d',
    '#40a02b',
    '#179299',
    '#04a5e5',
    '#209fb5',
    '#1e66f5',
    '#7287fd',
  ],
  Frappe: [
    '#c6d0f5',
    '#a5adce',
    '#51576d',
    '#414559',
    '#303446',
    '#292c3c',
    '#232634',
    '#f2d5cf',
    '#eebebe',
    '#f4b8e4',
    '#ca9ee6',
    '#e78284',
    '#ea999c',
    '#ef9f76',
    '#e5c890',
    '#a6d189',
    '#81c8be',
    '#99d1db',
    '#85c1dc',
    '#8caaee',
    '#babbf1',
  ],
  Macchiato: [
    '#cad3f5',
    '#a5adcb',
    '#494d64',
    '#363a4f',
    '#24273a',
    '#1e2030',
    '#181926',
    '#f4dbd6',
    '#f0c6c6',
    '#f5bde6',
    '#c6a0f6',
    '#ed8796',
    '#ee99a0',
    '#f5a97f',
    '#eed49f',
    '#a6da95',
    '#8bd5ca',
    '#91d7e3',
    '#7dc4e4',
    '#8aadf4',
    '#b7bdf8',
  ],
  Mocha: [
    '#cdd6f4',
    '#a6adc8',
    '#45475a',
    '#313244',
    '#1e1e2e',
    '#181825',
    '#11111b',
    '#f5e0dc',
    '#f2cdcd',
    '#f5c2e7',
    '#cba6f7',
    '#f38ba8',
    '#eba0ac',
    '#fab387',
    '#f9e2af',
    '#a6e3a1',
    '#94e2d5',
    '#89dceb',
    '#74c7ec',
    '#89b4fa',
    '#b4befe',
  ],
};
export type Flavor = keyof typeof palettes;
export const flavors = Object.keys(palettes) as Flavor[];
export const accents =
  'Rosewater Flamingo Pink Mauve Red Maroon Peach Yellow Green Teal Sky Sapphire Blue Lavender'.split(
    ' ',
  );

export function catScheme(
  scheme: ColorScheme,
  flavor: Flavor,
  index: number,
): ColorScheme {
  const [text, muted, line, stroke, base, mantle, crust, ...colors] =
    palettes[flavor];
  const primary = colors[index];
  const [r, g, b] = primary
    .slice(1)
    .match(/../g)!
    .map(hex => {
      const c = parseInt(hex, 16) / 255;
      return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
    });
  const ink = 0.2126 * r + 0.7152 * g + 0.0722 * b > 0.179 ? '#000' : '#fff';
  const container = 'color-mix(in srgb,' + base + ' 80%,' + primary + ')';
  return {
    ...scheme,
    primary,
    onPrimary: ink,
    primaryContainer: container,
    onPrimaryContainer: text,
    secondary: primary,
    onSecondary: ink,
    secondaryContainer: container,
    onSecondaryContainer: text,
    tertiary: primary,
    onTertiary: ink,
    tertiaryContainer: container,
    onTertiaryContainer: text,
    background: mantle,
    onBackground: text,
    surface: mantle,
    onSurface: text,
    surfaceTint: primary,
    surfaceVariant: stroke,
    onSurfaceVariant: muted,
    outline: muted,
    outlineVariant: line,
    surfaceDim: crust,
    surfaceBright: base,
    surfaceContainerLowest: crust,
    surfaceContainerLow: base,
    surfaceContainer: 'color-mix(in srgb,' + base + ',' + stroke + ')',
    surfaceContainerHigh: stroke,
    surfaceContainerHighest: line,
  };
}
