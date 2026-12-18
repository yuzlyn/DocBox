import { ContextMenu as Menu } from "@base-ui/react/context-menu";
import { ChevronRight16Regular } from "@fluentui/react-icons";
import { useState, type ReactNode, type RefObject } from "react";
import { HaloCard } from "@/components/ui/halo-card";
import { Button } from "./ui";
import { useStrings } from "./i18n";

type Field = RefObject<HTMLTextAreaElement | null>;
type Item = [
  label: string,
  hint: string,
  action: () => void,
  disabled?: boolean,
];

function Popup({ children, area }: { children: ReactNode; area?: Field }) {
  return (
    <Menu.Portal>
      <Menu.Positioner className="editorMenu" collisionPadding={8}>
        <Menu.Popup finalFocus={area} className="shadow-sm">
          <HaloCard padding="none" interactive={false} entryIndex={0}>
            {children}
          </HaloCard>
        </Menu.Popup>
      </Menu.Positioner>
    </Menu.Portal>
  );
}

function Items({ entries }: { entries: Item[] }) {
  return entries.map(([label, hint, action, disabled]) => (
    <Menu.Item
      key={label}
      nativeButton
      label={label}
      disabled={disabled}
      onClick={action}
      render={
        <Button className="flat" type="button">
          {label}
          <kbd aria-hidden>{hint}</kbd>
        </Button>
      }
    />
  ));
}

function Submenu({ label, entries }: { label: string; entries: Item[] }) {
  return (
    <Menu.SubmenuRoot>
      <Menu.SubmenuTrigger
        nativeButton
        render={
          <Button className="flat" type="button">
            {label}
            <ChevronRight16Regular />
          </Button>
        }
      />
      <Popup>
        <Items entries={entries} />
      </Popup>
    </Menu.SubmenuRoot>
  );
}

export function EditorMenu({
  area,
  children,
  hidden,
  wrap,
  replaceSelection,
  insertImage,
  notify,
}: {
  area: Field;
  children: ReactNode;
  hidden: boolean;
  wrap: (before: string, after?: string, placeholder?: string) => void;
  replaceSelection: (text: string, offset?: number, length?: number) => void;
  insertImage?: () => void;
  notify: (message: string) => void;
}) {
  const ui = useStrings();
  const [selected, setSelected] = useState(false);
  function edit(command: string) {
    area.current?.focus();
    document.execCommand(command);
  }
  async function paste() {
    const field = area.current;
    if (!field) return;
    field.focus();
    try {
      const text = await navigator.clipboard.readText();
      if (text && field === document.activeElement)
        replaceSelection(text.replace(/\r\n?/g, "\n"));
    } catch (error) {
      notify(String(error));
    }
  }
  function prefix(marker: string) {
    const field = area.current!;
    const { value, selectionStart, selectionEnd } = field;
    const start = value.slice(0, selectionStart).lastIndexOf("\n") + 1;
    const last =
      selectionEnd > selectionStart && value[selectionEnd - 1] === "\n"
        ? selectionEnd - 1
        : selectionEnd;
    const next = value.indexOf("\n", last);
    const end = next === -1 ? value.length : next;
    const lines = value.slice(start, end) || ui.text;
    const result = lines
      .split("\n")
      .map((line, index) => {
        if (marker.startsWith("#")) line = line.replace(/^#{1,6} +/, "");
        return (marker === "1. " ? `${index + 1}. ` : marker) + line;
      })
      .join("\n");
    field.focus();
    field.setSelectionRange(start, end);
    replaceSelection(result, marker.length, result.length - marker.length);
  }
  function block(before: string, after: string, placeholder = ui.text) {
    const field = area.current!;
    const left = field.value.slice(
      Math.max(0, field.selectionStart - 2),
      field.selectionStart,
    );
    const right = field.value.slice(field.selectionEnd, field.selectionEnd + 2);
    const leading =
      !left || left === "\n\n" ? "" : left.endsWith("\n") ? "\n" : "\n\n";
    const trailing =
      !right || right === "\n\n" ? "" : right.startsWith("\n") ? "\n" : "\n\n";
    if (!placeholder) replaceSelection(leading + before + (trailing || "\n\n"));
    else wrap(leading + before, after + trailing, placeholder);
  }
  const columns = [1, 2, 3].map((index) => `${ui.column} ${index}`).join(" | ");
  const inserts: Item[] = [
    [ui.link, "[ ]( )", () => wrap("[", "](https://)")],
    [
      ui.table,
      "| … |",
      () => block(`| ${columns} |\n| --- | --- | --- |\n| `, " |  |  |"),
    ],
    [ui.codeBlock, "```", () => block("```\n", "\n```", ui.code)],
    [ui.equation, "$$", () => block("$$\n", "\n$$", "E = mc^2")],
    [ui.divider, "---", () => block("---", "", "")],
    [
      ui.details,
      "<…>",
      () =>
        block(
          `<details>\n<summary>${ui.title}</summary>\n\n`,
          "\n\n</details>",
        ),
    ],
    [
      ui.timestamp,
      "",
      () => replaceSelection(new Date().toLocaleString(ui.locale)),
    ],
  ];
  if (insertImage) inserts.splice(1, 0, [ui.insertImage, "![ ]", insertImage]);
  return (
    <Menu.Root
      disabled={hidden}
      onOpenChange={(open) => {
        const field = area.current;
        if (open && field)
          setSelected(field.selectionStart !== field.selectionEnd);
      }}
    >
      <Menu.Trigger className="sheet" hidden={hidden}>
        {children}
      </Menu.Trigger>
      <Popup area={area}>
        <Menu.Group>
          <Menu.GroupLabel className="menuLabel">
            {ui.quickInsert}
          </Menu.GroupLabel>
          <Items entries={inserts} />
        </Menu.Group>
        <Menu.Separator />
        <Submenu
          label={ui.heading}
          entries={Array.from({ length: 6 }, (_, index) => [
            `${ui.title} ${index + 1}`,
            `H${index + 1}`,
            () => prefix("#".repeat(index + 1) + " "),
          ])}
        />
        <Submenu
          label={ui.formatText}
          entries={[
            [ui.bold, "Ctrl+B", () => wrap("**")],
            [ui.italic, "Ctrl+I", () => wrap("*")],
            [ui.strike, "~~", () => wrap("~~")],
            [ui.highlight, "==", () => wrap("==")],
            [ui.code, "`", () => wrap("`")],
            [ui.quote, ">", () => prefix("> ")],
            [ui.bulletList, "-", () => prefix("- ")],
            [ui.orderedList, "1.", () => prefix("1. ")],
            [ui.taskList, "[ ]", () => prefix("- [ ] ")],
          ]}
        />
        <Menu.Separator />
        <Items
          entries={[
            [ui.cut, "Ctrl+X", () => edit("cut"), !selected],
            [ui.copy, "Ctrl+C", () => edit("copy"), !selected],
            [ui.paste, "Ctrl+V", paste],
            [ui.selectAll, "Ctrl+A", () => edit("selectAll")],
          ]}
        />
      </Popup>
    </Menu.Root>
  );
}
