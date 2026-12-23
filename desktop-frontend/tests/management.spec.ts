import {test, expect, type Page} from '@playwright/test';

test.use({
  locale: 'zh-TW',
  reducedMotion: 'reduce',
  viewport: {width: 760, height: 540},
});
const button = (page: Page, name: string) =>
  page.getByRole('button', {name, exact: true});
async function setup(page: Page) {
  const settings: Record<string, unknown> = {homeTarget: 'NOTES'};
  let dictionaries = [
    {id: 'built', name: '', kind: 'EN_ZH', builtin: true, entryCount: 1700},
    {
      id: 'extra',
      kind: 'FR_ZH',
      name: '詞庫'.repeat(60),
      builtin: false,
      entryCount: 2100,
    },
  ];
  const calls: {path: string; body: unknown}[] = [];
  await page.route('http://127.0.0.1:8765/api/**', r => {
    const request = r.request(),
      path = new URL(request.url()).pathname.slice(5);
    const headers = {
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Headers': 'Content-Type',
      'Access-Control-Allow-Methods': 'GET,PATCH,POST,DELETE,OPTIONS',
    };
    if (request.method() === 'OPTIONS')
      return r.fulfill({status: 204, headers});
    if (request.method() !== 'GET')
      calls.push({path, body: request.postDataJSON()});
    if (request.method() === 'PATCH')
      Object.assign(settings, request.postDataJSON());
    if (request.method() === 'DELETE' && path === 'dictionaries/item')
      dictionaries = dictionaries.slice(0, 1);
    const routes: Record<string, unknown> = {
      health: {notesDir: 'test', dataDir: 'test'},
      notes: [],
      settings,
      profile: {},
      books: {
        books: [],
        folders: [{name: '小說', id: 'f1', path: 'D:/Books/小說'}],
      },
      fonts: {fonts: [{fileName: 'moon.ttf', displayName: '月光'}]},
      backgrounds: {files: ['file:///C:/demo/paper.jpg']},
      dictionaries,
      'dictionaries/lookup': {query: 'lune', hits: [], suggestions: ['Lune']},
    };
    return r.fulfill({headers, json: {ok: true, data: routes[path] ?? {}}});
  });
  await page.goto('/');
  await button(page, '設定').click();
  return {settings, calls};
}
for (const colorScheme of ['light', 'dark'] as const) {
  test(`設定、書源與詞典共用無外框的分組，返回保留捲動及焦點 · ${colorScheme}`, async ({
    page,
  }) => {
    await page.emulateMedia({colorScheme});
    await setup(page);
    const main = page.locator('main');
    const measure = async () => {
      await expect(page.locator('.managementRows').first()).toBeVisible();
      return main.evaluate(el => {
        const list = el.querySelector('.managementRows')!;
        const row = list.firstElementChild!;
        return [
          el.scrollWidth - el.clientWidth,
          getComputedStyle(el).backgroundColor,
          getComputedStyle(row).backgroundColor,
          getComputedStyle(row).borderWidth,
          getComputedStyle(list).borderWidth,
          list.getBoundingClientRect().width,
          getComputedStyle(list).rowGap,
          getComputedStyle(row).paddingInline,
        ];
      });
    };
    const style = await measure();
    expect(style[0]).toBe(0);
    expect(style[1]).not.toBe(style[2]);
    expect(style.slice(3, 5)).toEqual(['0px', '0px']);
    for (const id of [
      'palette',
      'theme',
      'fonts',
      'backgrounds',
      'writing',
      'caret',
      'reader',
      'export',
      'packs',
      'folders',
      'home',
      'language',
      'stats',
      'support',
      'about',
      'sources',
    ]) {
      const link = page.locator(`[data-route=${id}]`);
      await link.evaluate(el => el.scrollIntoView({block: 'center'}));
      const position = await main.evaluate(el => el.scrollTop);
      await link.click();
      await expect(main.locator('h1')).toHaveCount(1);
      await expect(
        page.locator('dialog,[role=combobox],[role=listbox]'),
      ).toHaveCount(0);
      expect(await main.evaluate(el => el.scrollWidth - el.clientWidth)).toBe(
        0,
      );
      if (id === 'support') {
        for (const [method, label] of [
          ['wechat', '微信支付'],
          ['alipay', '支付寶'],
        ]) {
          const card = button(page, label);
          await expect(card).toHaveCSS('border-width', '0px');
          await expect(card.locator('img')).toHaveJSProperty('complete', true);
          const img = await card
            .locator('img')
            .evaluate(el => (el as HTMLImageElement).currentSrc);
          expect(new URL(img).pathname).toContain('/support/' + method);
          await card.click();
          await expect(main.locator('h1')).toHaveText(label);
          await expect(page.locator('dialog')).toHaveCount(0);
          const large = page.getByAltText(label);
          await expect(large).toHaveJSProperty('currentSrc', img);
          await expect
            .poll(() =>
              large.evaluate(el => (el as HTMLImageElement).naturalWidth),
            )
            .toBeGreaterThan(1000);
          await expect(large).toBeInViewport({ratio: 1});
          if (method === 'wechat') await page.keyboard.press('Escape');
          else await large.click();
          await expect(card).toBeFocused();
        }
      }
      if (id === 'sources') {
        await button(page, '新增書源').click();
        await page.locator('textarea').fill(
          JSON.stringify(
            Array.from({length: 28}, (_, i) => ({
              bookSourceName: `來源 ${i}`,
              bookSourceUrl: `https://s${i}.example/`,
              searchUrl: '/search?q={{key}}',
              ruleSearch: {bookList: 'a', name: 'text', bookUrl: 'href'},
              ruleContent: {content: 'main@html'},
            })),
          ),
        );
        await page.locator('textarea').press('Enter');
        await expect(page.locator('.src-row')).toHaveCount(28);
        expect(await measure()).toEqual(style);
        const last = page.locator('.src-row').last();
        await last.click();
        await expect(main.locator('h1')).not.toHaveText('管理書源');
        await page.keyboard.press('Alt+ArrowLeft');
        await expect(last).toBeFocused();
        await expect(last).toBeInViewport();
      }
      await page.keyboard.press('Escape');
      await expect(link).toBeFocused();
      expect(await main.evaluate(el => el.scrollTop)).toBe(position);
    }
    await button(page, '詞典').click();
    await expect(page.locator('.assetRow')).toHaveCount(2);
    expect(await measure()).toEqual(style);
    await page.keyboard.press('Control+k');
    await expect(page.getByRole('searchbox')).toBeFocused();
    await expect(page.getByRole('searchbox')).toHaveCSS(
      'outline-style',
      'none',
    );
  });
}

test('詞典查詢、匯入與移除在同頁操作，方向、取消與確認分開測試', async ({
  page,
}) => {
  const {calls} = await setup(page);
  await button(page, '詞典').click();
  await page.getByRole('radio', {name: '法漢'}).check();
  const field = page.getByRole('searchbox');
  await field.fill('lune');
  await field.press('Enter');
  await expect(page.locator('.lookupResult')).toContainText('Lune');
  expect(calls.at(-1)).toEqual({
    path: 'dictionaries/lookup',
    body: {kind: 'fr-zh', term: 'lune'},
  });
  await button(page, '匯入詞庫').click();
  await page.locator('.fileEntry input').fill('demo.ifo|demo.dict');
  await page.locator('.fileEntry input').press('Enter');
  await expect
    .poll(() => calls.at(-1))
    .toEqual({
      path: 'dictionaries/import',
      body: {kind: 'fr-zh', paths: ['demo.ifo', 'demo.dict']},
    });
  const remove = page.locator('.assetRow button.icon');
  await remove.click();
  await expect(page.locator('dialog')).toHaveCount(0);
  await page.keyboard.press('Escape');
  await expect(remove).toBeFocused();
  await remove.click();
  await button(page, '刪除').click();
  await expect(page.locator('.assetRow')).toHaveCount(1);
  await expect(page.locator('.assetRow')).toContainText('1,700');
});

test('字體、背景與閱讀數值的選取及巢狀返回', async ({page}) => {
  const {settings} = await setup(page);
  await button(page, '字體庫').click();
  await button(page, '閱讀字體').click();
  await page.getByRole('radio', {name: '月光'}).click();
  await expect(page.getByRole('radio', {name: '月光'})).toBeChecked();
  await expect.poll(() => settings.readerFont).toBe('moon.ttf');
  await button(page, '返回').click();
  await expect(button(page, '閱讀字體')).toBeFocused();
  await expect(button(page, '閱讀字體')).toContainText('月光');
  await page.keyboard.press('Escape');
  await expect(button(page, '字體庫')).toBeFocused();
  await button(page, '筆記背景').click();
  await page.getByRole('radio', {name: 'paper.jpg'}).click();
  await expect(page.getByRole('radio', {name: 'paper.jpg'})).toBeChecked();
  await expect.poll(() => settings.noteBackground).toBe('C:\\demo\\paper.jpg');
  await button(page, '移除 paper.jpg').click();
  await page.keyboard.press('Escape');
  await expect(button(page, '移除 paper.jpg')).toBeFocused();
  await page.keyboard.press('Escape');
  await button(page, '閱讀設定').click();
  const scale = page.getByRole('slider', {name: '閱讀字級'});
  await scale.press('ArrowRight');
  await expect.poll(() => settings.readerTextScale).toBe(105);
  await page.getByRole('slider', {name: '行距'}).press('Home');
  await expect.poll(() => settings.readerLineHeightTenths).toBe(13);
  const comics = page.getByRole('region', {name: 'PDF 漫畫'});
  await comics.getByRole('slider', {name: '頁邊留白'}).press('Home');
  await expect.poll(() => settings.pdfMargin).toBe(0);
  await comics.getByRole('switch', {name: '由右向左翻頁'}).click();
  await expect.poll(() => settings.pdfRightToLeft).toBe(true);
  await page
    .getByRole('region', {name: '電子書'})
    .getByRole('slider', {name: '頁邊留白'})
    .press('End');
  await expect.poll(() => settings.readerMargin).toBe(40);
  await button(page, '設定').click();
  await expect(button(page, '閱讀設定')).toContainText('105%');
});

test('連續調整先顯示最新選項，早先寫入失敗只還原該筆', async ({page}) => {
  const {settings} = await setup(page);
  let release!: () => void;
  const wait = new Promise<void>(resolve => {
    release = resolve;
  });
  let failed = false;
  await page.route('**/api/settings', async r => {
    if (r.request().method() !== 'PATCH' || failed) return r.fallback();
    failed = true;
    await wait;
    await r.fulfill({
      status: 500,
      headers: {'Access-Control-Allow-Origin': '*'},
      json: {ok: false, error: {message: '寫入失敗'}},
    });
  });
  await button(page, '閱讀設定').click();
  const size = page.getByRole('slider', {name: '閱讀字級'});
  const spacing = page.getByRole('slider', {name: '行距'});
  await size.press('ArrowRight');
  await spacing.press('End');
  await expect(size).toHaveAttribute('aria-valuetext', '105%');
  await expect(spacing).toHaveAttribute('aria-valuetext', '2.1');
  expect(settings.readerLineHeightTenths).toBeUndefined();
  release();
  await expect(page.getByText('寫入失敗')).toBeVisible();
  await expect(size).toHaveAttribute('aria-valuetext', '100%');
  await expect.poll(() => settings.readerLineHeightTenths).toBe(21);
  await expect(spacing).toHaveAttribute('aria-valuetext', '2.1');
});

test('資料夾管理區分筆記與書籍，移除前可取消', async ({page}) => {
  const {calls} = await setup(page);
  await button(page, '管理資料夾').click();
  await button(page, '重新掃描筆記目錄').click();
  await expect.poll(() => calls.map(c => c.path)).toContain('notes/scan');
  await button(page, '掃描資料夾').click();
  await expect
    .poll(() => calls)
    .toContainEqual({path: 'books/folder', body: {path: 'D:/Books/小說'}});
  await button(page, '移除 小說').click();
  await button(page, '取消').click();
  await expect(button(page, '移除 小說')).toBeVisible();
  page.once('dialog', d => d.accept('D:/Notes'));
  await button(page, '變更筆記資料夾').click();
  await expect
    .poll(() => calls)
    .toContainEqual({path: 'notes/folder', body: {path: 'D:/Notes'}});
});
