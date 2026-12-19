import assert from 'node:assert/strict';
import { mkdir } from 'node:fs/promises';
import { chromium } from 'playwright';
import { startServer } from './cli/serve.js';

const { server, url } = await startServer({ root: 'dist' });
const dir = process.env.DOCBOX_SCREENSHOTS;
if (dir) await mkdir(dir, { recursive: true });
let browser;
try {
  browser = await chromium.launch();
  const p = await browser.newPage({ locale: 'en-US', hasTouch: true, viewport: { width: 412, height: 820 } });
  const errors = [];
  p.on('pageerror', (e) => errors.push(e.message));
  p.setDefaultTimeout(7000);
  const el = (selector) => p.locator(selector);
  const shot = async (name) => {
    if (!dir) return;
    await p.screenshot({ path: dir + '/' + name + '.png' });
  };
  await p.goto(url + '#/settings');
  const rows = el('.segmented-item');
  await rows.first().waitFor();
  await p.evaluate(() => document.fonts.ready.then(() => true));
  for (const [width, height] of [
    [320, 568],
    [839, 600],
    [840, 479],
    [840, 480],
    [864, 1024],
    [1280, 800],
    [412, 820],
  ]) {
    await p.setViewportSize({ width, height });
    const wide = width >= 840 && height >= 480;
    await el('.app-sidebar').waitFor({ state: wide ? 'visible' : 'detached' });
    const box = await rows.first().boundingBox();
    assert.equal(box.width, Math.min(720, width - (wide ? 256 : 0)) - 32);
    assert.ok(box.y >= 56 && box.height >= 56);
    assert.equal(await p.evaluate(() => document.documentElement.scrollWidth), width);
    if (width === 1280) await shot('tablet');
  }
  console.log('OK window sizes');
  await shot('settings');
  const faces = el('.row-face');
  for (const reduced of [false, true]) {
    await p.emulateMedia({
      reducedMotion: reduced ? 'reduce' : 'no-preference',
      colorScheme: reduced ? 'dark' : 'light',
    });
    await p.waitForTimeout(350);
    const box = await faces.nth(1).boundingBox();
    const neighbor = await faces.first().boundingBox();
    const background = () => faces.nth(1).evaluate((node) => getComputedStyle(node).backgroundColor);
    const initial = await background();
    await p.mouse.move(box.x + 40, box.y + 10);
    await p.mouse.down();
    await p.waitForTimeout(240);
    assert.notEqual(await background(), initial);
    assert.deepEqual(await faces.first().boundingBox(), neighbor);
    assert.ok(Math.abs((await faces.nth(1).boundingBox()).width - box.width * (reduced ? 1 : 0.985)) < 0.1);
    await shot(reduced ? 'dark-reduced' : 'press');
    await p.mouse.move(1, 1);
    await p.mouse.up();
    await p.waitForTimeout(200);
    assert.equal(p.url(), url + '#/settings');
    assert.equal(await background(), initial);
  }
  console.log('OK independent row press, cancel, dark and reduced motion');
  const toggle = el('.segmented-item[role=switch]').first();
  const value = () => toggle.getAttribute('aria-checked');
  const before = await value();
  await toggle.locator('.switch-thumb').tap();
  assert.notEqual(await value(), before);
  await toggle.locator('.segmented-item-title').tap();
  assert.equal(await value(), before);
  await p.evaluate(() => (document.documentElement.style.fontSize = '150%'));
  await p.setViewportSize({ width: 320, height: 568 });
  await rows.last().scrollIntoViewIfNeeded();
  assert.ok((await rows.last().boundingBox()).y < 568);
  await p.evaluate(() => document.documentElement.style.removeProperty('font-size'));
  await p.emulateMedia({ colorScheme: 'light', reducedMotion: 'no-preference' });
  await p.goto(url + '#/');
  await el('.m3-fab').tap();
  await el('.fab-menu-item').last().tap();
  await el('.new-note-body input').first().fill('Motion');
  await el('.dialog-actions button').last().tap();
  const text = el('textarea');
  await text.fill('字體');
  await text.selectText();
  const format = el('.editor-toolbar [aria-label="Format"]');
  await format.tap({ position: { x: 1, y: 24 } });
  await el('dialog[open]').waitFor();
  assert.equal(await el('.selection-menu').count(), 0);
  await p.getByText('Bold', { exact: true }).tap();
  await p.waitForFunction(() => document.querySelector('textarea')?.value === '**字體**');
  await el('.editor-toolbar [aria-label="Undo"]').tap();
  assert.equal(await text.inputValue(), '字體');
  await p.setViewportSize({ width: 412, height: 820 });
  await text.fill('Hello');
  await p.waitForTimeout(450);
  await shot('editor');
  await format.tap();
  await p.waitForTimeout(470);
  await shot('format');
  await p.keyboard.press('Escape');
  await p.setViewportSize({ width: 1280, height: 800 });
  await el('.app-sidebar').waitFor();
  const full = el('.editor-toolbar-group').last().locator('button').nth(-2);
  await full.click();
  await el('.app-sidebar').waitFor({ state: 'hidden' });
  await full.click();
  await el('.app-sidebar').waitFor();
  assert.equal(await text.inputValue(), 'Hello');
  await p.goto(url + '#/search');
  await el('.search-input').fill('Motion');
  await el('.search-pane').nth(1).waitFor();
  assert.equal(await el('.search-result').count(), 1);
  await p.setViewportSize({ width: 412, height: 820 });
  await p.goto(url + '#/');
  const card = el('.note-card').first();
  await card.waitFor();
  await p.waitForTimeout(400);
  const plus = await el('.m3-fab .mi').boundingBox();
  const fab = await el('.m3-fab').boundingBox();
  assert.equal(plus.x + plus.width / 2, fab.x + 32);
  assert.equal(plus.y + plus.height / 2, fab.y + 32);
  await shot('home');
  await card.tap();
  await text.waitFor();
  await p.waitForTimeout(600);
  assert.equal(await text.inputValue(), 'Hello');
  await p.goBack();
  await card.waitFor();
  await p.waitForTimeout(600);
  assert.equal(await card.evaluate((node) => getComputedStyle(node).viewTransitionName), 'none');
  await p.goto(url + '#/settings');
  await rows.first().waitFor();
  await el('.settings-scroll').evaluate((node) => (node.scrollTop = node.scrollHeight));
  await p.waitForTimeout(300);
  await shot('bottom');
  console.log('OK FAB, card open and back');
  assert.deepEqual(errors, []);
  console.log('OK toggle, 150% type, tap at Format +1px, selection, undo, fullscreen and two-column search');
} finally {
  await browser?.close();
  server.close();
}
