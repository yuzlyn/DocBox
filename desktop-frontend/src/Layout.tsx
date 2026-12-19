import { useEffect, useState, type ReactNode } from "react";
import { AnimatePresence, motion } from "motion/react";
import { HaloSwitch } from "@/components/ui/halo-switch";
import { layoutTransition, useReducedMotion } from "./cult/utils";
import { api, type Layout, type Settings } from "./api";
import { useStrings } from "./i18n";
import { Choice, Setting } from "./ui";

export function LayoutPanel({
  id,
  open,
  close,
  children,
}: {
  id: string;
  open: boolean;
  close: () => void;
  children: ReactNode;
}) {
  const reduced = useReducedMotion();
  useEffect(() => {
    if (!open) return;
    function dismiss(event: PointerEvent) {
      if (
        !(event.target instanceof Element) ||
        document.querySelector('[role="combobox"][aria-expanded="true"]')
      )
        return;
      if (
        !event.target.closest(
          `#${id}, [aria-controls="${id}"], [data-slot="select-content"]`,
        )
      )
        close();
    }
    document.addEventListener("pointerdown", dismiss);
    return () => document.removeEventListener("pointerdown", dismiss);
  }, [open, id, close]);
  return (
    <div className="layoutAnchor" id={id} inert={!open}>
      <AnimatePresence initial={false}>
        {open && (
          <motion.div
            className="layoutPanel"
            initial={{ height: 0, opacity: 0 }}
            animate={{ height: "auto", opacity: 1 }}
            exit={{ height: 0, opacity: 0 }}
            transition={
              reduced
                ? { duration: 0 }
                : { height: layoutTransition, opacity: { duration: 0.15 } }
            }
          >
            <div>{children}</div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}

export function Options({
  name,
  value,
  items,
  change,
  inherit,
}: {
  name: string;
  value: string | number | null | undefined;
  items: Record<string, string>;
  change: (next: string) => void;
  inherit?: boolean;
}) {
  const ui = useStrings();
  return (
    <Setting name={name}>
      <Choice
        aria-label={name}
        value={value ?? "inherit"}
        onValueChange={change}
      >
        {inherit && <option value="inherit">{ui.inherit}</option>}
        {Object.entries(items).map(([key, label]) => (
          <option key={key} value={key}>
            {label}
          </option>
        ))}
      </Choice>
    </Setting>
  );
}

type Preferences = {
  settings: Settings;
  update: (change: Partial<Settings>) => void;
};
type NoteLayout = {
  value: Layout;
  change: (change: Layout) => void;
  online: boolean;
  notify: (error: string) => void;
};

export function WritingOptions({
  settings,
  update,
  note,
}: Preferences & { note?: NoteLayout }) {
  const ui = useStrings();
  const [fonts, setFonts] = useState<
    { displayName: string; fileName: string }[]
  >([]);
  useEffect(() => {
    if (note?.online)
      api<{ fonts: typeof fonts }>("fonts")
        .then((result) => setFonts(result.fonts))
        .catch((error) => note.notify(error.message));
  }, [note?.online]);
  const select = (
    key: keyof Layout,
    keyDefault: keyof Settings,
    name: string,
    items: Record<string, string>,
  ) => {
    const current = note ? note.value[key] : settings[keyDefault];
    return (
      <Options
        name={name}
        items={items}
        value={current?.toString()}
        inherit={!!note}
        change={(next) => {
          const value =
            next === "inherit"
              ? null
              : key === "verticalLayout"
                ? next === "true"
                : next;
          if (note) note.change({ [key]: value });
          else update({ [keyDefault]: value });
        }}
      />
    );
  };
  return (
    <>
      {select("verticalLayout", "verticalLayout", ui.orientation, {
        false: ui.horizontal,
        true: ui.vertical,
      })}
      {select("writingGuide", "writingGuide", ui.guide, {
        none: ui.none,
        ruled: ui.ruled,
        grid: ui.squares,
      })}
      {select("backgroundPreset", "noteBackgroundPreset", ui.paperTone, {
        default: ui.followTheme,
        paper: ui.paper,
        sepia: ui.sepia,
        mint: ui.mint,
        sky: ui.sky,
        rose: ui.rose,
        graphite: ui.graphite,
        ink: ui.ink,
      })}
      {settings.noteBackground &&
        settings.noteBackground !== "none" &&
        select("backgroundInk", "noteBackgroundInk", ui.inkColor, {
          auto: ui.followTheme,
          dark: ui.dark,
          light: ui.light,
        })}
      {note?.online &&
        select("noteFont", "noteFont", ui.noteFont, {
          system: ui.systemFont,
          ...Object.fromEntries(
            fonts.map((font) => [font.fileName, font.displayName]),
          ),
        })}
      <Setting name={ui.numbers}>
        <HaloSwitch
          aria-label={ui.numbers}
          checked={settings.showLineNumbers}
          onCheckedChange={(showLineNumbers) => update({ showLineNumbers })}
        />
      </Setting>
    </>
  );
}

export function readerMode(settings: Settings) {
  const { readerMode: mode, readerVertical: vertical } = settings;
  return mode === "scroll" || (vertical && mode === "scroll-v")
    ? vertical
      ? "scroll-h"
      : "scroll-v"
    : mode;
}

export function ReadingOptions({ settings, update }: Preferences) {
  const ui = useStrings();
  const numbers = (
    start: number,
    end: number,
    step: number,
    label: (value: number) => string,
  ) =>
    Object.fromEntries(
      Array.from(
        { length: 1 + (end - start) / step },
        (_, index) => start + index * step,
      ).map((value) => [value, label(value)]),
    );
  return (
    <>
      <Setting name={ui.vertical}>
        <HaloSwitch
          aria-label={ui.vertical}
          checked={settings.readerVertical}
          onCheckedChange={(readerVertical) => update({ readerVertical })}
        />
      </Setting>
      <Options
        name={ui.readingMode}
        value={readerMode(settings)}
        change={(readerMode) => update({ readerMode })}
        items={{
          paged: ui.paged,
          "scroll-h": ui.scrollH,
          ...(!settings.readerVertical && { "scroll-v": ui.scrollV }),
        }}
      />
      <Options
        name={ui.readerSize}
        value={settings.readerTextScale}
        change={(next) => update({ readerTextScale: Number(next) })}
        items={numbers(70, 200, 5, (value) => `${value}%`)}
      />
      <Options
        name={ui.spacing}
        value={settings.readerLineHeightTenths}
        change={(next) => update({ readerLineHeightTenths: Number(next) })}
        items={numbers(12, 24, 1, (value) => (value / 10).toFixed(1))}
      />
      <Options
        name={ui.margins}
        value={settings.readerMargin}
        change={(next) => update({ readerMargin: Number(next) })}
        items={numbers(12, 40, 1, (value) => `${value} px`)}
      />
      <Options
        name={ui.paperTone}
        value={settings.readerTheme}
        change={(readerTheme) => update({ readerTheme })}
        items={{
          default: ui.followTheme,
          paper: ui.plain,
          cream: ui.cream,
          night: ui.night,
          ink: ui.ink,
        }}
      />
      <Setting name={ui.corners}>
        <HaloSwitch
          aria-label={ui.corners}
          checked={settings.readerCornerQuotes}
          onCheckedChange={(readerCornerQuotes) =>
            update({ readerCornerQuotes })
          }
        />
      </Setting>
    </>
  );
}
