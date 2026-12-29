import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {chromium} from 'playwright';
import {startServer} from './cli/serve.js';

const {server, url} = await startServer({
  root: new URL('./dist/', import.meta.url).pathname,
});
let browser;
try {
  browser = await chromium.launch();
  const page = await browser.newPage({locale: 'zh-TW'});
  const errors = [];
  page.on('console', msg => {
    if (msg.type() === 'error') console.log(msg.text().slice(0, 160));
  });
  page.on('pageerror', e => {
    errors.push(e.message);
    console.error(e);
  });
  page.setDefaultTimeout(6000);
  const at = selector => page.locator(selector);
  await page.goto(url);
  await at('.m3-fab').click();
  await at('.fab-menu-item').last().click();
  await at('.new-note-body input').first().fill('測試');
  await at('.dialog-actions button').last().click();
  const edit = at('.edit-textarea');
  await edit.fill('本機 DocBox');
  assert.equal(await at('.editor-title').inputValue(), '測試');
  assert.ok((await edit.boundingBox()).x > 180);
  await edit.selectText();
  await at('[aria-label="格式"]').click();
  await page.getByText('粗體', {exact: true}).click();
  await page.waitForFunction(() =>
    document.querySelector('textarea').value.startsWith('**'),
  );
  await at('.editor-toolbar [aria-label="更多"]').click();
  const waiting = page.waitForEvent('download');
  await at('.sheet-row').filter({hasText: 'Markdown'}).click();
  const file = await waiting;
  assert.equal(
    await readFile(await file.path(), 'utf8'),
    '# 測試\n\n**本機 DocBox**',
  );
  const fixture = await browser.newPage();
  await fixture.setContent(
    '<article style="break-after:page">first</article><article style="break-after:page">second</article>third',
  );
  const pdf = await fixture.pdf();
  await fixture.close();
  let word;
  for (const [label, extension] of [
    ['Word', 'docx'],
    ['圖片', 'png'],
    ['純文字', 'txt'],
  ]) {
    await at('.editor-toolbar [aria-label="更多"]').click();
    const pending = page.waitForEvent('download');
    await at('.sheet-row').filter({hasText: label}).click();
    const download = await pending;
    assert.ok(download.suggestedFilename().endsWith('.' + extension));
    const data = await readFile(await download.path());
    if (extension === 'docx') word = data;
    if (extension === 'png') assert.equal(data.toString('ascii', 1, 4), 'PNG');
    if (extension === 'txt') assert.match(data.toString(), /DocBox/);
  }
  await page.goto(url + '#/');
  await at('.m3-fab').click();
  const picking = page.waitForEvent('filechooser');
  await at('.fab-menu-item').first().click();
  await (
    await picking
  ).setFiles([
    {
      name: 'word-test.docx',
      mimeType:
        'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
      buffer: word,
    },
    {name: 'pdf-test.pdf', mimeType: 'application/pdf', buffer: pdf},
  ]);
  for (const title of ['word-test', 'pdf-test']) {
    await at('.note-card').filter({hasText: title}).waitFor();
  }
  await page.emulateMedia({reducedMotion: 'reduce'});
  await page.goto(url + '#/settings/reading');
  const comics = page.getByRole('group', {name: 'PDF 漫畫'});
  await comics.getByRole('switch', {name: '由右向左翻頁'}).click();
  for (let i = 0; i < 5; i++)
    await comics.getByLabel('頁邊留白 −', {exact: true}).click();
  await page.reload();
  await comics
    .getByRole('switch', {name: '由右向左翻頁', checked: true})
    .waitFor();
  assert.equal(await comics.locator('.stepper-value').innerText(), '0');
  await comics.getByRole('switch', {name: '由右向左翻頁'}).click();
  for (let i = 0; i < 5; i++)
    await comics.getByLabel('頁邊留白 ＋', {exact: true}).click();
  await page.goto(url + '#/library');
  await page.evaluate(async data => {
    const root = await navigator.storage.getDirectory();
    for (const name of ['漫畫甲', '漫畫乙']) {
      const dir = await root.getDirectoryHandle(name, {create: true});
      for (const file of ['第10卷.pdf', '第2卷.PDF']) {
        const handle = await dir.getFileHandle(file, {create: true});
        const stream = await handle.createWritable();
        await stream.write(Uint8Array.from(atob(data), c => c.charCodeAt(0)));
        await stream.close();
      }
    }
    const series = ['漫畫甲', '漫畫乙'];
    window.showDirectoryPicker = () => root.getDirectoryHandle(series.shift());
  }, pdf.toString('base64'));
  for (const name of ['漫畫甲', '漫畫乙']) {
    await at('.library-fab-dock button').click();
    await at('.library-fab-menu').getByText('匯入資料夾').click();
    await at('.series-card')
      .filter({hasText: name + '2 本'})
      .waitFor();
  }
  assert.equal(await at('.pdf-card').count(), 0);
  await at('.library-search input').fill('第2卷');
  await page.waitForFunction(
    () => document.querySelectorAll('.pdf-card').length === 2,
  );
  await at('.library-search input').fill('');
  await at('.series-card').first().click();
  await at('.pdf-card img').first().waitFor();
  assert.deepEqual(await at('.pdf-card .book-card-title').allTextContents(), [
    '第2卷',
    '第10卷',
  ]);
  await page.evaluate(async () => {
    const dir = await (
      await navigator.storage.getDirectory()
    ).getDirectoryHandle('漫畫甲');
    const source = await (await dir.getFileHandle('第2卷.PDF')).getFile();
    const stream = await (
      await dir.getFileHandle('第3卷.pdf', {create: true})
    ).createWritable();
    await stream.write(source);
    await stream.close();
  });
  await page.getByLabel('掃描資料夾', {exact: true}).click();
  await at('.pdf-card').filter({hasText: '第3卷'}).waitFor();
  await page.evaluate(async () => {
    const dir = await (
      await navigator.storage.getDirectory()
    ).getDirectoryHandle('漫畫甲');
    await dir.removeEntry('第2卷.PDF');
  });
  await page.reload();
  await at('.pdf-card').first().locator('img').waitFor();
  await at('.pdf-card').first().click();
  await at('.pdf-page[data-page="1"] canvas').waitFor();
  await page.keyboard.press('ArrowRight');
  await at('.pdf-progress output').filter({hasText: '2 / 3'}).waitFor();
  await page.getByLabel('排版', {exact: true}).click();
  await page.getByRole('switch', {name: '由右向左翻頁'}).click();
  await page.getByLabel('頁邊留白 −', {exact: true}).click();
  await page.keyboard.press('Escape');
  await at('.pdf-pages[dir=rtl]').waitFor();
  await page.keyboard.press('ArrowLeft');
  await at('.pdf-progress output').filter({hasText: '3 / 3'}).waitFor();
  await page.reload();
  await at('.pdf-pages[dir=rtl] .pdf-progress output')
    .filter({hasText: '3 / 3'})
    .waitFor();
  assert.equal(
    await at('.pdf-page')
      .first()
      .evaluate(el => getComputedStyle(el).padding),
    '16px',
  );
  for (const [label, mode] of [
    ['上下滑動', 'scroll-v'],
    ['左右滑動', 'scroll-h'],
    ['翻頁', 'paged'],
  ]) {
    await page.getByLabel('排版', {exact: true}).click();
    await page.getByRole('radio', {name: label}).click();
    await page.keyboard.press('Escape');
    const viewport = at(`.pdf-viewport[data-mode="${mode}"]`);
    await viewport.waitFor();
    await page.keyboard.press('PageUp');
    await at('.pdf-progress output').filter({hasText: '2 / 3'}).waitFor();
    assert.equal(
      await viewport.evaluate(el =>
        el.dataset.mode === 'scroll-v'
          ? el.scrollTop === el.clientHeight
          : el.scrollLeft === -el.clientWidth,
      ),
      true,
    );
    await page.keyboard.press('PageDown');
    await at('.pdf-progress output').filter({hasText: '3 / 3'}).waitFor();
  }
  await page.getByLabel('排版', {exact: true}).click();
  await page.getByText('跟隨閱讀預設', {exact: true}).click();
  await page.keyboard.press('Escape');
  await at('.pdf-pages[dir=ltr]').waitFor();
  await at('.pdf-root .topbar-back').click();
  await at('.pdf-card').first().waitFor();
  assert.equal(await at('.pdf-card').count(), 3);
  await at('.library-topbar button').first().click();
  await at('.series-card').first().waitFor();
  await at('.library-root input[type=file]').setInputFiles({
    name: '單本.pdf',
    mimeType: 'application/pdf',
    buffer: pdf,
  });
  await at('.pdf-card').filter({hasText: '單本'}).waitFor();
  await page.emulateMedia({reducedMotion: 'no-preference'});
  await page.goto(url + '#/settings/cover');
  await page.getByRole('radio', {name: '只顯示大封面'}).click();
  await page.goto(url + '#/library');
  await at('.pdf-card.cover-large').first().waitFor();
  assert.equal(
    await at('.pdf-card .book-card-title').first().isVisible(),
    false,
  );
  await at('.series-card').first().click();
  await at('.pdf-card.cover-large').first().waitFor();
  assert.equal(
    await at('.pdf-card .book-card-title').first().isVisible(),
    false,
  );
  assert.equal(
    await at('.library-scroll').evaluate(
      el => getComputedStyle(el).animationName,
    ),
    'fade-in',
  );
  await at('.library-topbar button').first().click();
  await page.goto(url + '#/settings/cover');
  await page.getByRole('radio', {name: '完整顯示'}).click();
  await page.goto(url + '#/library');
  console.log(
    'OK PDF series cards, duplicate names, natural sort, covers, search, rescan, reader and standalone import',
  );
  // Android fixtures
  for (const ext of ['epub', 'mobi', 'azw3']) {
    await page.goto(url + '#/library');
    await at('input[type=file]')
      .first()
      .setInputFiles('../app/src/test/resources/books/sample.' + ext);
    const card = at('.book-card').filter({hasText: ext.toUpperCase()}).first();
    await card.waitFor();
    if (ext === 'epub') await card.locator('img').waitFor();
    await card.click();
    await page.waitForFunction(() =>
      document.querySelector('.reader-viewport')?.innerText.trim(),
    );
    console.log(ext, (await at('.reader-viewport').innerText()).slice(0, 60));
  }
  await page.goto(url + '#/library');
  await page.evaluate(
    async bytes => {
      const root = await navigator.storage.getDirectory();
      const dir = await root.getDirectoryHandle('Combo', {create: true});
      for (const title of ['A', 'B']) {
        const part = await dir.getDirectoryHandle(title, {create: true});
        const handle = await part.getFileHandle('01.mobi', {create: true});
        const writer = await handle.createWritable();
        await writer.write(new Uint8Array(bytes));
        await writer.close();
      }
      window.showDirectoryPicker = () =>
        new Promise(resolve => {
          window.selectComicFolder = () => resolve(dir);
        });
    },
    Array.from(await readFile('../app/src/test/resources/books/combo.mobi')),
  );
  await at('.library-fab-dock button').click();
  await at('.library-fab-menu').getByText('匯入資料夾').click();
  const loader = at('.book-loading[role=status] .spinner');
  await loader.waitFor();
  assert.equal(
    await loader.evaluate(el => getComputedStyle(el).animationName),
    'spin',
  );
  await page.emulateMedia({reducedMotion: 'reduce'});
  assert.equal(
    await loader.evaluate(el => getComputedStyle(el).animationName),
    'none',
  );
  await page.emulateMedia({reducedMotion: 'no-preference'});
  await page.evaluate(() => window.selectComicFolder());
  const series = at('.series-card').filter({hasText: 'Combo2 本'});
  await series.waitFor();
  await page.reload();
  await series.click();
  assert.deepEqual(
    await page.evaluate(() =>
      JSON.parse(localStorage.getItem('docbox.books'))
        .filter(b => b.fileName === '01.mobi')
        .map(b => b.sourcePath.join('/'))
        .sort(),
    ),
    ['A/01.mobi', 'B/01.mobi'],
  );
  await at('.book-card').first().click();
  const image = at('.reader-stage.singleImagePage > img');
  await image.waitFor();
  await image.evaluate(el => el.decode());
  const meta = at('.reader-meta-row');
  await meta.getByText('第 1 章 / 2').waitFor();
  const firstImage = await image.elementHandle();
  await at('.reader-viewport').click({
    position: {
      x: (await at('.reader-viewport').boundingBox()).width * 0.9,
      y: 300,
    },
  });
  // Both chapters reuse the same image resource. Check the rendered chapter and new element.
  await meta.getByText('第 2 章 / 2').waitFor();
  assert.equal(await firstImage.evaluate(el => el.isConnected), false);
  await image.evaluate(el => el.decode());
  console.log(
    'OK linked dual-format MOBI, duplicate filenames, reload, image decode and page turn',
  );
  await page.goto(url + '#/settings');
  await page.getByText('游標', {exact: true}).click();
  await page.getByText('空心方塊', {exact: true}).click();
  await at('.topbar-back').click();
  await page.waitForURL('**/#/settings');
  await page.goto(url + '#/');
  await at('.note-card-title')
    .filter({hasText: /^測試$/})
    .click();
  await edit.focus();
  await at('.editor-caret.outline').waitFor();
  await page.evaluate(() => navigator.serviceWorker.ready.then(() => true));
  await page.context().setOffline(true);
  await page.reload();
  await edit.waitFor();
  assert.equal(await edit.inputValue(), '**本機 DocBox**');
  await page.setViewportSize({width: 390, height: 844});
  await at('.app-sidebar').waitFor({state: 'detached'});
  assert.equal(
    await page.evaluate(() => document.documentElement.scrollWidth),
    390,
  );
  assert.deepEqual(errors, []);
  console.log(
    'OK: formatting, download, settings, offline reload and responsive layout',
  );
} catch (error) {
  const page = browser?.contexts()[0]?.pages()[0];
  if (page) console.log((await page.locator('body').innerText()).slice(-450));
  throw error;
} finally {
  await browser?.close();
  server.close();
}
