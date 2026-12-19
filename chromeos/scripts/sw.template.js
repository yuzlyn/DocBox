/**
 * Service Worker。
 *
 * 設計原則：這是「離線優先」的 App，不是「有網路就比較好」的網站。
 * DocBox 的資料本來就全在本機（IndexedDB + 檔案），
 * 唯一需要網路的機會是第一次載入程式碼。所以快取要 aggressive 到
 * 「除了第一次，之後永遠不需要網路」。
 *
 * 三種策略，各有各的理由：
 *
 * 1. 導覽請求（`/`、`/index.html`）→ 網路優先、快取墊底。
 *    這裡**不能**用快取優先：index.html 是唯一會指向新版 JS 的檔案，
 *    用快取優先的話使用者永遠停在舊版，而且要清快取才救得回來。
 *
 * 2. `/assets/*` → 快取優先。
 *    Vite 產出的檔名帶內容雜湊（`index-a1b2c3.js`），
 *    內容一變檔名就變，所以「同一個網址永遠是同一份內容」是保證，
 *    可以直接快取優先，連驗證都不用。
 *
 * 3. 圖示、字型、MathJax → 先給快取、背景更新（stale-while-revalidate）。
 *    這些檔案大（tex-svg.js 2MB、字型 5MB）且很少變動，
 *    但換版本時又希望自動跟上，這個策略剛好兩者都顧。
 *
 * 刻意不快取：任何跨網域請求。DocBox 不該有任何外部請求——
 * 這點跟 Android 版一致（那邊連 WebView 都封鎖了非 appassets 網域），
 * 在 PWA 這邊只是沒有東西需要抓，所以快取規則自然不會命中。
 */

const VERSION = 'docbox-chromeos-244-editor2';

/** 每次改動快取策略或必要資源清單，就改這個版本號。 */
const SHELL_CACHE = `${VERSION}-shell`;
const ASSET_CACHE = `${VERSION}-assets`;
const STATIC_CACHE = `${VERSION}-static`;

/**
 * 安裝時就放進去的資源。
 *
 */
// 建置時由 `scripts/build-sw.mjs` 換成真正的檔案清單。
//
// 之所以不寫死：production 的檔名帶內容雜湊（`index-D-sMN2m1.js`），
// 每次建置都不同；寫死的話離線會全部 404，因為 SW 去快取一個
// 已經不存在的檔名。dev 環境由 `main.tsx` 擋掉不註冊，所以這份清單
// 只對建置產物有意義。
const PRECACHE_MANIFEST = __PRECACHE_MANIFEST__;

/**
 * 放進哪個快取，必須跟 fetch 時「去哪個快取找」完全一致。
 *
 * 這裡踩過一次坑：安裝時全部塞進 shell，fetch 卻去 assets/static 找，
 * 結果線上一切正常、離線冷啟動一片空白——因為安裝看起來成功了
 * （shell 有 34 筆），但那個快取根本沒有被讀到。
 *
 * 所以清單按「會被哪條規則服務」分組，而不是按「重要程度」分。
 */
const SHELL_FILES = ['/', '/index.html', '/manifest.webmanifest', '/icons/icon.svg'];
const ASSET_FILES = PRECACHE_MANIFEST.filter((u) => u.startsWith('/assets/'));
const STATIC_FILES = PRECACHE_MANIFEST.filter((u) => !u.startsWith('/assets/'));

self.addEventListener('install', (event) => {
  event.waitUntil(
    (async () => {
      // 逐一加入而不是 addAll：addAll 只要有一個失敗就整批失敗，
      // 離線時重啟 SW 會連帶讓舊快取一起卡住。
      const fill = async (cacheName, files) => {
        const cache = await caches.open(cacheName);
        await Promise.all(
          files.map(async (url) => {
            try {
              await cache.add(new Request(url, { cache: 'reload' }));
            } catch {
              // 單一資源失敗不該讓整個安裝失敗。
            }
          }),
        );
      };
      await Promise.all([
        fill(SHELL_CACHE, SHELL_FILES),
        fill(ASSET_CACHE, ASSET_FILES),
        fill(STATIC_CACHE, STATIC_FILES),
      ]);
      // 新版直接接手，不等所有分頁關閉。
      // 代價是「開著的分頁會突然換成新程式碼」，
      // 但 DocBox 的狀態都在 IndexedDB，換程式碼不會丟資料。
      await self.skipWaiting();
    })(),
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    (async () => {
      const names = await caches.keys();
      await Promise.all(
        names
          .filter((name) => name.startsWith("docbox-") && !name.startsWith(VERSION))
          .map((name) => caches.delete(name)),
      );
      await self.clients.claim();
    })(),
  );
});

/** 先給快取、背景抓新的。回傳前把新版本寫回去，下一次就吃到新的。 */
async function staleWhileRevalidate(request, cacheName) {
  const cache = await caches.open(cacheName);
  const cached = await cache.match(request);

  const network = fetch(request)
    .then((response) => {
      // 只快取成功且非 opaque 的回應。
      // opaque（no-cors 的跨網域結果）看起來都像 200，存進去會毒化快取。
      if (response.ok && response.type !== 'opaque') {
        cache.put(request, response.clone());
      }
      return response;
    })
    .catch(() => null);

  if (cached) return cached;
  const fresh = await network;
  if (fresh) return fresh;
  throw new Error('offline and not cached');
}

/** 快取優先，只有真的沒有才走網路。 */
async function cacheFirst(request, cacheName) {
  const cache = await caches.open(cacheName);
  const cached = await cache.match(request);
  if (cached) return cached;
  const response = await fetch(request);
  if (response.ok) cache.put(request, response.clone());
  return response;
}

/** 網路優先，失敗就退回快取；再失敗就給導覽用的 index.html。 */
async function networkFirst(request, cacheName, fallbackUrl) {
  const cache = await caches.open(cacheName);
  try {
    const response = await fetch(request);
    if (response.ok) cache.put(request, response.clone());
    return response;
  } catch {
    const cached = await cache.match(request);
    if (cached) return cached;
    if (fallbackUrl) {
      // 離線時任何路徑都回同一個 index.html：
      // 這是 hash 路由的好處——伺服器端不需要知道有幾條路由。
      const shell = await caches.open(SHELL_CACHE);
      const index = await shell.match(fallbackUrl);
      if (index) return index;
    }
    return new Response(
      '<!doctype html><meta charset="utf-8"><title>離線</title>' +
        '<body style="font-family:system-ui;padding:24px">' +
        '<h1>目前離線</h1><p>請連上網路後重新整理。</p>',
      { status: 503, headers: { 'Content-Type': 'text/html; charset=utf-8' } },
    );
  }
}

self.addEventListener('fetch', (event) => {
  const { request } = event;
  if (request.method !== 'GET') return;

  const url = new URL(request.url);
  // 跨網域一律不攔，交給瀏覽器。
  if (url.origin !== self.location.origin) return;

  // 導覽：網路優先，離線時回 index.html。
  if (request.mode === 'navigate') {
    event.respondWith(networkFirst(request, SHELL_CACHE, '/index.html'));
    return;
  }

  // 帶雜湊的打包產物：內容定址，可以放心快取優先。
  if (url.pathname.startsWith('/dictionaries/')) {
    event.respondWith(cacheFirst(request, STATIC_CACHE));
    return;
  }
  if (url.pathname.startsWith('/assets/')) {
    event.respondWith(cacheFirst(request, ASSET_CACHE));
    return;
  }

  // 大檔與靜態資源：先給快取、背景更新。
  if (
    url.pathname.startsWith('/icons/') ||
    url.pathname.startsWith('/fonts/') ||
    url.pathname === '/tex-svg.js' ||
    url.pathname === '/manifest.webmanifest'
  ) {
    event.respondWith(staleWhileRevalidate(request, STATIC_CACHE));
    return;
  }

  // 其餘同源資源：網路優先，失敗回快取。
  event.respondWith(networkFirst(request, STATIC_CACHE));
});

/**
 * 讓頁面可以主動問「現在有沒有新版」。
 *
 * `skipWaiting` 已經讓新版自己接手，這則訊息是給
 * 「使用者手動按『檢查更新』」那條路徑用的。
 */
self.addEventListener('message', (event) => {
  if (event.data === 'skip-waiting') self.skipWaiting();
  if (event.data === 'version') {
    event.source?.postMessage({ type: 'version', version: VERSION });
  }
});
