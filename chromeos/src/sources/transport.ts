export type Auth = {
  type: "basic" | "form";
  path?: string;
  usernameField?: string;
  passwordField?: string;
  sessionCookie?: string;
  fields?: Record<string, string>;
  userOrigin?: boolean;
  defaultOrigin?: string;
  optional?: boolean;
};
export type Rules = Record<string, string>;
export type Source = {
  id: string;
  name: string;
  base: string;
  subscription: string;
  enabled: boolean;
  priority?: boolean;
  auth?: Auth;
  opds: boolean;
  subsection: boolean;
  pageSize: number;
  searchUrl: string;
  filterLocal: boolean;
  comic: boolean;
  search: Rules;
  info: Rules;
  toc: Rules;
  content: Rules;
};
type Reply = {
  url: string;
  type: string;
  bytes: Uint8Array<ArrayBuffer>;
  token?: string;
  error?: string;
};
type Bridge = {
  desktop?: { sourceRequest?: (input: object) => Promise<Reply> };
};
async function request(input: object): Promise<Reply> {
  const bridge = (window as Bridge).desktop?.sourceRequest;
  if (bridge) return bridge(input);
  const result = await fetch("/api/book-sources", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
    cache: "no-store",
  });
  const header = result.headers.get("X-DocBox-Result");
  if (!result.ok || !header) throw Error("SERVICE");
  return {
    ...JSON.parse(decodeURIComponent(header)),
    bytes: new Uint8Array(await result.arrayBuffer()),
  };
}
const tokens = new Map<string, { base: string; token: string }>();
export function signed(s: Source) {
  return tokens.get(s.id)?.base === s.base;
}
export async function logout(s: Source) {
  const token = tokens.get(s.id)?.token;
  tokens.delete(s.id);
  if (token) await request({ operation: "logout", token }).catch(() => {});
}
export async function login(s: Source, account: string, password: string) {
  const result = await request({
    operation: "login",
    url: s.base,
    auth: s.auth,
    account,
    password,
  });
  if (!result.token) throw Error(result.error || "AUTH");
  await logout(s);
  tokens.set(s.id, { base: s.base, token: result.token });
}
export async function load(
  url: string,
  s?: Source,
  kind = "page",
  body?: string,
) {
  if (s && !s.enabled) throw Error("DISABLED");
  const token = s && signed(s) ? tokens.get(s.id)?.token : undefined;
  if (s?.auth && !s.auth.optional && !token) throw Error("AUTH");
  const result = await request({ operation: "read", url, body, token, kind });
  if (result.error) {
    if (result.error === "AUTH" && s && tokens.get(s.id)?.token === token)
      tokens.delete(s.id);
    throw Error(result.error);
  }
  return result;
}
export async function page(url: string, s?: Source, body?: string) {
  const result = await load(url, s, s ? "page" : "subscription", body);
  const charset =
    result.type.match(/charset=["']?([\w-]+)/i)?.[1] ||
    new TextDecoder()
      .decode(result.bytes.subarray(0, 2048))
      .match(/<meta[^>]+charset=["']?([\w-]+)/i)?.[1];
  return {
    url: result.url,
    text: new TextDecoder(charset || "utf-8").decode(result.bytes).trim(),
  };
}
export function link(value: string, base?: string) {
  const u = new URL(base ? value.replace(/^http:/i, "https:") : value, base);
  if (
    u.protocol !== "https:" ||
    u.username ||
    u.password ||
    u.href.length > 8192 ||
    /(^|\.)(local|localhost)\.?$/i.test(u.hostname)
  )
    throw Error("ADDRESS");
  return u.href;
}
export function site(value: string) {
  const url = new URL(link(value));
  if (
    url.href !== url.origin + "/" ||
    /\.(invalid|example)$/.test(url.hostname)
  )
    throw Error("ADDRESS");
  return url.href;
}
