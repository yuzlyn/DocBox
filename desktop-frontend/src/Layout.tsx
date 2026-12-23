import {useEffect, useState, type ReactNode} from 'react';
import {AnimatePresence, motion} from 'motion/react';
import {HaloSwitch} from '@/components/ui/halo-switch';
import {layoutTransition, useReducedMotion} from './cult/utils';
import {api, type Layout, type Settings} from './api';
import {useStrings} from './i18n';
import {Selections, Group, type SelectionProps} from './Management';
import {Choice, Setting} from './ui';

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
    document.addEventListener('pointerdown', dismiss);
    return () => document.removeEventListener('pointerdown', dismiss);
  }, [open, id, close]);
  return (
    <div className="layoutAnchor" id={id} inert={!open}>
      <AnimatePresence initial={false}>
        {open && (
          <motion.div
            className="layoutPanel"
            initial={{height: 0, opacity: 0}}
            animate={{height: 'auto', opacity: 1}}
            exit={{height: 0, opacity: 0}}
            transition={
              reduced
                ? {duration: 0}
                : {height: layoutTransition, opacity: {duration: 0.15}}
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
}: SelectionProps & {inherit?: boolean}) {
  const ui = useStrings();
  return (
    <Setting name={name}>
      <Choice
        aria-label={name}
        value={value ?? 'inherit'}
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
}: Preferences & {note?: NoteLayout}) {
  const ui = useStrings();
  const [fonts, setFonts] = useState<{displayName: string; fileName: string}[]>(
    [],
  );
  useEffect(() => {
    if (note?.online)
      api<{fonts: typeof fonts}>('fonts')
        .then(result => setFonts(result.fonts))
        .catch(error => note.notify(error.message));
  }, [note?.online]);
  const Control = note ? Options : PageOptions;
  const select = (
    key: keyof Layout,
    keyDefault: keyof Settings,
    name: string,
    items: Record<string, string>,
  ) => {
    const current = note ? note.value[key] : settings[keyDefault];
    return (
      <Control
        name={name}
        items={items}
        value={current?.toString()}
        inherit={!!note}
        change={next => {
          const value =
            next === 'inherit'
              ? null
              : key === 'verticalLayout'
                ? next === 'true'
                : next;
          if (note) note.change({[key]: value});
          else update({[keyDefault]: value});
        }}
      />
    );
  };
  return (
    <>
      {select('verticalLayout', 'verticalLayout', ui.orientation, {
        false: ui.horizontal,
        true: ui.vertical,
      })}
      {select('writingGuide', 'writingGuide', ui.guide, {
        none: ui.none,
        ruled: ui.ruled,
        grid: ui.squares,
      })}
      {select('backgroundPreset', 'noteBackgroundPreset', ui.paperTone, {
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
        settings.noteBackground !== 'none' &&
        select('backgroundInk', 'noteBackgroundInk', ui.inkColor, {
          auto: ui.followTheme,
          dark: ui.dark,
          light: ui.light,
        })}
      {note?.online &&
        select('noteFont', 'noteFont', ui.noteFont, {
          system: ui.systemFont,
          ...Object.fromEntries(
            fonts.map(font => [font.fileName, font.displayName]),
          ),
        })}
      {note && (
        <Setting name={ui.numbers}>
          <HaloSwitch
            aria-label={ui.numbers}
            checked={settings.showLineNumbers}
            onCheckedChange={showLineNumbers => update({showLineNumbers})}
          />
        </Setting>
      )}
    </>
  );
}

export function readerMode(settings: Settings) {
  const {readerMode: mode, readerVertical: vertical} = settings;
  return mode === 'scroll' || (vertical && mode === 'scroll-v')
    ? vertical
      ? 'scroll-h'
      : 'scroll-v'
    : mode;
}

function PageOptions(props: SelectionProps) {
  const ui = useStrings();
  return (
    <Selections
      {...props}
      compact
      preview={
        props.name === ui.paperTone
          ? key => (
              <span aria-hidden className="paperSample" data-paper={key}>
                Aa
              </span>
            )
          : undefined
      }
    />
  );
}

/** Keep a local preview while dragging. Only persist a completed adjustment. */
function RangeOption({name, value, items, change}: SelectionProps) {
  const keys = Object.keys(items);
  const [draft, setDraft] = useState<string>();
  const selected = draft ?? String(value);
  function commit() {
    if (draft !== undefined && draft !== String(value)) change(draft);
    setDraft(undefined);
  }
  return (
    <label className="rangeOption">
      <span>{name}</span>
      <input
        aria-label={name}
        type="range"
        min={0}
        max={keys.length - 1}
        value={Math.max(0, keys.indexOf(selected))}
        aria-valuetext={items[selected]}
        onChange={e => setDraft(keys[e.target.valueAsNumber])}
        onPointerUp={commit}
        onKeyUp={commit}
        onBlur={commit}
        onPointerCancel={() => setDraft(undefined)}
      />
      <output>{items[selected]}</output>
    </label>
  );
}
function Rows({page, children}: {page: boolean; children: ReactNode}) {
  return page ? <Group>{children}</Group> : <>{children}</>;
}
export function ReadingOptions({
  settings,
  update,
  page = false,
  pdf = false,
}: Preferences & {page?: boolean; pdf?: boolean}) {
  const Select = page ? PageOptions : Options;
  const NumberOption = page ? RangeOption : Options;
  const ui = useStrings();
  const numbers = (
    start: number,
    end: number,
    step: number,
    label: (value: number) => string,
  ) =>
    Object.fromEntries(
      Array.from(
        {length: 1 + (end - start) / step},
        (_, index) => start + index * step,
      ).map(value => [value, label(value)]),
    );
  return (
    <>
      <Rows page={page}>
        {pdf ? (
          <Setting name={ui.pdfRightToLeft}>
            <HaloSwitch
              aria-label={ui.pdfRightToLeft}
              checked={settings.pdfRightToLeft}
              onCheckedChange={pdfRightToLeft => update({pdfRightToLeft})}
            />
          </Setting>
        ) : (
          <Setting name={ui.vertical}>
            <HaloSwitch
              aria-label={ui.vertical}
              checked={settings.readerVertical}
              onCheckedChange={readerVertical => update({readerVertical})}
            />
          </Setting>
        )}
      </Rows>
      <Select
        name={ui.readingMode}
        value={pdf ? settings.pdfMode : readerMode(settings)}
        change={readerMode =>
          update(pdf ? {pdfMode: readerMode} : {readerMode})
        }
        items={{
          paged: ui.paged,
          'scroll-h': ui.scrollH,
          ...((pdf || !settings.readerVertical) && {'scroll-v': ui.scrollV}),
        }}
      />
      <Rows page={page}>
        {!pdf && (
          <>
            <NumberOption
              name={ui.readerSize}
              value={settings.readerTextScale}
              change={next => update({readerTextScale: Number(next)})}
              items={numbers(70, 200, 5, value => `${value}%`)}
            />
            <NumberOption
              name={ui.spacing}
              value={settings.readerLineHeightTenths}
              change={next => update({readerLineHeightTenths: Number(next)})}
              items={numbers(13, 21, 1, value => (value / 10).toFixed(1))}
            />
          </>
        )}
        <NumberOption
          name={ui.margins}
          value={pdf ? settings.pdfMargin : settings.readerMargin}
          change={next =>
            update(
              pdf ? {pdfMargin: Number(next)} : {readerMargin: Number(next)},
            )
          }
          items={numbers(pdf ? 0 : 12, 40, 1, value => `${value} px`)}
        />
      </Rows>
      {!pdf && (
        <>
          <Select
            name={ui.paperTone}
            value={settings.readerTheme}
            change={readerTheme => update({readerTheme})}
            items={{
              default: ui.followTheme,
              paper: ui.plain,
              cream: ui.cream,
              night: ui.night,
              ink: ui.ink,
            }}
          />
          <Rows page={page}>
            <Setting name={ui.corners}>
              <HaloSwitch
                aria-label={ui.corners}
                checked={settings.readerCornerQuotes}
                onCheckedChange={readerCornerQuotes =>
                  update({readerCornerQuotes})
                }
              />
            </Setting>
          </Rows>
        </>
      )}
    </>
  );
}
