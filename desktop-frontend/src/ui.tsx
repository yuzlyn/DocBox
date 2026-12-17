import { useStrings } from "./i18n";
import { useEffect, useRef, type ReactNode } from "react";
import { Dismiss20Regular } from "@fluentui/react-icons";
export function Icon({
  label,
  onClick,
  children,
  active,
  disabled,
}: {
  label: string;
  onClick: () => void;
  children: ReactNode;
  active?: boolean;
  disabled?: boolean;
}) {
  return (
    <button
      className={"icon flat " + (active ? "active" : "")}
      title={label}
      aria-label={label}
      aria-pressed={active}
      disabled={disabled}
      onClick={onClick}
    >
      {children}
    </button>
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
  useEffect(() => {
    ref.current?.showModal();
  }, []);
  return (
    <dialog
      ref={ref}
      aria-label={title}
      onCancel={close}
      onClick={(e) => {
        if (e.target === ref.current) close();
      }}
    >
      <div className="dialogBody">
        <div className="row">
          <h2 className="grow">{title}</h2>
          <Icon label={ui.close} onClick={close}>
            <Dismiss20Regular />
          </Icon>
        </div>
        {children}
      </div>
    </dialog>
  );
}
export function Empty({ children }: { children: ReactNode }) {
  return <div className="empty">{children}</div>;
}
export type Feedback = {
  notify: (message: string) => void;
  run: (action: () => Promise<void>) => void;
};
