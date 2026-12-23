import {test, expect, type Page} from '@playwright/test';

const long = '一本很長的書名'.repeat(22);
const books = ['山茶文具店', '春日短篇', long].map((title, i) => ({
  id: `b${i}`,
  title: i === 1 ? '' : title,
  displayName: title + (i === 1 ? '.mobi' : '.epub'),
  addedAt: Date.UTC(2026, 4, 12 + i),
}));
const rule = (i: number) => ({
  bookSourceName: `書站 ${i}`,
  bookSourceUrl: `https://books${i}.example/`,
  searchUrl: '/search?q={{key}}',
  ruleSearch: {bookList: 'a', name: 'text', bookUrl: 'href'},
  ruleContent: {content: 'main@html'},
});
async function library(page: Page) {
  let settings = {homeTarget: 'LIBRARY', noteLayout: 'LIST'};
  const exports: string[][] = [];
  await page.route('http://127.0.0.1:8765/api/**', route => {
    const req = route.request(),
      path = new URL(req.url()).pathname.slice(5);
    const headers = {
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Methods': 'GET,PATCH,POST,OPTIONS',
      'Access-Control-Allow-Headers': 'Content-Type',
    };
    if (req.method() === 'OPTIONS')
      return route.fulfill({headers, status: 204});
    if (path === 'books/cover') {
      const id = new URL(req.url()).searchParams.get('id');
      if (id === 'b0')
        return route.fulfill({
          headers,
          path: 'public/docbox.svg',
          contentType: 'image/svg+xml',
        });
      if (id === 'b1')
        return route.fulfill({
          headers,
          contentType: 'image/png',
          body: Buffer.from(
            'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAC0lEQVR4nGNgAAIAAAUAAXpeqz8AAAAASUVORK5CYII=',
            'base64',
          ),
        });
      return route.fulfill({headers, status: 404});
    }
    if (path === 'settings' && req.method() === 'PATCH')
      settings = {...settings, ...req.postDataJSON()};
    if (path === 'books/export') exports.push(req.postDataJSON().ids);
    const data =
      (
        {
          health: {notesDir: 'test'},
          notes: [],
          settings,
          books: {books, folders: []},
          'books/export': {path: 'test'},
        } as Record<string, unknown>
      )[path] || {};
    return route.fulfill({headers, json: {ok: true, data}});
  });
  await page.goto('/');
  await expect(page.locator('.book')).toHaveCount(3);
  return exports;
}
const button = (page: Page, name: string) =>
  page.getByRole('button', {name, exact: true});
test.use({locale: 'zh-TW', timezoneId: 'Asia/Taipei'});
for (const colorScheme of ['light', 'dark'] as const) {
  test(`搜尋以底色顯示鍵盤焦點，清除與目錄操作沒有外框 · ${colorScheme}`, async ({
    page,
  }) => {
    await page.emulateMedia({colorScheme, reducedMotion: 'reduce'});
    await library(page);
    const search = page.locator('.search');
    const before = await search.evaluate(
      el => getComputedStyle(el).backgroundColor,
    );
    await page.keyboard.press('Control+k');
    await expect(search.locator('input')).toBeFocused();
    await expect(search).not.toHaveCSS('background-color', before);
    for (const el of [
      search,
      search.locator('[data-slot=halo-input-shell] > div'),
      search.locator('input'),
      button(page, '新增目錄'),
    ]) {
      await expect(el).toHaveCSS('border-width', '0px');
      await expect(el).toHaveCSS('outline-style', 'none');
      await expect(el).toHaveCSS('box-shadow', 'none');
    }
    await search.locator('input').fill('山茶');
    await page.keyboard.press('Tab');
    await expect(search.locator('button')).toBeFocused();
    await expect(search.locator('button')).toHaveCSS('outline-style', 'none');
    await page.keyboard.press('Enter');
    await expect(search.locator('input')).toHaveValue('');
  });
}

test('書庫只呈現一次書名，可排序，搜尋後批次匯出只包含目前結果', async ({
  page,
}) => {
  const exports = await library(page);
  const first = page.locator('.bookEntry').first();
  await expect(first).toHaveText('山茶文具店EPUB2026/5/12');
  await expect(page.locator('.books')).not.toContainText(/\.epub|\.mobi/);
  await expect(button(page, '春日短篇')).toBeVisible();
  await button(page, '加入日期').click();
  await expect(first.locator('.bookName')).toHaveText(long);
  await button(page, '卡片檢視').click();
  await expect(page.locator('.bookGrid')).toBeVisible();
  await expect(page.locator('.bookEntry').last()).toHaveText('山茶文具店EPUB');
  await expect(page.locator('svg.jacket')).toHaveCount(2);
  await expect(button(page, '山茶文具店').locator('img.jacket')).toBeVisible();
  await button(page, '選取書籍').click();
  await button(page, '全選').click();
  await page.getByLabel('搜尋書籍或作者').fill('山茶');
  await expect(page.locator('.book[aria-pressed=true]')).toHaveCount(1);
  await button(page, '匯出').click();
  await expect.poll(() => exports).toEqual([['b0']]);
  await page.locator('.search input').fill('不存在');
  await expect(page.getByText('找不到符合的書籍')).toBeVisible();
});

test('書源匯入錯誤可修正，篩選與鍵盤返回不丟失，刪除可取消', async ({page}) => {
  await library(page);
  await button(page, '管理書源').click();
  await expect(page.getByText('尚未新增書源')).toBeVisible();
  await button(page, '新增書源').click();
  const entry = page.locator('textarea');
  await expect(entry).toBeFocused();
  await expect(button(page, '匯入書源')).toBeDisabled();
  await entry.fill('[]');
  await button(page, '匯入書源').click();
  await expect(page.getByText('不支援這份書源規則')).toBeVisible();
  await entry.fill(JSON.stringify([rule(0), rule(1)]));
  await entry.press('Enter');
  const filter = page.getByRole('searchbox');
  await filter.fill('書站 1');
  await expect(filter).toHaveCSS('outline-style', 'none');
  await expect(filter).toHaveCSS('border-width', '0px');
  await page.getByText('書站 1', {exact: true}).click();
  await expect(page.getByRole('switch', {name: '啟用'})).toBeChecked();
  await button(page, '刪除').click();
  await button(page, '取消').click();
  await expect(page.locator('main h1')).toHaveText('書站 1');
  await page.keyboard.press('Escape');
  await expect(filter).toHaveValue('書站 1');
  await filter.press('Escape');
  await expect(filter).toHaveValue('');
  await expect(page.locator('.src-row')).toHaveCount(2);
  await page.keyboard.press('Escape');
  await expect(page.locator('.bookList')).toBeVisible();
  await expect(button(page, '管理書源')).toBeFocused();
});
for (const [locale, width] of [
  ['zh-TW', 1360],
  ['fr-FR', 760],
  ['en-US', 1008],
  ['zh-CN', 840],
] as const) {
  test.describe(`${locale} ${width}`, () => {
    test.use({
      locale,
      viewport: {width, height: width > 1000 ? 800 : 540},
      reducedMotion: 'reduce',
      colorScheme: width < 900 ? 'dark' : 'light',
    });
    test('長書名、工具列與書源詳情在視窗內，減少動態時直接切換', async ({
      page,
    }) => {
      await library(page);
      const fits = async () => {
        expect(
          await page
            .locator('main')
            .evaluate(el => el.scrollWidth <= el.clientWidth),
        ).toBe(true);
      };
      await fits();
      await expect(page.locator('.library')).toHaveCSS(
        'animation-name',
        'none',
      );
      await expect(page.locator('.book').last()).toHaveAttribute('title', long);
      const y = await page
        .locator('.pageHeading button')
        .evaluateAll(buttons => buttons.map(b => b.getBoundingClientRect().y));
      expect(Math.max(...y) - Math.min(...y)).toBeLessThan(4);
      await page.locator('.secondaryImport').first().click();
      await page
        .locator('textarea')
        .fill(
          JSON.stringify({...rule(4), bookSourceName: 'Library'.repeat(14)}),
        );
      await page.locator('textarea').press('Enter');
      await page.locator('.src-row').first().click();
      await expect(page.locator('[data-mode=detail] fieldset')).toHaveCSS(
        'animation-name',
        'none',
      );
      await fits();
      await expect(page.locator('.search')).toBeHidden();
    });
  });
}

test('線上搜尋由使用者送出，閱讀進度、目錄與書庫結果保持一致', async ({
  page,
}) => {
  await library(page);
  const requests: string[] = [];
  await page.route('**/api/book-sources', async route => {
    const {url} = route.request().postDataJSON();
    const path = new URL(url).pathname;
    requests.push(path);
    const body: Record<string, string> = {
      '/search': '<a href="/book">旅記</a>',
      '/book': '<a href="/1">第一章</a><a href="/2">第二章</a>',
      '/1': '<main>山間的清晨 &amp; 霧</main>',
      '/2': '<main>海上的月光</main>',
    };
    await route.fulfill({
      headers: {
        'X-DocBox-Result': encodeURIComponent(
          JSON.stringify({url, type: 'text/html'}),
        ),
      },
      body: body[path],
    });
  });
  await button(page, '新增書源').click();
  const entry = page.locator('textarea');
  await entry.fill(
    JSON.stringify({
      ...rule(1),
      ruleToc: {chapterList: 'a', chapterName: 'text', chapterUrl: 'href'},
    }),
  );
  await entry.press('Enter');
  await page.getByText('書站 1', {exact: true}).waitFor();
  await page.keyboard.press('Escape');
  const search = page.getByLabel('搜尋書籍或作者');
  await search.fill('旅記');
  await button(page, '選擇書源 (1)').waitFor();
  expect(requests).toEqual([]);
  await search.press('Enter');
  await page.locator('.src-results .src-row').click();
  await expect(page.locator('.src-chapter')).toHaveCount(2);
  await expect(page.locator('dialog')).toHaveCSS('border-width', '0px');
  await expect(button(page, '第一章')).toHaveCSS('border-width', '0px');
  await expect(page.locator('.src-chapter [aria-current]')).toHaveCount(0);
  await button(page, '加入書庫').click();
  await button(page, '閱讀').click();
  await expect(page.locator('.reader .prose')).toHaveText('山間的清晨 & 霧');
  await expect(button(page, '上一章')).toBeDisabled();
  await button(page, '下一章').click();
  await expect(page.locator('.reader .prose')).toHaveText('海上的月光');
  await expect(button(page, '下一章')).toBeDisabled();
  await button(page, '返回書庫').click();
  await expect(page.locator('.bookName strong')).toHaveText('旅記');
  await expect(page.getByText('旅記', {exact: true})).toHaveCount(1);
  await button(page, '旅記').click();
  await expect(page.locator('.src-chapter [aria-current]')).toHaveText(
    '第二章',
  );
  await button(page, '閱讀').click();
  await expect(page.locator('.reader .prose')).toHaveText('海上的月光');
});

test('書庫首頁依資料夾收納 PDF，搜尋可跨系列，返回時保留原系列', async ({
  page,
}) => {
  await page.emulateMedia({reducedMotion: 'reduce'});
  await library(page);
  const folders = ['漫畫甲', '漫畫乙'].map((name, i) => ({
    name,
    id: `f${i}`,
    path: `D:/${name}`,
  }));
  const pdfs = folders.flatMap(f =>
    [10, 2].map(n => ({
      id: f.id + '-' + n,
      folderId: f.id,
      title: `第${n}卷`,
      displayName: `第${n}卷.PDF`,
      extension: 'PDF',
    })),
  );
  await page.route('**/api/books', r =>
    r.fulfill({
      headers: {'Access-Control-Allow-Origin': '*'},
      json: {ok: true, data: {books: [...books, ...pdfs], folders}},
    }),
  );
  const fixture = await page.context().newPage();
  await fixture.setContent(
    '<article style="break-after:page">A</article><article style="break-after:page">B</article>C',
  );
  const pdf = await fixture.pdf();
  await fixture.close();
  await page.route('**/api/books/pdf?*', r =>
    r.fulfill({
      headers: {'Access-Control-Allow-Origin': '*'},
      contentType: 'application/pdf',
      body: pdf,
    }),
  );
  await page.reload();
  await expect(page.locator('.seriesIcon')).toHaveCount(2);
  await expect(page.locator('.book')).toHaveCount(5);
  await button(page, '卡片檢視').click();
  await expect(button(page, '漫畫甲')).toContainText('2 本');
  await button(page, '漫畫甲').click();
  await expect(page.locator('.bookName strong')).toHaveText([
    '第2卷',
    '第10卷',
  ]);
  await button(page, '第2卷').click();
  await expect(page.locator('.pdf-page[data-page="1"] canvas')).toBeVisible();
  await page.keyboard.press('ArrowRight');
  await expect(page.locator('.pdf-progress output')).toHaveText('2 / 3');
  await button(page, '閱讀設定').click();
  await page.getByRole('switch', {name: '由右向左翻頁'}).click();
  await button(page, '閱讀設定').click();
  await page.keyboard.press('ArrowLeft');
  await expect(page.locator('.pdf-progress output')).toHaveText('3 / 3');
  await button(page, '返回書庫').click();
  await button(page, '第2卷').click();
  await expect(page.locator('.pdf-pages[dir=rtl] output')).toHaveText('3 / 3');
  await button(page, '返回書庫').click();
  await button(page, '第10卷').click();
  await expect(page.locator('.pdf-pages[dir=ltr] output')).toHaveText('1 / 3');
  await button(page, '返回書庫').click();
  await button(page, '第2卷').click();
  await button(page, '返回書庫').click();
  await expect(page.locator('.library h1')).toHaveText('漫畫甲');
  await expect(button(page, '第2卷')).toBeFocused();
  await button(page, '返回書庫').click();
  await page.locator('.search input').fill('第2卷');
  await expect(page.locator('.bookName small')).toHaveText([
    '漫畫甲',
    '漫畫乙',
  ]);
});
