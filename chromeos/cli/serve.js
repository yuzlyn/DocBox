/**
 * 靜態檔案伺服器（CLI 內建版，沒有第三方依賴）。
 *
 * 這支是給 `docbox web` 用的，要能處理「自動選埠」「port 0」「TLS」
 * 與 SPA fallback，並且可以被程式關掉。獨立成模組而不是塞進 cli.js，
 * 是為了讓它可以被測試。
 *
 * 三個必須正確的細節（每一條都對應一次踩過的坑）：
 *
 * 1. **`/sw.js` 回 HTML 會讓 Service Worker 註冊失敗**
 *    （`unsupported MIME type 'text/html'`）。所以 SPA fallback 只套用在
 *    「沒有副檔名」的路徑上，`/assets/*`、`/sw.js` 找不到就是 404。
 * 2. **`.webmanifest` 必須是 `application/manifest+json`**，
 *    否則 Chrome 不把它當 manifest，安裝提示就不會出現。
 * 3. **`index.html` 與 `sw.js` 絕對不能快取**。用快取優先的話，
 *    使用者永遠停在舊版，而且沒有辦法靠「重新整理」救回來。
 */
import sources from './source-network.cjs';
import {createReadStream} from 'node:fs';
import {stat, readFile} from 'node:fs/promises';
import {createServer as createHttpServer} from 'node:http';
import {createServer as createHttpsServer} from 'node:https';
import {extname, join, normalize, resolve, sep} from 'node:path';

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2',
  '.woff': 'font/woff',
  '.ttf': 'font/ttf',
  '.otf': 'font/otf',
  '.txt': 'text/plain; charset=utf-8',
  '.map': 'application/json; charset=utf-8',
  '.wasm': 'application/wasm',
};

const NO_STORE = new Set([
  '/',
  '/index.html',
  '/sw.js',
  '/manifest.webmanifest',
]);

function cacheControl(pathname) {
  if (NO_STORE.has(pathname)) return 'no-cache, no-store, must-revalidate';
  // `/assets/*` 是內容雜湊檔名，可以永久快取；其餘給一小時。
  if (pathname.startsWith('/assets/'))
    return 'public, max-age=31536000, immutable';
  return 'public, max-age=3600';
}

function sendHead(res, status, type, extra = {}) {
  res.writeHead(status, {
    'Content-Type': type,
    'X-Content-Type-Options': 'nosniff',
    ...extra,
  });
  res.end();
}

/**
 * 建一個伺服器。回傳 `{ server, port, url }`。
 *
 * `root` 是網站根目錄（通常是 `dist/`）；`host` 綁定位址；
 * `port` 給 0 就讓作業系統挑一個空閒埠（`dsh web` 的 `--port 0` 也是這樣）。
 */
export async function startServer({
  root,
  host = '127.0.0.1',
  port = 0,
  tls,
} = {}) {
  const ROOT = resolve(root);
  const indexPath = join(ROOT, 'index.html');

  // 開機前先確認 index.html 在，否則整支 CLI 會在啟動後才爆，
  // 使用者會以為「伺服器跑了但頁面是白的」。
  try {
    await stat(indexPath);
  } catch {
    throw new Error(
      `找不到 ${indexPath}。請先執行 \`docbox build\`，或確認 --root 指向正確的目錄。`,
    );
  }

  const handler = async (req, res) => {
    try {
      const url = new URL(
        req.url ?? '/',
        `http://${req.headers.host ?? 'localhost'}`,
      );
      let pathname;
      try {
        pathname = decodeURIComponent(url.pathname);
      } catch {
        // 壞掉的 %XX 不要讓整個請求 500。
        sendHead(res, 400, 'text/plain; charset=utf-8');
        return;
      }

      if (pathname === '/api/book-sources') {
        const local = ['localhost', '127.0.0.1', '::1'].includes(host);
        const expected = `${tls ? 'https' : 'http'}://${host === '::1' ? '[::1]' : host}:${server.address().port}`;
        if (
          !local ||
          req.method !== 'POST' ||
          req.headers.origin !== expected ||
          req.headers.host !== new URL(expected).host ||
          req.headers['content-type'] !== 'application/json'
        ) {
          return sendHead(res, 403, 'text/plain');
        }
        const chunks = [];
        let count = 0;
        for await (const chunk of req) {
          if ((count += chunk.length) > 65536)
            return sendHead(res, 413, 'text/plain');
          chunks.push(chunk);
        }
        let input;
        try {
          input = JSON.parse(Buffer.concat(chunks).toString());
        } catch {
          return sendHead(res, 400, 'text/plain');
        }
        const {bytes, ...meta} = await sources.execute(input);
        res.writeHead(200, {
          'Content-Type': 'application/octet-stream',
          'Cache-Control': 'no-store',
          'X-Content-Type-Options': 'nosniff',
          'X-DocBox-Result': encodeURIComponent(JSON.stringify(meta)),
        });
        res.end(bytes);
        return;
      }

      // 目錄穿越：normalize 之後必須還在 ROOT 底下。
      const rel = normalize(pathname).replace(/^([/\\])+/, '');
      const filePath = join(ROOT, rel);
      if (filePath !== ROOT && !filePath.startsWith(ROOT + sep)) {
        sendHead(res, 403, 'text/plain; charset=utf-8');
        return;
      }

      let info = null;
      try {
        const s = await stat(filePath);
        if (s.isFile()) info = s;
      } catch {
        info = null;
      }

      // 目錄 → 找 index.html
      if (info === null) {
        try {
          const s = await stat(join(filePath, 'index.html'));
          if (s.isFile()) {
            info = s;
            return streamFile(
              res,
              join(filePath, 'index.html'),
              pathname === '/' ? '/' : pathname,
              s.size,
            );
          }
        } catch {
          /* 不是目錄 */
        }
      }

      if (info) {
        streamFile(res, filePath, pathname, info.size);
        return;
      }

      // SPA fallback：只給「看起來像路由」的路徑。
      // 有副檔名的一律 404——那才是真的找不到檔案。
      if (extname(pathname) === '') {
        const html = await readFile(indexPath);
        res.writeHead(200, {
          'Content-Type': 'text/html; charset=utf-8',
          'Content-Length': String(html.length),
          'Cache-Control': cacheControl('/index.html'),
          'X-Content-Type-Options': 'nosniff',
        });
        res.end(req.method === 'HEAD' ? undefined : html);
        return;
      }

      sendHead(res, 404, 'text/plain; charset=utf-8');
    } catch (error) {
      console.error('[docbox] 請求處理失敗:', error?.message ?? error);
      if (!res.headersSent) sendHead(res, 500, 'text/plain; charset=utf-8');
    }
  };

  function streamFile(res, filePath, pathname, size) {
    const type =
      MIME[extname(filePath).toLowerCase()] ?? 'application/octet-stream';
    res.writeHead(200, {
      'Content-Type': type,
      'Content-Length': String(size),
      'Cache-Control': cacheControl(pathname),
      'X-Content-Type-Options': 'nosniff',
      ...(pathname.startsWith('/fonts/') || pathname.startsWith('/icons/')
        ? {'Access-Control-Allow-Origin': '*'}
        : {}),
    });
    createReadStream(filePath).pipe(res);
  }

  const server = tls
    ? createHttpsServer({cert: tls.cert, key: tls.key}, handler)
    : createHttpServer(handler);

  await new Promise((resolveListen, rejectListen) => {
    server.once('error', rejectListen);
    server.listen(port, host, () => {
      server.removeListener('error', rejectListen);
      resolveListen();
    });
  });

  const actualPort = server.address().port;
  const scheme = tls ? 'https' : 'http';
  // IPv6 字面量要加方括號，否則 URL 會解析錯。
  const hostForUrl = host.includes(':') ? `[${host}]` : host;
  return {
    server,
    port: actualPort,
    url: `${scheme}://${hostForUrl}:${actualPort}/`,
  };
}
