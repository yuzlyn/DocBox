import assert from 'node:assert/strict';
import {mkdir} from 'node:fs/promises';
import {chromium} from 'playwright';
import {startServer} from './cli/serve.js';

const {server, url} = await startServer({root: 'dist'});
const dir = process.env.DOCBOX_SCREENSHOTS;
if (dir) await mkdir(dir, {recursive: true});
let browser;
try {
  browser = await chromium.launch();
  const p = await browser.newPage({
    locale: 'en-US',
    hasTouch: true,
    viewport: {width: 412, height: 820},
  });
  const errors = [];
  p.on('pageerror', e => errors.push(e.message));
  p.setDefaultTimeout(7000);
  const el = selector => p.locator(selector);
  const shot = async name => {
    if (!dir) return;
    await p.screenshot({path: dir + '/' + name + '.png'});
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
    await p.setViewportSize({width, height});
    const wide = width >= 840 && height >= 480;
    await el('.app-sidebar').waitFor({state: wide ? 'visible' : 'detached'});
    const box = await rows.first().boundingBox();
    assert.equal(box.width, Math.min(720, width - (wide ? 256 : 0)) - 32);
    assert.ok(box.y >= 56 && box.height >= 56);
    assert.equal(
      await p.evaluate(() => document.documentElement.scrollWidth),
      width,
    );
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
    const background = () =>
      faces.nth(1).evaluate(node => getComputedStyle(node).backgroundColor);
    const initial = await background();
    await p.mouse.move(box.x + 40, box.y + 10);
    await p.mouse.down();
    await p.waitForTimeout(240);
    assert.notEqual(await background(), initial);
    assert.deepEqual(await faces.first().boundingBox(), neighbor);
    assert.ok(
      Math.abs(
        (await faces.nth(1).boundingBox()).width -
          box.width * (reduced ? 1 : 0.985),
      ) < 0.1,
    );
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
  await p.setViewportSize({width: 320, height: 568});
  await rows.last().scrollIntoViewIfNeeded();
  assert.ok((await rows.last().boundingBox()).y < 568);
  await p.evaluate(() =>
    document.documentElement.style.removeProperty('font-size'),
  );
  await p.emulateMedia({colorScheme: 'light', reducedMotion: 'no-preference'});
  await p.goto(url + '#/');
  await el('.m3-fab').tap();
  await el('.fab-menu-item').last().tap();
  await el('.new-note-body input').first().fill('Motion');
  await el('.dialog-actions button').last().tap();
  const text = el('textarea');
  await text.fill('字體');
  await text.selectText();
  const menu = el('.selection-menu');
  await menu.waitFor();
  await menu.evaluate(node =>
    Promise.all(node.getAnimations().map(a => a.finished)),
  );
  const area = await text.boundingBox();
  assert.ok((await menu.boundingBox()).y >= area.y + area.height);
  const format = el('.editor-toolbar [aria-label="Format"]');
  await format.tap({position: {x: 1, y: 24}});
  await el('dialog[open]').waitFor();
  assert.equal(await el('.selection-menu').count(), 0);
  await p.getByText('Bold', {exact: true}).tap();
  await p.waitForFunction(
    () => document.querySelector('textarea')?.value === '**字體**',
  );
  await p.waitForFunction(
    () => document.querySelector('textarea').selectionEnd === 4,
  );
  assert.equal(await menu.count(), 0);
  await el('.editor-toolbar [aria-label="Undo"]').tap();
  assert.equal(await text.inputValue(), '字體');
  await p.setViewportSize({width: 412, height: 820});
  await text.fill('Hello');
  await p.waitForTimeout(450);
  await shot('editor');
  await p.evaluate(() => {
    document.addEventListener('animationstart', function sample(event) {
      if (event.animationName !== 'present') return;
      document.removeEventListener('animationstart', sample);
      const sheet = event.target;
      sheet.dataset.start = sheet.getBoundingClientRect().y;
      sheet.dataset.scroll = sheet.parentElement.scrollTop;
    });
  });
  await format.tap();
  const panel = el('dialog[open] .m3-sheet');
  await panel.waitFor();
  assert.equal(
    await panel.evaluate(node => getComputedStyle(node).animationName),
    'present',
  );
  await panel.evaluate(node =>
    Promise.all(node.getAnimations().map(a => a.finished)),
  );
  assert.equal(
    await panel.locator('.sheet-body').evaluate(node => node.scrollTop),
    0,
  );
  assert.equal(await panel.getAttribute('data-scroll'), '0');
  assert.ok(
    Number(await panel.getAttribute('data-start')) >
      (await panel.boundingBox()).y + 100,
  );
  await shot('format');
  await p.keyboard.press('Escape');
  await p.setViewportSize({width: 1280, height: 800});
  await el('.app-sidebar').waitFor();
  const full = el('.editor-toolbar-group').last().locator('button').nth(-2);
  assert.equal(await text.evaluate(node => node.clientWidth), 1024);
  await p.evaluate(() => {
    document.addEventListener('transitionrun', event => {
      if (event.target.matches('.editor-header, .app-sidebar, .edit-pane')) {
        event.target.dataset[
          'motion' + event.propertyName.replaceAll('-', '')
        ] = 'true';
      }
    });
  });
  await full.click();
  await p.waitForFunction(
    () =>
      document.querySelector('.editor-header').getBoundingClientRect()
        .height === 0,
  );
  await el('.app-sidebar').waitFor({state: 'hidden'});
  await p.waitForFunction(
    () => document.querySelector('textarea').clientWidth === innerWidth,
  );
  const expanded = await text.boundingBox();
  assert.equal(expanded.x, 0);
  assert.equal(expanded.y, 0);
  await el('.editor-header[data-motionheight]').waitFor({state: 'attached'});
  await el('.app-sidebar[data-motionmarginleft]').waitFor({state: 'attached'});
  await p.waitForFunction(
    () => document.fullscreenElement === document.documentElement,
  );
  await text.fill('A'.repeat(160));
  for (const x of [24, 1180]) {
    await p.mouse.click(x, 18);
    const index = await text.evaluate(node => node.selectionStart);
    assert.ok(x === 24 ? index < 4 : index > 100);
    await p.waitForFunction(px => {
      const cursor = document.querySelector('.editor-caret');
      return (
        !cursor.hidden && Math.abs(cursor.getBoundingClientRect().x - px) < 10
      );
    }, x);
    await p.keyboard.type('Z');
    assert.equal((await text.inputValue())[index], 'Z');
  }
  await shot('fullscreen');
  await full.click();
  await el('.app-sidebar').waitFor();
  await p.waitForFunction(
    () =>
      !document.fullscreenElement &&
      document.querySelector('textarea').clientWidth === 1024,
  );
  await text.fill(('天'.repeat(51) + '\n地\n\n人\n').repeat(17));
  await el('[aria-label="Style"]').click();
  await p.getByText('Vertical', {exact: true}).click();
  await p.keyboard.press('Escape');
  const ruler = el('.line-ruler');
  await p.waitForFunction(
    () => document.querySelector('.line-ruler')?.clientHeight > 0,
  );
  for (const height of [800, 580]) {
    await p.setViewportSize({width: 1280, height});
    await p.waitForFunction(
      () =>
        document.querySelector('.line-ruler').clientHeight ===
        document.querySelector('textarea').clientHeight - 32,
    );
    assert.equal(
      await ruler.evaluate(n => n.clientWidth),
      await text.evaluate(n => n.scrollWidth - 32),
    );
    assert.ok(
      (await ruler.locator('[data-line="1"]').boundingBox()).width > 28,
    );
    assert.equal(
      (await ruler.locator('[data-line="3"]').boundingBox()).width,
      28,
    );
    await text.evaluate(n => (n.scrollLeft = -294));
    await p.waitForFunction(
      () =>
        document.querySelector('.line-ruler').style.transform ===
        'translateX(294px)',
    );
    await shot('vertical-' + height);
  }
  console.log(
    'OK native fullscreen, typing at both edges, sheet travel, wrapped and scrolled vertical numbering',
  );
  await el('[aria-label="Style"]').click();
  await p.getByText('Horizontal', {exact: true}).click();
  await p.keyboard.press('Escape');
  await text.fill('Hello');
  assert.equal(await text.inputValue(), 'Hello');
  await p.goto(url + '#/search');
  await el('.search-input').fill('Motion');
  await el('.search-pane').nth(1).waitFor();
  assert.equal(await el('.search-result').count(), 1);
  await p.setViewportSize({width: 412, height: 820});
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
  assert.equal(
    await card.evaluate(node => getComputedStyle(node).viewTransitionName),
    'none',
  );
  await p.goto(url + '#/settings');
  await rows.first().waitFor();
  await el('.settings-scroll').evaluate(
    node => (node.scrollTop = node.scrollHeight),
  );
  await p.waitForTimeout(300);
  await shot('bottom');
  console.log('OK FAB, card open and back');
  assert.deepEqual(errors, []);
  console.log(
    'OK toggle, 150% type, tap at Format +1px, selection, undo, fullscreen and two-column search',
  );
} finally {
  await browser?.close();
  server.close();
}
