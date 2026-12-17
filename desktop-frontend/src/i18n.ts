import {
  createContext,
  useContext,
  useEffect,
  useLayoutEffect,
  useState,
} from "react";
import tw from "./locales/zh-TW.json";
import cn from "./locales/zh-CN.json";
import en from "./locales/en-US.json";
import fr from "./locales/fr-FR.json";

export const languages = {
  "zh-TW": "繁體中文",
  "zh-CN": "简体中文",
  "en-US": "English",
  "fr-FR": "Français",
};
export type Locale = keyof typeof languages;
export type Strings = typeof tw;
const catalog: Record<Locale, Strings> = {
  "zh-TW": tw,
  "zh-CN": cn,
  "en-US": en,
  "fr-FR": fr,
};

// Jackson serializes AppLanguage as ZH_TW etc. PATCH takes the original BCP 47 tag.
export function preference(value?: string): Locale | "system" {
  const tag = value?.toLowerCase().replace("_", "-");
  return (
    (Object.keys(languages) as Locale[]).find(
      (key) => key.toLowerCase() === tag,
    ) ?? "system"
  );
}

function systemLocale(tag: string): Locale {
  const parts = tag.toLowerCase().split(/[-_]/);
  if (parts[0] === "fr") return "fr-FR";
  if (parts[0] !== "zh") return "en-US";
  if (parts.includes("hant")) return "zh-TW";
  return parts.includes("cn") || parts.includes("hans") ? "zh-CN" : "zh-TW";
}

function browserLanguage() {
  return navigator.languages[0] || navigator.language;
}

function translations(locale: Locale) {
  const strings = catalog[locale];
  const relative = new Intl.RelativeTimeFormat(locale);
  const date = new Intl.DateTimeFormat(locale);
  const number = new Intl.NumberFormat(locale);
  const plural = new Intl.PluralRules(locale);
  return {
    ...strings,
    locale,
    when(time: number) {
      const minutes = Math.floor((Date.now() - time) / 60000);
      if (minutes < 1) return strings.now;
      if (minutes < 60) return relative.format(-minutes, "minute");
      if (minutes < 1440)
        return relative.format(-Math.floor(minutes / 60), "hour");
      return date.format(time);
    },
    count(n: number, one: string, other: string) {
      return (
        number.format(n) + " " + (plural.select(n) === "one" ? one : other)
      );
    },
    tag(name: string) {
      return name === "默認筆記本" ? strings.defaultNotebook : name;
    },
  };
}
const bundles = {
  "zh-TW": translations("zh-TW"),
  "zh-CN": translations("zh-CN"),
  "en-US": translations("en-US"),
  "fr-FR": translations("fr-FR"),
};
export const Language = createContext(bundles["en-US"]);
export const useStrings = () => useContext(Language);
export function format(pattern: string, value: string | number) {
  return pattern.replace("{name}", () => String(value));
}

export function useLanguage(language?: string) {
  const [system, setSystem] = useState(() =>
    systemLocale(window.desktop?.initialLanguage || browserLanguage()),
  );
  const fixed = preference(language);
  const ui = bundles[fixed === "system" ? system : fixed];
  useEffect(() => {
    let active = true;
    async function refresh() {
      const native = await window.desktop?.systemLanguage().catch(() => null);
      if (active) setSystem(systemLocale(native || browserLanguage()));
    }
    refresh();
    window.addEventListener("languagechange", refresh);
    window.addEventListener("focus", refresh);
    return () => {
      active = false;
      window.removeEventListener("languagechange", refresh);
      window.removeEventListener("focus", refresh);
    };
  }, []);
  useLayoutEffect(() => {
    document.documentElement.lang = ui.locale;
    document.title = ui.appName;
    window.desktop?.setLanguage(ui.locale);
  }, [ui]);
  return ui;
}
