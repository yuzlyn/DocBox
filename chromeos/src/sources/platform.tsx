import type { ReactNode } from "react";
import { useApp } from "../state/app";
import { goBack, useRoute } from "../shell";
import {
  SegmentedListGroup,
  Button,
  BottomSheet,
  TopAppBar,
} from "../ui/components";
import { labels } from "./labels";
import "../screens/settings.css";
export function useText() {
  return labels(useApp().lang);
}
export function Action({
  children,
  onClick,
  primary,
  disabled,
}: {
  children: ReactNode;
  onClick: () => void;
  primary?: boolean;
  disabled?: boolean;
}) {
  return (
    <Button
      type="button"
      variant={primary ? "filled" : "tonal"}
      disabled={disabled}
      onClick={onClick}
    >
      {children}
    </Button>
  );
}
export function Group({
  items,
}: {
  items: {
    title: string;
    subtitle?: string;
    checked?: boolean;
    onClick: () => void;
  }[];
}) {
  return <SegmentedListGroup rows={items} />;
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
    <BottomSheet open onClose={close} title={title} expandable>
      <div className="src-panel">{children}</div>
    </BottomSheet>
  );
}
export function Screen({
  title,
  close,
  children,
}: {
  title: string;
  close: () => void;
  children: ReactNode;
}) {
  return (
    <div className="settings-page src-page">
      <TopAppBar
        onBack={close}
        title={title}
        backLabel={useApp().strings.back}
      />
      <div className="settings-scroll">
        <div className="src-wrap">{children}</div>
      </div>
    </div>
  );
}
export async function addFile(
  title: string,
  ext: string,
  bytes: Uint8Array<ArrayBuffer>,
) {
  const { importBook } = await import("../data/books");
  await importBook(new File([bytes], `${title.replace(/[\\/]/g, "_")}.${ext}`));
}
export function useManagerRoute() {
  return { close: goBack, add: useRoute().path === "/settings/sources/add" };
}
