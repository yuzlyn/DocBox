import { useState, useRef, useEffect, useLayoutEffect } from "react";
import { Action, Group, useText, Filter } from "./platform";
import { sources, saveSources, mergeRules, togglePriority } from "./store";
import { parseSources, fold } from "./parser";
import { signed, login, logout, site, type Source } from "./transport";
import { search } from "./engine";
import { explain, labels } from "./labels";
import {
  Add20Regular,
  DocumentArrowUp20Regular,
  Globe20Regular,
  Delete20Regular,
} from "@fluentui/react-icons";
import { ManagementPage } from "../Management";
import { Button } from "../ui";
type Mode = "list" | "detail" | "add" | "login" | "remove" | "update";
export function status(s: Source, t: ReturnType<typeof labels>) {
  return [
    s.priority ? t.priority : "",
    !s.enabled
      ? t.off
      : !s.auth
        ? ""
        : signed(s)
          ? t.signed
          : s.auth.optional
            ? t.optional
            : t.AUTH,
  ]
    .filter(Boolean)
    .join(" · ");
}
export function Manager({
  close,
  add = false,
}: {
  close: () => void;
  add?: boolean;
}) {
  const t = useText();
  const [items, setItems] = useState<Source[]>([]),
    [mode, setMode] = useState<Mode>(add ? "add" : "list"),
    [filter, setFilter] = useState(""),
    [loading, setLoading] = useState(true),
    [current, select] = useState<Source>(),
    [text, input] = useState(""),
    [msg, message] = useState(""),
    [busy, setBusy] = useState(false),
    [account, user] = useState(""),
    [password, pass] = useState(""),
    [address, setAddress] = useState(""),
    [pending, preview] = useState<Source[]>([]),
    [selected, pick] = useState<string[]>([]);
  const fromLibrary = useRef(add);
  const origin = useRef<{ top: number; id: string } | undefined>(undefined);
  useLayoutEffect(() => {
    if (mode !== "list" || !origin.current) return;
    const main = document.querySelector("main");
    main?.scrollTo(0, origin.current.top);
    main
      ?.querySelector<HTMLElement>(
        `[data-source="${CSS.escape(origin.current.id)}"]`,
      )
      ?.focus({ preventScroll: true });
    origin.current = undefined;
  }, [mode]);
  const file = useRef<HTMLInputElement>(null);
  useEffect(() => {
    sources()
      .then(setItems)
      .catch(() => message(t.storage))
      .finally(() => setLoading(false));
  }, []);
  function go(next: Mode) {
    if (next === "list") fromLibrary.current = false;
    input("");
    message("");
    user("");
    pass("");
    setMode(next);
  }
  function back() {
    if (busy) return;
    if (mode === "list" || (fromLibrary.current && mode === "add")) close();
    else go(["login", "remove", "update"].includes(mode) ? "detail" : "list");
  }
  async function run(fn: () => Promise<void>) {
    if (busy) return;
    setBusy(true);
    message("");
    try {
      await fn();
    } catch (e) {
      message(
        mode === "login" && e instanceof Error && e.message === "AUTH"
          ? t.loginError
          : explain(e, t),
      );
    } finally {
      pass("");
      setBusy(false);
    }
  }
  async function save(entries: Source[], skipped = 0) {
    await saveSources(mergeRules(await sources(), entries));
    setItems(await sources());
    setFilter("");
    go("list");
    message(
      `${t.imported} ${entries.length}${skipped ? ` · ${t.skip} ${skipped}` : ""}`,
    );
  }
  function submit(value: string) {
    void run(async () => {
      const batch = await parseSources(value);
      await save(batch.entries, batch.skipped);
    });
  }
  const s = current;
  function signIn() {
    if (!s || !address || !account || !password) return;
    void run(async () => {
      const changed = {
        ...s,
        base: s.auth?.userOrigin ? site(address) : s.base,
      };
      if (changed.base !== s.base) {
        await saveSources([changed]);
        setItems(await sources());
        select(changed);
      }
      await login(changed, account, password);
      go("detail");
    });
  }
  function testSource() {
    if (!s?.enabled || !text.trim()) return;
    run(async () => {
      const start = performance.now();
      const hits = await search(s, text);
      message(
        `${t.results} ${hits.length} · ${Math.round(performance.now() - start)} ms`,
      );
    });
  }
  const title =
    mode === "list"
      ? t.manage
      : mode === "add"
        ? t.add
        : mode === "login"
          ? t.login
          : mode === "update"
            ? t.update
            : s?.name || t.manage;
  const filtered = items.filter((v) =>
    fold(`${v.name} ${v.base}`).includes(fold(filter.trim())),
  );
  return (
    <ManagementPage
      className="src-page"
      title={title}
      count={
        mode === "list" && !loading && items.length
          ? filter.trim()
            ? `${filtered.length} / ${items.length}`
            : items.length
          : undefined
      }
      close={back}
      mode={mode}
      disabled={busy}
      subtitle={
        s && !["add", "list", "login"].includes(mode) ? s.base : undefined
      }
      actions={
        mode === "list" ? (
          <Action primary onClick={() => go("add")} disabled={busy}>
            <Add20Regular />
            {t.add}
          </Action>
        ) : mode === "add" && fromLibrary.current ? (
          <Action onClick={() => go("list")} disabled={busy}>
            {t.manage}
          </Action>
        ) : null
      }
    >
      <fieldset disabled={busy} className="src-stack" aria-busy={busy}>
        {mode === "list" && (
          <>
            {items.length > 0 && <Filter value={filter} change={setFilter} />}
            {msg && <output>{msg}</output>}
            {loading ? (
              <output>{t.busy}</output>
            ) : !filtered.length ? (
              <div className="src-empty">
                <Globe20Regular />
                <h2>{items.length ? t.empty : t.noSources}</h2>
              </div>
            ) : (
              <Group
                kind="sources"
                items={filtered.map((v) => ({
                  id: v.id,
                  title: v.name,
                  subtitle: new URL(v.base).hostname,
                  note: status(v, t),
                  onClick: () => {
                    origin.current = {
                      top: document.querySelector("main")?.scrollTop ?? 0,
                      id: v.id,
                    };
                    select(v);
                    go("detail");
                  },
                }))}
              />
            )}
          </>
        )}
        {mode === "add" && (
          <>
            <div className="src-field">
              <label htmlFor="source-data">{t.sourceData}</label>
              <textarea
                id="source-data"
                spellCheck={false}
                aria-label="HTTPS / JSON"
                placeholder="https://…  ·  OPDS  ·  JSON"
                value={text}
                onChange={(e) => input(e.target.value)}
                onKeyDown={(e) => {
                  if (
                    e.key === "Enter" &&
                    !e.shiftKey &&
                    !e.nativeEvent.isComposing &&
                    text.trim()
                  ) {
                    e.preventDefault();
                    submit(text);
                  }
                }}
              />
            </div>
            <div className="src-line">
              <Action onClick={() => file.current?.click()}>
                <DocumentArrowUp20Regular />
                {t.file}
              </Action>
              <div className="grow" />
              <Action
                primary
                disabled={!text.trim()}
                onClick={() => submit(text)}
              >
                {t.import}
              </Action>
            </div>
            <input
              hidden
              ref={file}
              type="file"
              accept=".json,.txt,application/json"
              onChange={(e) => {
                const f = e.target.files?.[0];
                e.target.value = "";
                if (f)
                  void run(async () => {
                    if (f.size > 33554432) throw Error("LIMIT");
                    const data = await parseSources(await f.text());
                    await save(data.entries, data.skipped);
                  });
              }}
            />
          </>
        )}
        {mode === "detail" && s && (
          <>
            <Group
              items={[
                {
                  title: t.enable,
                  checked: s.enabled,
                  onClick: () =>
                    run(async () => {
                      const changed = { ...s, enabled: !s.enabled };
                      await saveSources([changed]);
                      select(changed);
                      setItems(await sources());
                    }),
                },
                ...(s.enabled || s.priority
                  ? [
                      {
                        title: t.priority,
                        checked: !!s.priority,
                        onClick: () =>
                          run(async () => {
                            select(await togglePriority(s.id));
                            setItems(await sources());
                          }),
                      },
                    ]
                  : []),
                ...(s.auth && s.enabled
                  ? [
                      {
                        title: signed(s) ? t.logout : t.login,

                        onClick: () => {
                          if (signed(s))
                            return run(async () => {
                              await logout(s);
                              setItems(await sources());
                            });
                          setAddress(
                            s.base.endsWith(".invalid/") ? "" : s.base,
                          );
                          go("login");
                        },
                      },
                    ]
                  : []),
                ...(s.subscription
                  ? [
                      {
                        title: t.update,
                        onClick: () =>
                          run(async () => {
                            const batch = await parseSources(s.subscription);
                            preview(batch.entries);
                            pick(
                              batch.entries
                                .filter((v) => items.some((o) => o.id === v.id))
                                .map((v) => v.id),
                            );
                            go("update");
                          }),
                      },
                    ]
                  : []),
              ]}
            />
            {s.enabled && (
              <div className="src-field">
                <div className="src-line">
                  <input
                    id="source-test"
                    onKeyDown={(e) => {
                      if (e.key === "Enter" && !e.nativeEvent.isComposing)
                        testSource();
                    }}
                    aria-label={t.keyword}
                    placeholder={t.title}
                    value={text}
                    onChange={(e) => input(e.target.value)}
                  />
                  <Action disabled={!text.trim()} onClick={testSource}>
                    {t.check}
                  </Action>
                </div>
                {(msg || busy) && <output>{msg || t.busy}</output>}
              </div>
            )}
            {!s.enabled && (msg || busy) && <output>{msg || t.busy}</output>}
            <div className="src-delete">
              <Button className="flat" onClick={() => go("remove")}>
                <Delete20Regular />
                {t.remove}
              </Button>
            </div>
          </>
        )}
        {mode === "remove" && s && (
          <div className="src-stack">
            <h2>{t.removeSource}</h2>
            <p>{t.removeHint}</p>
            <div className="src-line src-end">
              <Action onClick={back}>{t.cancel}</Action>
              <Action
                danger
                onClick={() =>
                  run(async () => {
                    await saveSources([s], true);
                    setItems(await sources());
                    go("list");
                    message(t.removed);
                  })
                }
              >
                {t.remove}
              </Action>
            </div>
          </div>
        )}
        {mode === "login" && s && (
          <>
            <small>{t.verifySite}</small>
            <label className="src-field">
              {t.address}
              <input
                aria-label={t.address}
                type="url"
                placeholder={t.address}
                readOnly={!s.auth?.userOrigin}
                value={address}
                onChange={(e) => setAddress(e.target.value)}
              />
            </label>
            <label className="src-field">
              {t.account}
              <input
                placeholder={t.account}
                aria-label={t.account}
                value={account}
                autoComplete="username"
                onChange={(e) => user(e.target.value)}
              />
            </label>
            <label className="src-field">
              {t.password}
              <input
                placeholder={t.password}
                aria-label={t.password}
                type="password"
                autoComplete="current-password"
                onKeyDown={(e) => {
                  if (e.key === "Enter" && !e.nativeEvent.isComposing) signIn();
                }}
                value={password}
                onChange={(e) => pass(e.target.value)}
              />
            </label>
            <Action
              primary
              disabled={!address || !account || !password}
              onClick={signIn}
            >
              {t.login}
            </Action>
          </>
        )}
        {mode === "update" && (
          <>
            <Action
              primary
              disabled={!selected.length}
              onClick={() =>
                run(() => save(pending.filter((v) => selected.includes(v.id))))
              }
            >
              {t.update} ({selected.length})
            </Action>
            <Group
              kind="choose"
              items={pending.map((v) => ({
                id: v.id,
                title: v.name,
                subtitle: new URL(v.base).hostname,
                checked: selected.includes(v.id),
                onClick: () =>
                  pick(
                    selected.includes(v.id)
                      ? selected.filter((id) => id !== v.id)
                      : [...selected, v.id],
                  ),
              }))}
            />
          </>
        )}
        {mode !== "list" && mode !== "detail" && msg && <output>{msg}</output>}
        {mode !== "detail" && busy && <output>{t.busy}</output>}
      </fieldset>
    </ManagementPage>
  );
}
