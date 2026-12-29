import {HaloProgress} from '@/components/ui/halo-progress';
import {Children, isValidElement} from 'react';
import {
  HaloSelect,
  HaloSelectContent,
  HaloSelectItem,
  HaloSelectTrigger,
  HaloSelectValue,
  HaloSelectTrailingIndicator,
} from '@/components/ui/halo-select';
import {HaloCard} from '@/components/ui/halo-card';
import {useStrings} from './i18n';
import {
  HaloCardButton,
  type HaloCardButtonProps,
} from '@/components/ui/halo-card';

export function Button({
  className = '',
  type,
  ...props
}: Omit<HaloCardButtonProps, 'ref'>) {
  return (
    <HaloCardButton
      {...props}
      type={type ?? (props.onClick ? 'button' : 'submit')}
      className={className}
      variant={className === 'primary' ? 'primary' : 'secondary'}
    />
  );
}
import {useLayoutEffect, useRef, type ReactNode} from 'react';
import {Dismiss20Regular} from '@fluentui/react-icons';
export function Icon({
  label,
  onClick,
  children,
  active,
  controls,
  disabled,
}: {
  label: string;
  onClick: () => void;
  children: ReactNode;
  active?: boolean;
  controls?: string;
  disabled?: boolean;
}) {
  return (
    <Button
      className={'icon flat ' + (active ? 'active' : '')}
      title={label}
      aria-label={label}
      aria-controls={controls}
      aria-expanded={controls ? active : undefined}
      aria-pressed={controls ? undefined : active}
      disabled={disabled}
      onClick={onClick}
    >
      {children}
    </Button>
  );
}
export function Modal({
  title,
  close,
  children,
}: {
  title: string;
  close: () => void;
  children: ReactNode;
}) {
  const ui = useStrings();
  const ref = useRef<HTMLDialogElement>(null);
  useLayoutEffect(() => {
    const dialog = ref.current!;
    dialog.showModal();
    return () => dialog.close();
  }, []);
  return (
    <dialog
      ref={ref}
      aria-label={title}
      onCancel={close}
      onClick={e => {
        if (e.target === ref.current) close();
      }}
    >
      <HaloCard padding="none" className="dialogBody">
        <div className="row">
          <h2 className="grow">{title}</h2>
          <Icon label={ui.close} onClick={close}>
            <Dismiss20Regular />
          </Icon>
        </div>
        {children}
      </HaloCard>
    </dialog>
  );
}
export function Empty({children}: {children: ReactNode}) {
  return <div className="empty">{children}</div>;
}
export type Feedback = {
  notify: (message: string) => void;
  run: (action: () => Promise<void>) => void;
};
export function Setting({name, children}: {name: string; children: ReactNode}) {
  return (
    <div className="row setting">
      <span className="grow">{name}</span>
      {children}
    </div>
  );
}
export function Choice(props: {
  'aria-label': string;
  value: string | number;
  children: ReactNode;
  onValueChange: (value: string) => void;
}) {
  const items = Children.toArray(props.children).flatMap(option =>
    isValidElement<{value: string | number; children: ReactNode}>(option)
      ? [
          {
            value: String(option.props.value),
            label: Children.toArray(option.props.children).join(''),
          },
        ]
      : [],
  );
  return (
    <HaloSelect
      className="halo-select"
      items={items}
      value={String(props.value)}
      onValueChange={next => {
        if (typeof next === 'string') props.onValueChange(next);
      }}
    >
      <HaloSelectTrigger aria-label={props['aria-label']}>
        <HaloSelectValue />
        <HaloSelectTrailingIndicator />
      </HaloSelectTrigger>
      <HaloSelectContent>
        {items.map(({value, label}) => (
          <HaloSelectItem key={value} value={value} label={label}>
            {label}
          </HaloSelectItem>
        ))}
      </HaloSelectContent>
    </HaloSelect>
  );
}

export function BookLoading() {
  const ui = useStrings();
  return (
    <div className="bookLoading" role="status">
      <HaloProgress value={null} label={ui.loading} />
    </div>
  );
}
