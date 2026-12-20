// Electron 與本機 PWA 共用。所有連線固定使用已核對的位址，重新導向逐次檢查。
const https = require("node:https");
const dns = require("node:dns/promises");
const { BlockList, isIP } = require("node:net");
const { randomUUID } = require("node:crypto");
const blocked = new BlockList();
for (const [ip, bits] of [
  ["0.0.0.0", 8],
  ["10.0.0.0", 8],
  ["100.64.0.0", 10],
  ["127.0.0.0", 8],
  ["169.254.0.0", 16],
  ["172.16.0.0", 12],
  ["192.0.0.0", 24],
  ["192.168.0.0", 16],
  ["224.0.0.0", 3],
])
  blocked.addSubnet(ip, bits);
const public6 = new BlockList();
public6.addSubnet("2000::", 3, "ipv6");
function allowed(ip) {
  return isIP(ip) === 4
    ? !blocked.check(ip)
    : isIP(ip) === 6 &&
        public6.check(ip, "ipv6") &&
        !/^2002:|^2001:0*:/i.test(ip);
}
function address(raw, base) {
  const u = new URL(raw, base);
  const host = u.hostname.replace(/^\[|\]$/g, "");
  if (
    u.protocol !== "https:" ||
    u.username ||
    u.password ||
    u.href.length > 8192 ||
    /(^|\.)(localhost|local|invalid)\.?$/i.test(host) ||
    (isIP(host) && !allowed(host))
  )
    throw Error("ADDRESS");
  return u;
}
async function send(url, body, headers, limit, signal) {
  const host = url.hostname.replace(/^\[|\]$/g, "");
  const ip = (await dns.lookup(host, { all: true })).find((v) =>
    allowed(v.address),
  );
  if (!ip) throw Error("ADDRESS");
  const response = await new Promise((ok, fail) => {
    const req = https.request(
      url,
      {
        agent: false,
        autoSelectFamily: false,
        lookup: (_, __, cb) => cb(null, ip.address, ip.family),
        signal,
        method: body == null ? "GET" : "POST",
        headers: {
          "User-Agent": "DocBox/2.4.5 (https://github.com/yuzlyn/DocBox)",
          ...(body == null
            ? {}
            : { "Content-Type": "application/x-www-form-urlencoded" }),
          ...headers,
        },
      },
      ok,
    );
    req.once("error", fail);
    req.end(body ?? undefined);
  });
  let count = 0;
  const chunks = [];
  for await (const chunk of response) {
    count += chunk.length;
    if (count > limit) throw Error("LIMIT");
    chunks.push(chunk);
  }
  const bytes = Buffer.concat(chunks),
    status = response.statusCode;
  if (
    response.headers["cf-mitigated"] === "challenge" ||
    /<title[^>]*>\s*(checking your browser|verifying your browser|just a moment\.\.\.)/i.test(
      bytes.subarray(0, 8192).toString(),
    )
  )
    throw Error("VERIFY " + status);
  return { bytes, status, headers: response.headers };
}
const sessions = new Map();
setInterval(() => {
  for (const [key, session] of sessions)
    if (session.expires <= Date.now() || !active(session)) sessions.delete(key);
}, 60000).unref();
function updateCookies(session, url, lines = []) {
  for (const line of lines) {
    const [pair, ...opts] = line.split(/;\s*/);
    const eq = pair.indexOf("=");
    if (eq < 1) continue;
    const name = pair.slice(0, eq),
      value = pair.slice(eq + 1);
    const attrs = Object.fromEntries(
      opts.map((v) => {
        const i = v.indexOf("=");
        return i < 0
          ? [v.toLowerCase(), ""]
          : [v.slice(0, i).toLowerCase(), v.slice(i + 1)];
      }),
    );
    const path = attrs.path?.startsWith("/")
      ? attrs.path
      : url.pathname.slice(0, url.pathname.lastIndexOf("/")) || "/";
    const until =
      attrs["max-age"] !== undefined
        ? Date.now() + Number(attrs["max-age"]) * 1000
        : Date.parse(attrs.expires) || Infinity;
    const key = name + " " + path;
    session.cookies.delete(key);
    if (value && until > Date.now() && session.cookies.size < 64)
      session.cookies.set(key, { pair, path, name, until });
  }
}
function active(session) {
  return (
    !!session &&
    (session.basic ||
      [...session.cookies.values()].some(
        (c) => c.name === session.required && c.until > Date.now(),
      ))
  );
}
async function sourceRequest(input) {
  const { operation, token, kind } = input;
  const session = sessions.get(token);
  if (operation === "logout") {
    sessions.delete(token);
    return {};
  }
  let url = address(input.url);
  let body = input.body;
  let authorized = !!session && url.origin === session.origin;
  if (token && !active(session)) throw Error("AUTH");
  const signal = AbortSignal.timeout(kind === "file" ? 300000 : 25000);
  if (operation === "login") {
    const { auth, account, password } = input;
    const origin = url.origin;
    const next = { origin, cookies: new Map(), required: auth.sessionCookie };
    if (auth.type === "basic") {
      if (account.includes(":")) throw Error("AUTH");
      next.basic =
        "Basic " + Buffer.from(`${account}:${password}`).toString("base64");
    } else if (auth.type === "form") {
      url = address(auth.path, url);
      if (url.origin !== origin || !auth.path.startsWith("/"))
        throw Error("ADDRESS");
      const fields = new URLSearchParams();
      for (const [key, value] of Object.entries(auth.fields || {}))
        fields.set(key, value === "{{origin}}" ? origin + "/" : value);
      fields.set(auth.usernameField, account);
      fields.set(auth.passwordField, password);
      body = fields.toString();
    } else throw Error("AUTH");
    const response = await send(
      url,
      body,
      next.basic ? { Authorization: next.basic } : {},
      1024 * 1024,
      signal,
    );
    updateCookies(next, url, response.headers["set-cookie"]);
    if (response.status >= 500) throw Error("HTTP " + response.status);
    if (
      response.status >= 400 ||
      (next.basic && response.status >= 300) ||
      !active(next)
    )
      throw Error("AUTH");
    for (const [key, item] of sessions)
      if (item.expires < Date.now() || !active(item)) sessions.delete(key);
    if (sessions.size >= 256) throw Error("LIMIT");
    const id = randomUUID();
    next.expires = Date.now() + 86400000;
    sessions.set(id, next);
    return { token: id };
  }
  if (operation !== "read") throw Error("RULE");
  const limit = { image: 16, file: 256, subscription: 32, page: 3 }[kind];
  if (!Number.isInteger(limit)) throw Error("RULE");
  let refreshed = false;
  for (let i = 0; i < 5; i++) {
    const headers = {};
    if (authorized) {
      if (
        !active(session) ||
        !sessions.has(token) ||
        session.expires < Date.now()
      ) {
        sessions.delete(token);
        throw Error("AUTH");
      }
      if (session.basic) headers.Authorization = session.basic;
      const cookie = [...session.cookies.values()]
        .filter(
          (c) =>
            c.until > Date.now() &&
            (url.pathname === c.path ||
              url.pathname.startsWith(
                c.path.endsWith("/") ? c.path : c.path + "/",
              )),
        )
        .sort((a, b) => b.path.length - a.path.length)
        .map((c) => c.pair)
        .join("; ");
      if (cookie) headers.Cookie = cookie;
    }
    const result = await send(url, body, headers, limit * 1024 * 1024, signal);
    const { status, bytes } = result;
    if (authorized) {
      updateCookies(session, url, result.headers["set-cookie"]);
      if (status === 401 || !active(session)) {
        sessions.delete(token);
        throw Error("AUTH");
      }
    }
    if ([301, 302, 303, 307, 308].includes(status) && result.headers.location) {
      url = address(result.headers.location, url);
      body = undefined;
      authorized = authorized && url.origin === session.origin;
      continue;
    }
    if (status < 200 || status >= 300) throw Error("HTTP " + status);
    const type = result.headers["content-type"] || "";
    if (kind === "file" && /html|json/i.test(type)) {
      const link = bytes
        .subarray(0, 65536)
        .toString()
        .match(
          /<meta\b(?=[^>]*http-equiv\s*=\s*["']?refresh)[^>]*content\s*=\s*["']\s*0\s*;\s*url\s*=\s*["']?([^"'<>]+)/i,
        )?.[1];
      if (refreshed || !link) throw Error("FILE");
      const dest = address(link.replaceAll("&amp;", "&"), url);
      if (dest.origin !== url.origin) throw Error("FILE");
      url = dest;
      refreshed = true;
      body = undefined;
      continue;
    }
    return { url: url.href, type, bytes };
  }
  throw Error("REDIRECT");
}
async function execute(input) {
  try {
    return await sourceRequest(input);
  } catch (e) {
    return {
      error:
        /^(AUTH|ADDRESS|LIMIT|RULE|REDIRECT|FILE|(HTTP|VERIFY) \d{3})$/.test(
          e.message,
        )
          ? e.message
          : e.code === "ABORT_ERR"
            ? "TIMEOUT"
            : e.code === "ENOTFOUND"
              ? "DNS"
              : /CERT|SSL|TLS/.test(e.code)
                ? "TLS"
                : "NETWORK",
    };
  }
}
module.exports = { execute, address, allowed };
