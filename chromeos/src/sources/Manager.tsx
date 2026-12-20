import { useState, useRef, useEffect } from "react";
import { Action, Group, Screen, useText } from "./platform";
import { sources, saveSources, mergeRules, togglePriority } from "./store";
import { parseSources, fold } from "./parser";
import { signed, login, logout, site, type Source } from "./transport";
import { search } from "./engine";
import { explain, labels } from "./labels";
import "./sources.css";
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
    [mode, setMode] = useState(add ? "add" : "list"),
    [current, select] = useState<Source>(),
    [text, input] = useState(""),
    [msg, message] = useState(""),
    [busy, setBusy] = useState(false),
    [account, user] = useState(""),
    [password, pass] = useState(""),
    [address, setAddress] = useState(""),
    [pending, preview] = useState<Source[]>([]),
    [selected, pick] = useState<string[]>([]);
  const file = useRef<HTMLInputElement>(null);
  useEffect(() => {
    sources()
      .then(setItems)
      .catch(() => message(t.storage));
  }, []);
  function go(next: string) {
    input("");
    message("");
    user("");
    pass("");
    setMode(next);
  }
  function back() {
    if (busy) return;
    if (mode === "list" || (add && mode === "add")) close();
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
    go("list");
    message(`${t.done} ${entries.length} · ${t.skip} ${skipped}`);
  }
  function submit(value: string) {
    void run(async () => {
      const batch = await parseSources(value);
      await save(batch.entries, batch.skipped);
    });
  }
  const s = current;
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
    fold(`${v.name} ${v.base}`).includes(fold(text)),
  );
  return (
    <Screen title={title} close={back}>
      <fieldset disabled={busy} className="src-stack" key={mode}>
        {mode === "list" && (
          <>
            <div className="src-line">
              <input
                type="search"
                aria-label={t.filter}
                placeholder={t.filter}
                value={text}
                onChange={(e) => input(e.target.value)}
              />
              <Action primary onClick={() => go("add")}>
                {t.add}
              </Action>
            </div>
            {msg && <output>{msg}</output>}
            {filtered.length > 0 && (
              <Group
                items={filtered.map((v) => ({
                  title: v.name,
                  subtitle: [new URL(v.base).hostname, status(v, t)]
                    .filter(Boolean)
                    .join(" · "),
                  onClick: () => {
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
            <textarea
              aria-label="HTTPS / JSON"
              placeholder="https://… / JSON"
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
            <div className="src-line">
              <Action onClick={() => file.current?.click()}>{t.file}</Action>
              {!!text.trim() && (
                <Action primary onClick={() => submit(text)}>
                  {t.import}
                </Action>
              )}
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
            <Group items={[{ title: t.manage, onClick: () => go("list") }]} />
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
                        subtitle: s.base,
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
              <div className="src-line src-enter">
                <input
                  aria-label={t.keyword}
                  placeholder={t.keyword}
                  value={text}
                  onChange={(e) => input(e.target.value)}
                />
                <Action
                  disabled={!text.trim()}
                  onClick={() =>
                    run(async () => {
                      const start = performance.now();
                      const hits = await search(s, text);
                      message(
                        `${hits.length} · ${Math.round(performance.now() - start)} ms`,
                      );
                    })
                  }
                >
                  {t.check}
                </Action>
              </div>
            )}
            <Group items={[{ title: t.remove, onClick: () => go("remove") }]} />
          </>
        )}
        {mode === "remove" && s && (
          <div className="src-line">
            <Action onClick={back}>{t.cancel}</Action>
            <Action
              primary
              onClick={() =>
                run(async () => {
                  await saveSources([s], true);
                  setItems(await sources());
                  go("list");
                })
              }
            >
              {t.remove}
            </Action>
          </div>
        )}
        {mode === "login" && s && (
          <>
            <input
              aria-label={t.address}
              type="url"
              placeholder={t.address}
              readOnly={!s.auth?.userOrigin}
              value={address}
              onChange={(e) => setAddress(e.target.value)}
            />
            <input
              placeholder={t.account}
              aria-label={t.account}
              value={account}
              autoComplete="username"
              onChange={(e) => user(e.target.value)}
            />
            <input
              placeholder={t.password}
              aria-label={t.password}
              type="password"
              autoComplete="current-password"
              value={password}
              onChange={(e) => pass(e.target.value)}
            />
            <Action
              primary
              disabled={!address || !account || !password}
              onClick={() =>
                run(async () => {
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
                })
              }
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
              items={pending.map((v) => ({
                title: v.name,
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
        {mode !== "list" && msg && <output>{msg}</output>}
        {busy && <output>{t.busy}</output>}
      </fieldset>
    </Screen>
  );
}
