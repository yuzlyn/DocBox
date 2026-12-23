// Run against the production renderer with an isolated profile and no external network.
import assert from 'node:assert/strict';
import {chromium} from 'playwright';
import {preview} from 'vite';
import {existsSync} from 'node:fs';
const desktop = existsSync('main.cjs');
const server = await preview({preview: {port: 0, host: '127.0.0.1'}});
const browser = await chromium.launch();
const p = await browser.newPage({
  locale: 'zh-TW',
  viewport: {width: 1050, height: 770},
  serviceWorkers: 'block',
});
p.setDefaultTimeout(8000);
const text = v => p.getByText(v, {exact: true}).first(),
  click = v => text(v).click();
const back = () =>
  p.getByRole('button', {name: '返回', exact: true}).first().click();
const entries = Array.from({length: 40}, (_, i) => ({
  bookSourceName: `Fixture ${i}`,
  bookSourceUrl: `https://books${String(i).padStart(2, '0')}.example/`,
  searchUrl: '/search?q={{key}}',
  ruleSearch: {bookList: 'a', name: 'text', bookUrl: 'href'},
  ruleContent: {content: 'main@html'},
  bookSourceType: i === 39 ? 2 : 0,
}));
const calls = [];
let retryRequests = 0;
try {
  if (desktop)
    await p.route('http://127.0.0.1:8765/api/**', async r => {
      const data =
        {
          health: {version: 'test', dataDir: 'D:', notesDir: 'E:'},
          settings: {homeTarget: 'LIBRARY'},
          profile: {},
          books: {books: [], folders: []},
          notes: [],
        }[new URL(r.request().url()).pathname.slice(5)] || {};
      await r.fulfill({
        headers: {'Access-Control-Allow-Origin': '*'},
        json: {ok: true, data},
      });
    });
  await p.route('**/api/book-sources', async r => {
    const {url, kind} = r.request().postDataJSON();
    const u = new URL(url);
    const idx = Number(u.hostname.slice(5, 7));
    const meta = {url, type: 'text/html'};
    let body = '';
    if (kind === 'subscription') body = JSON.stringify(entries);
    else if (kind === 'image') {
      meta.type = 'image/png';
      body = Buffer.from(
        'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=',
        'base64',
      );
    } else if (u.pathname === '/search') {
      calls.push(idx);
      if (idx === 1) meta.error = 'VERIFY 503';
      if (idx === 39)
        body =
          u.searchParams.get('q') === 'retry'
            ? '<a href="/retry">Retry comic</a>'
            : '<a href="/comic">Fixture comic</a>';
      if (idx === 38) body = '<a href="/text">Fixture novel</a>';
    } else if (u.pathname === '/retry' && ++retryRequests === 2) {
      meta.error = 'SERVICE';
    } else
      body =
        idx === 39
          ? '<main><img src="/page.png"></main>'
          : '<main>Offline text</main>';
    await r.fulfill({
      headers: {'X-DocBox-Result': encodeURIComponent(JSON.stringify(meta))},
      body,
    });
  });
  await p.goto(server.resolvedUrls.local[0] + '#/library');
  if (!desktop) await p.locator('.library-fab-dock button').click();
  await click('新增書源');
  await p
    .locator('textarea[aria-label="HTTPS / JSON"]')
    .fill('https://catalog.example/list.json');
  await click('匯入書源');
  await click('Fixture 0');
  await p.getByRole('switch').first().click();
  await p.getByRole('switch', {checked: false}).first().waitFor();
  await back();
  await click('Fixture 39');
  await click('優先搜尋');
  await p.getByRole('switch', {checked: true}).nth(1).waitFor();
  await click('更新訂閱');
  await click('更新訂閱 (40)');
  await text('Fixture 39').waitFor();
  await back();
  const search = p.locator(desktop ? '.search input' : '.library-search input');
  await search.waitFor();
  await p.reload();
  await search.fill('demo');
  await text('選擇書源 (32)').waitFor();
  assert.equal(calls.length, 0);
  await click('搜尋線上書源');
  await text('Fixture comic').waitFor();
  await p.locator('.src-online details summary').click();
  await text('Fixture 1 · 網站要求瀏覽器驗證 · HTTP 503').waitFor();
  assert.deepEqual(
    [...calls].sort((a, b) => a - b),
    [...Array.from({length: 31}, (_, i) => i + 1), 39],
  );
  await click('Fixture comic');
  await click('全部下載');
  await text('已完成').waitFor();
  await p.keyboard.press('Escape');
  await click('選擇書源 (32)');
  await click('清除選擇');
  await click('Fixture 38');
  await click('已完成');
  await text('選擇書源 (1)').waitFor();
  await click('搜尋線上書源');
  await click('Fixture novel');
  assert.deepEqual(calls.slice(32), [38]);
  await click('全部下載');
  await text('已完成').waitFor();
  await p.reload();
  await search.fill('');
  await text('Fixture comic').waitFor();
  await p.context().setOffline(true);
  await click('Fixture comic');
  await click('閱讀');
  await p.locator('.reader-stage img').waitFor();
  assert.equal(
    await p
      .locator('.reader-stage img')
      .evaluate(img => img.decode().then(() => img.naturalWidth)),
    1,
  );
  await p.goBack();
  await click('Fixture novel');
  await click('閱讀');
  await text('Offline text').waitFor();
  await p.context().setOffline(false);
  await p.goBack();
  await search.fill('retry');
  await click('搜尋線上書源');
  await click('Retry comic');
  await click('閱讀');
  await p.getByRole('button', {name: '再試一次'}).click();
  await p.locator('.reader-stage img').waitFor();
  assert.equal(retryRequests, 3);
  console.log('OK first chapter retries in the shared reader');
  console.log(
    'OK priority, disabled, subscription update, reload, 32-source cap, verification message, manual selection, offline comic and text',
  );
} finally {
  await browser.close();
  await server.close();
}
