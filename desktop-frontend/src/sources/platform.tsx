import type { ReactNode } from "react";
import { RowText } from "../Management";
import { Button, Modal } from "../ui";
import { HaloSwitch } from "@/components/ui/halo-switch";
import {
  ChevronRight16Regular,
  BookOpen20Regular,
  Globe20Regular,
  ArrowDownload20Regular,
  Search20Regular,
} from "@fluentui/react-icons";
import { useStrings } from "../i18n";
import { labels } from "./labels";
export function useText() {
  return labels(useStrings().locale);
}
export function Action({
  children,
  onClick,
  primary,
  disabled,
  danger,
}: {
  children: ReactNode;
  onClick: () => void;
  primary?: boolean;
  disabled?: boolean;
  danger?: boolean;
}) {
  return (
    <Button
      className={danger ? "danger" : primary ? "primary" : ""}
      disabled={disabled}
      onClick={onClick}
    >
      {children}
    </Button>
  );
}

type Item = {
  id?: string;
  title: string;
  subtitle?: string;
  note?: string;
  checked?: boolean;
  disabled?: boolean;
  onClick: () => void;
};
export function Group({
  items,
  kind,
}: {
  items: Item[];
  kind?: "sources" | "books" | "files" | "choose";
}) {
  const Glyph =
    kind === "sources"
      ? Globe20Regular
      : kind === "books"
        ? BookOpen20Regular
        : null;
  return (
    <div className="src-group managementRows">
      {items.map(
        ({ id, title, subtitle, note, checked, disabled, onClick }, i) => {
          const content = <RowText title={title} value={subtitle} />;
          const key = id ?? i;
          if (checked !== undefined && kind !== "choose")
            return (
              <div key={key} className="src-row src-toggle">
                <button
                  className="flat"
                  tabIndex={-1}
                  type="button"
                  disabled={disabled}
                  onClick={onClick}
                >
                  {content}
                </button>
                <HaloSwitch
                  aria-label={title}
                  checked={checked}
                  disabled={disabled}
                  onCheckedChange={onClick}
                />
              </div>
            );
          return (
            <Button
              key={key}
              className="flat src-row"
              data-source={id}
              role={kind === "choose" ? "checkbox" : undefined}
              aria-checked={checked}
              disabled={disabled}
              onClick={onClick}
            >
              {kind === "choose" && (
                <span className="src-check" aria-hidden>
                  {checked ? "✓" : ""}
                </span>
              )}
              {Glyph && <Glyph className="src-symbol" aria-hidden />}
              {content}
              {note && <small className="src-note">{note}</small>}
              {kind !== "choose" &&
                (kind === "files" ? (
                  <ArrowDownload20Regular aria-hidden />
                ) : (
                  <ChevronRight16Regular className="rowChevron" aria-hidden />
                ))}
            </Button>
          );
        },
      )}
    </div>
  );
}
export function Filter({
  value,
  change,
}: {
  value: string;
  change: (next: string) => void;
}) {
  const t = useText();
  return (
    <div className="src-filter">
      <Search20Regular aria-hidden />
      <input
        type="search"
        aria-label={t.filter}
        placeholder={t.filter}
        value={value}
        onChange={(event) => change(event.target.value)}
      />
    </div>
  );
}
export function Panel({
  title,
  close,
  children,
}: {
  title: string;
  close: () => void;
  children: ReactNode;
}) {
  return (
    <Modal title={title} close={close}>
      <div className="src-panel">{children}</div>
    </Modal>
  );
}
export async function addFile(
  title: string,
  ext: string,
  bytes: Uint8Array<ArrayBuffer>,
) {
  if (!window.desktop?.importSource) throw Error("SERVICE");
  await window.desktop.importSource(title, ext, bytes);
  window.dispatchEvent(new Event("docbox:books-changed"));
}
