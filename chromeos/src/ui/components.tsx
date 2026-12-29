/**
 * M3 基礎元件。
 *
 * 這裡的每個元件都對應 Compose 的一個東西，命名刻意保持一致（TopAppBar、
 * SegmentedListGroup、SettingsRow、Switch、RadioRow……），因為「ui 一致」這件事
 * 只有在兩邊能一對一比對時才驗得動。
 *
 * 樣式一律寫在 `components.css`，元件本身只負責結構與狀態。
 */

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useId,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
  type ButtonHTMLAttributes,
  type CSSProperties,
  type ReactNode,
} from 'react';

import {Icon, type IconName} from './Icon';
import './components.css';

// ---------------------------------------------------------------- 漣漪 / 按壓

interface PressableProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  scale?: boolean;
  style?: CSSProperties;
}

/** 有漣漪與縮放回饋的可按區域。 */
export function Pressable({
  scale = true,
  style,
  children,
  ...rest
}: PressableProps) {
  return (
    <button
      {...rest}
      className={`pressable ripple ${scale ? 'deform' : ''} ${rest.className ?? ''}`.trim()}
      style={style}
      onPointerDown={event => {
        rest.onPointerDown?.(event);
        const el = event.currentTarget;
        const rect = el.getBoundingClientRect();
        const x = event.clientX - rect.left,
          y = event.clientY - rect.top;
        const radius = Math.hypot(
          Math.max(x, rect.width - x),
          Math.max(y, rect.height - y),
        );
        el.style.setProperty('--rx', x + 'px');
        el.style.setProperty('--ry', y + 'px');
        el.style.setProperty('--reach', radius + 'px');
      }}
    >
      {children}
      <span className="ripple-host" />
    </button>
  );
}

// ---------------------------------------------------------------- 按鈕

type ButtonVariant = 'filled' | 'tonal' | 'outlined' | 'text' | 'elevated';

export function Button({
  variant = 'text',
  icon,
  children,
  fullWidth,
  ...rest
}: PressableProps & {
  variant?: ButtonVariant;
  icon?: IconName;
  fullWidth?: boolean;
}) {
  return (
    <Pressable
      {...rest}
      className={`m3-button m3-button-${variant} ${fullWidth ? 'full' : ''} ${rest.className ?? ''}`.trim()}
    >
      {icon ? <Icon name={icon} size={18} /> : null}
      {children ? <span>{children}</span> : null}
    </Pressable>
  );
}

/** 圓形圖示鈕。側邊欄、頂欄用。 */
export function IconButton({
  icon,
  label,
  size = 24,
  tonal = false,
  ...rest
}: PressableProps & {
  icon: IconName | string;
  label: string;
  size?: number;
  tonal?: boolean;
}) {
  return (
    <Pressable
      {...rest}
      aria-label={label}
      title={label}
      className={`m3-icon-button ${tonal ? 'tonal' : ''} ${rest.className ?? ''}`.trim()}
    >
      <Icon name={icon} size={size} />
    </Pressable>
  );
}

/** M3 的 FAB（可延伸成菜單的那種）。 */
export function Fab({
  expanded = false,
  onClick,
  label,
  children,
}: {
  expanded?: boolean;
  onClick: () => void;
  label: string;
  children?: ReactNode;
}) {
  return (
    <button
      className={`m3-fab ${expanded ? 'expanded' : ''}`}
      onClick={onClick}
      aria-label={label}
      aria-expanded={expanded}
    >
      <Icon name="add" size={24} className="fab-icon" />
      {children}
    </button>
  );
}

// ---------------------------------------------------------------- 頂欄

export function TopAppBar({
  title,
  onBack,
  backLabel,
  actions,
  subtitle,
  className = '',
}: {
  title: ReactNode;
  onBack?: () => void;
  /**
   * 返回鍵的無障礙名稱。外殼不自己查字串表（這裡是純元件層，
   * 硬寫中文會讓英法文介面漏中文），由呼叫端傳 `strings.back`。
   */
  backLabel?: string;
  actions?: ReactNode;
  subtitle?: ReactNode;
  className?: string;
}) {
  return (
    <header className={`m3-topbar ${className}`.trim()}>
      {onBack ? (
        <IconButton
          icon="arrow_back"
          label={backLabel ?? 'Back'}
          onClick={onBack}
          className="topbar-back"
        />
      ) : null}
      <div className="topbar-title-wrap">
        <h1 className="t-title-large topbar-title">{title}</h1>
        {subtitle ? (
          <div className="t-body-small topbar-subtitle">{subtitle}</div>
        ) : null}
      </div>
      {actions ? <div className="topbar-actions">{actions}</div> : null}
    </header>
  );
}

// ---------------------------------------------------------------- 開關

export function Switch({
  checked,
  onChange,
  disabled = false,
  label,
}: {
  checked: boolean;
  onChange?: (next: boolean) => void;
  disabled?: boolean;
  label?: string;
}) {
  const track = (
    <span aria-hidden className={`m3-switch ${checked ? 'on' : ''}`}>
      <span className="switch-thumb" />
    </span>
  );
  if (!onChange) return track;
  return (
    <button
      className="switch-target"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      disabled={disabled}
      onClick={() => onChange(!checked)}
    >
      {track}
    </button>
  );
}

/**
 * 單選列。
 *
 * 已選中的那一列不能再點 —— Compose 的 `SettingsRadioRow` 就是這樣，
 * 避免使用者「取消選取」出一個沒有選項的狀態。
 */
export function RadioRow({
  selected,
  onClick,
  label,
  subtitle,
  icon,
  disabled = false,
}: {
  selected: boolean;
  onClick: () => void;
  label: ReactNode;
  /** 副標：與 `SettingsRow` 的 subtitle 同位、同字級。 */
  subtitle?: ReactNode;
  /** 圖示槽：與 `SettingsRow` 同寬，沒有圖示時留空以保持文字左緣對齊。 */
  icon?: IconName | string;
  disabled?: boolean;
}) {
  return (
    <div
      className={`m3-radio-row ${selected ? 'selected' : ''} ${disabled ? 'disabled' : ''}`.trim()}
      role="radio"
      aria-checked={selected}
      tabIndex={disabled ? -1 : 0}
      onClick={() => {
        if (!disabled && !selected) onClick();
      }}
      onKeyDown={e => {
        if ((e.key === 'Enter' || e.key === ' ') && !disabled && !selected) {
          e.preventDefault();
          onClick();
        }
      }}
    >
      {/*
        圖示槽即使在沒有圖示時也要佔位。
        否則有圖示的列文字左緣是 484、沒有的列是 508，同一頁裡出現兩條
        文字軸線——這正是「大小各異」看得到的來源之一。
      */}
      {/*
        圖示尺寸必須與 `.segmented-item` 一致：那裡是 `size={20}`。
        用 24 會讓文字左緣差 4px（實測 520 vs 524），
        在整齊的列表裡 4px 就看得出來。
      */}
      <span className="segmented-icon-slot">
        {icon ? (
          <Icon name={icon} size={20} className="segmented-icon" />
        ) : null}
      </span>
      <span className="segmented-text">
        {/*
          字級必須與 `.segmented-item` 的標題完全一致（t-title-medium = 16px）。
          這裡折騰過兩次：先用 t-body-large（16px 但行高不同），
          再改成 t-body-medium（14px），兩次都讓同一頁出現兩種字級。
          對齊的基準是「列標題」這個語意角色，不是「單選鈕」這個元件種類——
          兩者在畫面上是同一種東西。
        */}
        <span className="t-title-medium segmented-item-title radio-label">
          {label}
        </span>
        {subtitle ? (
          <span className="t-body-small segmented-item-subtitle">
            {subtitle}
          </span>
        ) : null}
      </span>
      <Switch checked={selected} disabled={disabled} />
    </div>
  );
}

// ---------------------------------------------------------------- 分段列表

/** 清單說明屬於整組，獨立於可點擊的選項。 */
export function ListHint({children}: {children: ReactNode}) {
  return (
    <div role="note" className="list-hint t-body-medium">
      <Icon name="info" size={18} />
      <span>{children}</span>
    </div>
  );
}

export interface SegmentedRow {
  icon?: IconName | string;
  title: ReactNode;
  subtitle?: ReactNode;
  trailing?: ReactNode;
  checked?: boolean;
  showChevron?: boolean;
  enabled?: boolean;
  onClick?: () => void;
}

/**
 * 分段列表群組。
 *
 * 這組圓角是 M3 的「連續清單」：只有第一列的上緣與最後一列的下緣是 20dp，
 * 中間都是 4dp。做法是給每一列算 `data-pos`，CSS 用屬性選擇器處理。
 */
export function SegmentedListGroup({
  title,
  rows,
  hint,
  className = '',
}: {
  title?: ReactNode;
  hint?: string;
  rows: SegmentedRow[];
  className?: string;
}) {
  return (
    <section className={`segmented-group ${className}`.trim()}>
      {title ? (
        <div className="t-label-large segmented-title">{title}</div>
      ) : null}
      <div className="segmented-items">
        {rows.map((row, index) => {
          const pos =
            rows.length === 1 && !hint
              ? 'only'
              : index === 0
                ? 'first'
                : index === rows.length - 1 && !hint
                  ? 'last'
                  : 'middle';
          const enabled = row.enabled !== false;
          return (
            <div
              key={index}
              role={
                row.checked !== undefined
                  ? 'switch'
                  : row.onClick
                    ? 'button'
                    : 'listitem'
              }
              aria-checked={row.checked}
              aria-disabled={!enabled}
              data-pos={pos}
              className={`segmented-item ${enabled ? '' : 'disabled'} ${
                row.onClick && enabled ? 'clickable' : ''
              }`.trim()}
              onClick={() => {
                if (enabled) row.onClick?.();
              }}
              tabIndex={row.onClick && enabled ? 0 : -1}
              onKeyDown={e => {
                if (
                  (e.key === 'Enter' || e.key === ' ') &&
                  enabled &&
                  row.onClick
                ) {
                  e.preventDefault();
                  row.onClick();
                }
              }}
            >
              <div className="row-face">
                {row.icon ? (
                  <Icon name={row.icon} size={20} className="segmented-icon" />
                ) : null}
                <div className="segmented-text">
                  <div className="t-title-medium segmented-item-title">
                    {row.title}
                  </div>
                  {row.subtitle ? (
                    <div className="t-body-small segmented-item-subtitle">
                      {row.subtitle}
                    </div>
                  ) : null}
                </div>
                {row.checked !== undefined ? (
                  <Switch checked={row.checked} />
                ) : (
                  row.trailing
                )}
                {row.checked === undefined &&
                row.showChevron !== false &&
                row.onClick ? (
                  <Icon
                    name="chevron_right"
                    size={20}
                    className="segmented-chevron"
                  />
                ) : null}
              </div>
            </div>
          );
        })}
        {hint && <ListHint>{hint}</ListHint>}
      </div>
    </section>
  );
}

// ---------------------------------------------------------------- 對話框

export function Dialog({
  open,
  onClose,
  title,
  children,
  actions,
}: {
  open: boolean;
  onClose: () => void;
  title: ReactNode;
  children?: ReactNode;
  actions?: ReactNode;
}) {
  const ref = useModal(open);
  const heading = useId();
  if (!open) return null;
  return (
    <dialog
      ref={ref}
      className="dialog-scrim"
      aria-labelledby={heading}
      onCancel={event => {
        event.preventDefault();
        onClose();
      }}
      onClick={event => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <div className="m3-dialog">
        <div className="dialog-scroll">
          <h2 id={heading} className="t-headline-small dialog-title">
            {title}
          </h2>
          {children ? (
            <div className="dialog-body t-body-medium">{children}</div>
          ) : null}
        </div>
        {actions ? <div className="dialog-actions">{actions}</div> : null}
      </div>
    </dialog>
  );
}

function useModal(open: boolean) {
  const ref = useRef<HTMLDialogElement>(null);
  useLayoutEffect(() => {
    if (!open) return;
    const dialog = ref.current!;
    dialog.showModal();
    return () => dialog.close();
  }, [open]);
  return ref;
}

// ---------------------------------------------------------------- 底部彈層

export function BottomSheet({
  expandable = false,
  open,
  onClose,
  title,
  children,
}: {
  expandable?: boolean;
  open: boolean;
  onClose: () => void;
  title?: ReactNode;
  children: ReactNode;
}) {
  const ref = useModal(open);
  const [expanded, setExpanded] = useState(false);
  const start = useRef(0);
  const heading = useId();
  if (!open) return null;
  return (
    <dialog
      ref={ref}
      className="sheet-scrim"
      aria-labelledby={title ? heading : undefined}
      onCancel={event => {
        event.preventDefault();
        onClose();
      }}
      onClick={event => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <div
        className="m3-sheet"
        data-source-size={
          expandable ? (expanded ? 'large' : 'medium') : undefined
        }
      >
        <div
          className="sheet-handle"
          onPointerDown={e => {
            start.current = e.clientY;
            e.currentTarget.setPointerCapture(e.pointerId);
          }}
          onPointerUp={e => {
            const dy = e.clientY - start.current;
            if (expandable && dy < -40) setExpanded(true);
            if (dy > 48) {
              if (expandable && expanded) setExpanded(false);
              else onClose();
            }
            if (expandable && Math.abs(dy) < 6) setExpanded(v => !v);
          }}
        />
        <div className="sheet-body">
          {title ? (
            <div id={heading} className="t-title-large sheet-title">
              {title}
            </div>
          ) : null}
          {children}
        </div>
      </div>
    </dialog>
  );
}

// ---------------------------------------------------------------- 提示條

interface SnackbarMessage {
  id: number;
  text: string;
  action?: {label: string; onClick: () => void};
}

const SnackbarContext = createContext<
  ((text: string, action?: SnackbarMessage['action']) => void) | null
>(null);

export function SnackbarProvider({children}: {children: ReactNode}) {
  const [queue, setQueue] = useState<SnackbarMessage[]>([]);

  const show = useCallback(
    (text: string, action?: SnackbarMessage['action']) => {
      setQueue(prev => [
        ...prev,
        {id: Date.now() + Math.random(), text, action},
      ]);
    },
    [],
  );

  const current = queue[0];

  useEffect(() => {
    if (!current) return;
    const timer = window.setTimeout(() => {
      setQueue(prev => prev.slice(1));
    }, 4000);
    return () => window.clearTimeout(timer);
  }, [current]);

  return (
    <SnackbarContext.Provider value={show}>
      {children}
      {current ? (
        <div className="snackbar" role="status">
          <span className="t-body-medium snackbar-text">{current.text}</span>
          {current.action ? (
            <button
              className="snackbar-action t-label-large"
              onClick={() => {
                current.action?.onClick();
                setQueue(prev => prev.slice(1));
              }}
            >
              {current.action.label}
            </button>
          ) : null}
        </div>
      ) : null}
    </SnackbarContext.Provider>
  );
}

export function useSnackbar() {
  const ctx = useContext(SnackbarContext);
  if (!ctx) throw new Error('useSnackbar 必須在 <SnackbarProvider> 內使用');
  return ctx;
}

// ---------------------------------------------------------------- 其他小件

/** 內容寬度限制。設定/個人檔案/統計三頁的寬度不同，用同一支元件收斂。 */
export function Constrained({
  maxWidth,
  children,
  className = '',
}: {
  maxWidth: number;
  children: ReactNode;
  className?: string;
}) {
  return (
    <div className={`constrained ${className}`.trim()} style={{maxWidth}}>
      {children}
    </div>
  );
}

/** 頭像。有圖顯示圖，沒有就用首字母。 */
export function Avatar({
  src,
  name,
  size = 40,
  onClick,
  label,
}: {
  src?: string;
  name?: string;
  size?: number;
  onClick?: () => void;
  label?: string;
}) {
  const initial = (name || '').trim().charAt(0).toUpperCase();
  const content = src ? (
    <img src={src} alt="" className="avatar-img" />
  ) : initial ? (
    <span className="avatar-initial" style={{fontSize: size * 0.42}}>
      {initial}
    </span>
  ) : (
    <Icon name="person" size={Math.round(size * 0.55)} />
  );

  const style = {width: size, height: size};
  if (onClick) {
    return (
      <Pressable
        className="avatar"
        style={style}
        onClick={onClick}
        aria-label={label ?? '個人檔案'}
        scale={false}
      >
        {content}
      </Pressable>
    );
  }
  return (
    <div className="avatar" style={style} aria-label={label}>
      {content}
    </div>
  );
}

/** 空狀態。統計、書櫃、字型、字典都用同一種版式。 */
export function EmptyState({text, hint}: {text: string; hint?: string}) {
  return (
    <div className="empty-state">
      <div className="t-title-medium empty-title">{text}</div>
      {hint ? <div className="t-body-small empty-hint">{hint}</div> : null}
    </div>
  );
}

/** 進度圈。只在真的在等東西時出現。 */
export function BookLoading({label}: {label: string}) {
  return (
    <div className="book-loading" role="status">
      <Spinner size={28} />
      <span>{label}</span>
    </div>
  );
}

export function Spinner({size = 20}: {size?: number}) {
  return (
    <span
      className="spinner"
      style={{width: size, height: size}}
      aria-label="載入中"
    />
  );
}

export function Appear({
  children,
  as = 'div',
  className = '',
}: {
  children: ReactNode;
  as?: 'div' | 'section';
  className?: string;
}) {
  const Tag = as;
  /*
   * 進場動畫只該播一次。
   *
   * 這裡原本只掛 `animation`，而 `.appear` 的元素在每次父層 re-render 時
   * 都會被 React 沿用（節點沒換），照理說不會重播——但只要外層的 key
   * 或祖先重新掛載（例如路由容器用了 `key={route.path}`），
   * 動畫就會從頭再來一次。
   *
   * 實際症狀：在設定頁切一個開關，所有分組會一起淡入，看起來像整頁在閃。
   * 用 `animation-fill-mode: both` + 只播一次的計時器把狀態記在節點上，
   * 播完就把動畫移掉，之後的 re-render 不會再閃。
   */
  const ref = useRef<HTMLElement | null>(null);
  useEffect(() => {
    const node = ref.current;
    if (!node) return;
    const done = () => node.classList.add('appear-done');
    // animationend 在 delay 之後才觸發；動畫被停用時（prefers-reduced-motion
    // 或舊瀏覽器）也要能標記完成，所以補一個計時器當保險。
    node.addEventListener('animationend', done, {once: true});
    const timer = window.setTimeout(done, 600);
    return () => {
      node.removeEventListener('animationend', done);
      window.clearTimeout(timer);
    };
  }, []);
  return (
    <Tag ref={ref as never} className={`appear ${className}`.trim()}>
      {children}
    </Tag>
  );
}

/** 給 aria 用的穩定 id。 */
export function useAriaId(prefix: string): string {
  const id = useId();
  return useMemo(() => `${prefix}${id.replace(/[:]/g, '')}`, [prefix, id]);
}
