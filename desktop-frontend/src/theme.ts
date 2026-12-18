import { flavorEntries, flavors } from "@catppuccin/palette";
import { useEffect, useLayoutEffect, useState } from "react";
import type { Settings } from "./api";

export const themes = flavorEntries.map(([key, flavor]) => ({
  id: key.toUpperCase(),
  flavor,
}));

export function themeFor(settings: Settings) {
  const theme = themes.find(({ id }) => id === settings.themeMode);
  const accents = Object.values(
    theme?.flavor.colors ?? flavors.latte.colors,
  ).filter((color) => color.accent);
  const accent =
    accents.find((color) => color.name.toUpperCase() === settings.seedColor) ??
    (theme?.flavor ?? flavors.latte).colors.blue;
  return { theme, accents, accent };
}

function contrastText(color: string) {
  const [red, green, blue] = [1, 3, 5].map((start) => {
    const channel = parseInt(color.slice(start, start + 2), 16) / 255;
    return channel <= 0.04045
      ? channel / 12.92
      : ((channel + 0.055) / 1.055) ** 2.4;
  });
  return red * 0.2126 + green * 0.7152 + blue * 0.0722 > 0.179
    ? "var(--color-black)"
    : "var(--color-white)";
}

export function useTheme(settings: Settings, systemDark: boolean) {
  const { theme, accent } = themeFor(settings);
  const [systemAccent, setSystemAccent] = useState<string>();
  const dark =
    theme?.flavor.dark ??
    (settings.darkMode === "DARK" ||
      (settings.darkMode === "FOLLOW_SYSTEM" && systemDark));

  useEffect(() => {
    let live = true;
    const change = (hex: string | null) => {
      if (live && hex && /^[a-f0-9]{6}$/i.test(hex)) setSystemAccent("#" + hex);
    };
    window.desktop?.appearance(dark).then(change);
    const unsubscribe = window.desktop?.onAccentChanged?.(change);
    return () => {
      live = false;
      unsubscribe?.();
    };
  }, [dark]);

  useLayoutEffect(() => {
    const root = document.documentElement;
    root.classList.toggle("dark", dark);
    const colors = theme?.flavor.colors;
    const primary = colors ? accent.hex : systemAccent;
    const tokens = {
      ink: colors?.text.hex,
      muted: colors?.subtext0.hex,
      mica: colors?.crust.hex,
      main: colors?.mantle.hex,
      surface: colors?.base.hex,
      line: colors?.surface1.hex,
      stroke: colors?.surface0.hex,
      accent: primary,
      accentText: primary && contrastText(primary),
    };
    for (const [name, value] of Object.entries(tokens)) {
      if (value) root.style.setProperty("--" + name, value);
      else root.style.removeProperty("--" + name);
    }
  }, [theme, accent, dark, systemAccent]);
}
