import {
  useId,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import {
  Checkmark20Regular,
  ChevronLeft20Regular,
  ChevronRight16Regular,
  Delete20Regular,
} from '@fluentui/react-icons';
import {Button, Icon, type Feedback} from './ui';
import {choose} from './api';
import {format, useStrings} from './i18n';

/** Remember the list position independently for each level of a settings flow. */
export function useSubpage<T extends string>() {
  const [route, setRoute] = useState<T>();
  const origin = useRef<{id: T; top: number} | undefined>(undefined);
  function open(id: T) {
    origin.current = {
      id,
      top: document.querySelector('main')?.scrollTop ?? 0,
    };
    setRoute(id);
  }
  useLayoutEffect(() => {
    if (route || !origin.current) return;
    const {id, top} = origin.current;
    const main = document.querySelector('main');
    main?.scrollTo(0, top);
    main
      ?.querySelector<HTMLElement>(`[data-route="${id}"]`)
      ?.focus({preventScroll: true});
    origin.current = undefined;
  }, [route]);
  return {route, open, back: () => setRoute(undefined)};
}

type PageProps = {
  title: string;
  mode: string;
  className?: string;
  close?: () => void;
  disabled?: boolean;
  subtitle?: string;
  count?: string | number;
  actions?: ReactNode;
  children: ReactNode;
};
export function ManagementPage({
  title,
  mode,
  className = '',
  close,
  disabled,
  subtitle,
  count,
  actions,
  children,
}: PageProps) {
  const ui = useStrings();
  const screen = useRef<HTMLDivElement>(null);
  useLayoutEffect(() => {
    const el = screen.current!;
    el.closest('main')?.scrollTo(0, 0);
    (
      el.querySelector<HTMLElement>(
        'textarea,input[type=search],input[autocomplete=username],input[type=url]:not([readonly]),#source-test',
      ) ?? el.querySelector('h1')!
    ).focus({preventScroll: true});
  }, [mode]);
  useEffect(() => {
    if (!close) return;
    function onKeyDown(event: KeyboardEvent) {
      if (document.querySelector('dialog[open]')) return;
      if (!close || event.defaultPrevented || event.isComposing || event.repeat)
        return;
      if (event.key === 'Escape') {
        if (
          event.target instanceof HTMLInputElement &&
          event.target.type === 'search' &&
          event.target.value
        )
          return;
      } else if (!(event.altKey && event.key === 'ArrowLeft')) return;
      event.preventDefault();
      if (!disabled) close();
    }
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [close, disabled]);
  return (
    <div
      ref={screen}
      key={mode}
      className={`management ${className}`}
      data-mode={mode}
    >
      <div className="row managementHeading">
        {close && (
          <Icon label={ui.back} onClick={close} disabled={disabled}>
            <ChevronLeft20Regular />
          </Icon>
        )}
        <div className="grow">
          <div className="row">
            <h1 tabIndex={-1}>{title}</h1>
            {count !== undefined && <span className="count">{count}</span>}
          </div>
          {subtitle && <small>{subtitle}</small>}
        </div>
        {actions}
      </div>
      {children}
    </div>
  );
}

export function Group({
  title,
  children,
  className = '',
}: {
  title?: string;
  children: ReactNode;
  className?: string;
}) {
  return (
    <section className={`managementGroup ${className}`}>
      {title && <h2>{title}</h2>}
      <div className="managementRows">{children}</div>
    </section>
  );
}
export function RowText({title, value}: {title: string; value?: ReactNode}) {
  return (
    <span className="rowText">
      <span>{title}</span>
      {value && <small>{value}</small>}
    </span>
  );
}
export function PageLink({
  id,
  icon,
  title,
  value,
  open,
}: {
  id: string;
  icon: ReactNode;
  title: string;
  value?: ReactNode;
  open: () => void;
}) {
  return (
    <Button
      className="flat managementLink"
      data-route={id}
      aria-label={title}
      onClick={open}
    >
      {icon}
      <RowText title={title} value={value} />
      <ChevronRight16Regular className="rowChevron" aria-hidden />
    </Button>
  );
}
export type SelectionProps = {
  name: string;
  items: Record<string, string>;
  value: string | number | null | undefined;
  change: (next: string) => void;
};
export function Selections({
  name,
  items,
  value,
  change,
  compact = false,
  hideTitle = false,
  preview,
  lang = false,
}: SelectionProps & {
  compact?: boolean;
  hideTitle?: boolean;
  preview?: (key: string) => ReactNode;
  lang?: boolean;
}) {
  const id = useId();
  return (
    <section className="managementGroup" role="radiogroup" aria-label={name}>
      {!hideTitle && <h2>{name}</h2>}
      <div className={compact ? 'segments' : 'managementRows'}>
        {Object.entries(items).map(([key, label]) => (
          <label
            key={key}
            className="choiceRow"
            lang={lang && key !== 'system' ? key : undefined}
          >
            <input
              type="radio"
              name={id}
              value={key}
              checked={String(value) === key}
              onChange={() => change(key)}
            />
            {preview?.(key)}
            <span>{label}</span>
            {String(value) === key && (
              <Checkmark20Regular className="choiceCheck" aria-hidden />
            )}
          </label>
        ))}
      </div>
    </section>
  );
}

export function AssetRow({
  action,
  icon,
  title,
  value,
  remove,
  checked,
  select,
}: {
  icon?: ReactNode;
  title: string;
  value?: string;
  action?: ReactNode;
  remove?: () => void;
  checked?: boolean;
  select?: () => void;
}) {
  const ui = useStrings();
  const [confirm, ask] = useState(false);
  const row = useRef<HTMLDivElement>(null);
  function cancel() {
    ask(false);
    requestAnimationFrame(() => row.current?.querySelector('button')?.focus());
  }
  return (
    <div
      className="assetRow"
      ref={row}
      onKeyDown={e => {
        if (confirm && e.key === 'Escape') {
          e.preventDefault();
          cancel();
        }
      }}
    >
      {select && !confirm ? (
        <label className="choiceRow">
          {icon}
          <input
            type="radio"
            name="background"
            checked={checked}
            onChange={select}
          />
          <RowText title={title} />
          {checked && (
            <Checkmark20Regular className="choiceCheck" aria-hidden />
          )}
        </label>
      ) : (
        <>
          {icon}
          <RowText
            title={confirm ? format(ui.confirmRemove, title) : title}
            value={confirm ? undefined : value}
          />
        </>
      )}
      {!confirm && action}
      {remove &&
        (confirm ? (
          <div className="row">
            <Button autoFocus onClick={cancel}>
              {ui.cancel}
            </Button>
            <Button
              className="danger"
              onClick={() => {
                ask(false);
                remove();
              }}
            >
              {ui.deleteAction}
            </Button>
          </div>
        ) : (
          <Icon label={format(ui.remove, title)} onClick={() => ask(true)}>
            <Delete20Regular />
          </Icon>
        ))}
    </div>
  );
}

// Electron uses the system picker. The browser preview takes paths on the page.
type ImportRequest = {
  extensions?: string;
  folder?: boolean;
  multiple?: boolean;
  save: (paths: string[]) => Promise<void>;
};
export function useFileImport(run: Feedback['run']) {
  const ui = useStrings();
  const [entry, setEntry] = useState<ImportRequest>();
  function start(request: ImportRequest) {
    if (!window.desktop) {
      setEntry(request);
      return;
    }
    run(async () => {
      const paths = await choose(
        ui,
        request.extensions,
        request.folder,
        request.multiple,
      );
      if (paths.length) await request.save(paths);
    });
  }
  const hint = entry?.folder
    ? ui.folderPath
    : ui.filePath +
      (entry?.multiple ? ui.separatePaths.replace('{sep}', '|') : '');
  const form = entry && (
    <form
      key={hint}
      className="fileEntry"
      onKeyDown={e => {
        if (e.key === 'Escape') {
          e.preventDefault();
          setEntry(undefined);
        }
      }}
      onSubmit={e => {
        e.preventDefault();
        const value = String(new FormData(e.currentTarget).get('path') ?? '');
        const paths = (entry.multiple ? value.split('|') : [value])
          .map(path => path.trim().replace(/^"|"$/g, ''))
          .filter(Boolean);
        if (paths.length)
          run(async () => {
            await entry.save(paths);
            setEntry(undefined);
          });
      }}
    >
      <input
        name="path"
        aria-label={hint}
        placeholder={hint}
        required
        autoFocus
      />
      <Button onClick={() => setEntry(undefined)}>{ui.cancel}</Button>
      <Button className="primary" type="submit">
        {ui.importFile}
      </Button>
    </form>
  );
  return {start, form};
}
