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
  const pdf = await page.pdf();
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
