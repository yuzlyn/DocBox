import {test, expect, type Page} from '@playwright/test';

test.use({locale: 'zh-TW', viewport: {width: 760, height: 540}});

const item = (page: Page, name: string) =>
  page.getByRole('menuitem', {name, exact: true});

async function enableVertical(page: Page, alreadyOpen = false) {
  const layout = page.getByRole('button', {name: '本篇排版'});
  if (!alreadyOpen) await layout.click();
  await page.getByLabel('書寫方向').click();
  await page.getByRole('option', {name: '直排', exact: true}).click();
  if (!alreadyOpen) await layout.click();
}

test.beforeEach(async ({page}) => {
  await page.route('http://127.0.0.1:8765/api/**', route => route.abort());
  await page.goto('/');
  await page.getByRole('button', {name: '本週待辦事項'}).click();
  await page.locator('textarea').fill('甲乙丙丁');
});

test('printed manuscript preserves graphemes, vertical flow and paper color', async ({
  page,
}) => {
  const click = (name: string) =>
    page.getByRole('button', {name, exact: true}).click();
  await click('本篇排版');
  await page.getByLabel('稿紙輔助線').click();
  await page.getByRole('option', {name: '作文格'}).click();
  await click('本篇排版');
  await page.locator('textarea').fill('甲🌿abc乙');
  for (const vertical of [false, true]) {
    if (vertical) await enableVertical(page);
    await click('匯出');
    const paper = page.locator('.print');
    await expect(paper).toHaveCSS(
      'writing-mode',
      vertical ? 'vertical-rl' : 'horizontal-tb',
    );
    await expect(paper).toHaveCSS(
      'background-color',
      await page
        .locator('.writing')
        .evaluate(element => getComputedStyle(element).backgroundColor),
    );
    const glyphs = paper.locator('.manuscript .glyph');
    await expect(glyphs).toHaveCount(6);
    const steps = await glyphs.evaluateAll(
      (elements, vertical) =>
        elements.map(
          element => element.getBoundingClientRect()[vertical ? 'y' : 'x'],
        ),
      vertical,
    );
    for (let index = 1; index < steps.length; index++)
      expect(steps[index] - steps[index - 1]).toBeCloseTo(20, 1);
    await page.keyboard.press('Escape');
  }
});

test('manuscript grid keeps text, hit testing and caret on the same cells in both directions', async ({
  page,
}) => {
  const field = page.locator('textarea');
  const cursor = page.locator('.smoothCaret');
  const click = (name: string) =>
    page.getByRole('button', {name, exact: true}).click();
  await click('本篇排版');
  await page.getByLabel('稿紙輔助線').click();
  await page.getByRole('option', {name: '作文格'}).click();
  await click('本篇排版');
  const mixed = '甲 abc12，。——「乙」...丙丁';
  const text = mixed + '\n' + '國'.repeat(80);
  await field.fill(text);
  await page.evaluate(() => document.fonts.ready);
  for (const vertical of [false, true]) {
    if (vertical) await enableVertical(page);
    await field.press('Control+Home');
    await expect(field).toHaveCSS('letter-spacing', '4px');
    await expect(field).toHaveCSS('padding-inline-start', '2px');
    const bounds = (await field.boundingBox())!;
    const count = Math.floor(
      ((vertical ? bounds.height : bounds.width) - 2) / 20,
    );
    for (const [line, cell, expected] of [
      [0, 17, 17],
      [1, count - 1, mixed.length + count],
      [2, 3, mixed.length + 1 + count + 3],
    ]) {
      const inline = cell * 20;
      const block = line * 28 + 14;
      await field.click({
        position: vertical
          ? {x: bounds.width - block, y: inline + 6}
          : {x: inline + 6, y: block},
      });
      expect(await field.evaluate(field => field.selectionStart)).toBe(
        expected,
      );
      await expect
        .poll(async () => {
          const mark = await cursor.boundingBox();
          if (!mark) return Infinity;
          const offset = vertical ? mark.y - bounds.y : mark.x - bounds.x;
          return Math.abs(offset - inline);
        })
        .toBeLessThan(1);
    }
    await expect(field).toHaveValue(text);
  }
});

test('only manuscript mode changes typography and rules separate lines', async ({
  page,
}) => {
  const field = page.locator('textarea');
  const text = '甲abc12\n乙ABC34\n丙中文';
  await field.fill(text);
  const typography = () =>
    field.evaluate(element => {
      const style = getComputedStyle(element);
      return [
        style.fontFamily,
        style.fontSize,
        style.letterSpacing,
        style.lineHeight,
        style.textOrientation,
        style.padding,
      ];
    });
  const selectGuide = async (name: string) => {
    await page.getByLabel('稿紙輔助線').click();
    await page.getByRole('option', {name, exact: true}).click();
  };
  await page.getByRole('button', {name: '本篇排版'}).click();
  for (const vertical of [false, true]) {
    if (vertical) await enableVertical(page, true);
    const original = await typography();
    await selectGuide('作文格');
    await expect(field).toHaveCSS('font-family', /DocBoxGrid/);
    await selectGuide('分隔線');
    expect(await typography()).toEqual(original);
    await expect(field).toHaveCSS('line-height', '28px');
    await expect(field).toHaveCSS('background-origin', 'content-box');
    const pattern = await field.evaluate(element =>
      decodeURIComponent(getComputedStyle(element).backgroundImage),
    );
    expect(pattern).toContain(vertical ? 'M1 0V20' : 'M0 27.5H20');
    await selectGuide('無');
    await expect(field).toHaveCSS('background-image', 'none');
    expect(await typography()).toEqual(original);
    await expect(field).toHaveValue(text);
  }
});

test('manuscript glyphs are centered on both axes', async ({page}) => {
  await page.emulateMedia({colorScheme: 'light'});
  const field = page.locator('textarea');
  const layout = page.getByRole('button', {name: '本篇排版'});
  await layout.click();
  await page.getByLabel('稿紙輔助線').click();
  await page.getByRole('option', {name: '作文格'}).click();
  await layout.click();
  await field.fill('a');
  await field.blur();
  await page.evaluate(() => document.fonts.ready);
  for (const vertical of [false, true]) {
    if (vertical) await enableVertical(page);
    const bounds = (await field.boundingBox())!;
    const image = await page.screenshot({
      animations: 'disabled',
      scale: 'css',
      clip: {
        x: bounds.x + (vertical ? bounds.width - 24 : 0),
        y: bounds.y + (vertical ? 0 : 4),
        width: 20,
        height: 20,
      },
    });
    const offset = await page.evaluate(async bytes => {
      const bitmap = await createImageBitmap(new Blob([new Uint8Array(bytes)]));
      const context = new OffscreenCanvas(20, 20).getContext('2d')!;
      context.drawImage(bitmap, 0, 0);
      const pixels = context.getImageData(0, 0, 20, 20).data;
      const columns: number[] = [];
      const rows: number[] = [];
      for (let index = 0; index < 400; index++) {
        if (pixels[index * 4] >= 140) continue;
        columns.push(index % 20);
        rows.push(Math.floor(index / 20));
      }
      return [columns, rows].map(axis =>
        Math.abs((Math.min(...axis) + Math.max(...axis) + 1) / 2 - 10),
      );
    }, Array.from(image));
    expect(Math.max(...offset)).toBeLessThanOrEqual(1);
  }
});

test('right click inserts a table at the pointer, selects its first cell and supports undo', async ({
  page,
}) => {
  const field = page.locator('textarea');
  await field.click({button: 'right', position: {x: 40, y: 21}});
  await item(page, '表格').click();
  await expect(field).toBeFocused();
  await expect(field).toHaveValue(
    '甲乙\n\n| 欄位 1 | 欄位 2 | 欄位 3 |\n| --- | --- | --- |\n| 文字 |  |  |\n\n丙丁',
  );
  await page.keyboard.insertText('資料');
  await page.getByRole('button', {name: '分欄預覽'}).click();
  await expect(page.locator('.prose td').first()).toHaveText('資料');
  await field.press('Control+z');
  await field.press('Control+z');
  await expect(field).toHaveValue('甲乙丙丁');
});

test('context menu preserves selection, formats lines, fits the viewport and traps Escape', async ({
  page,
}) => {
  const field = page.locator('textarea');
  await field.fill('甲乙\n丙丁\n後文');
  await field.evaluate(field => field.setSelectionRange(0, 6));
  await field.click({button: 'right', position: {x: 17, y: 20}});
  await item(page, '文字格式').hover();
  await item(page, '編號清單').click();
  await expect(field).toHaveValue('1. 甲乙\n2. 丙丁\n後文');
  await field.click({button: 'right', position: {x: 696, y: 418}});
  await item(page, '標題層級').hover();
  await expect(item(page, '標題 6')).toBeVisible();
  for (const menu of await page.getByRole('menu').all()) {
    const bounds = (await menu.boundingBox())!;
    expect(bounds.x).toBeGreaterThanOrEqual(0);
    expect(bounds.y).toBeGreaterThanOrEqual(0);
    expect(bounds.x + bounds.width).toBeLessThanOrEqual(760);
    expect(bounds.y + bounds.height).toBeLessThanOrEqual(540);
  }
  await page.keyboard.press('Escape');
  await expect(page.getByRole('menu')).toHaveCount(1);
  await page.keyboard.press('Escape');
  await expect(field).toBeFocused();
  await field.selectText();
  await field.press('Shift+F10');
  await item(page, '程式碼區塊').click();
  await expect(field).toHaveValue('```\n1. 甲乙\n2. 丙丁\n後文\n```');
});

test('caret animates between positions, handles empty lines, yields to IME and stops for reduced motion', async ({
  page,
}) => {
  const field = page.locator('textarea');
  const cursor = page.locator('.smoothCaret');
  await expect(cursor).toBeVisible();
  await expect
    .poll(
      async () =>
        (await cursor.boundingBox())!.x - (await field.boundingBox())!.x,
    )
    .toBeGreaterThan(60);
  const positions = await field.evaluate(async field => {
    const cursor = document.querySelector('.smoothCaret')!;
    const samples = new Set<number>();
    const start = performance.now();
    field.setSelectionRange(0, 0);
    while (performance.now() - start < 350) {
      await new Promise(requestAnimationFrame);
      samples.add(Math.round(cursor.getBoundingClientRect().left));
    }
    return [...samples];
  });
  expect(positions.length).toBeGreaterThan(2);
  expect(positions[0]).toBeGreaterThan(positions.at(-1)!);
  await field.fill('甲\n\n乙');
  await field.evaluate(field => field.setSelectionRange(2, 2));
  await expect
    .poll(async () =>
      Math.round(
        (await cursor.boundingBox())!.y - (await field.boundingBox())!.y,
      ),
    )
    .toBe(40);
  await field.dispatchEvent('compositionstart');
  await expect(cursor).toBeHidden();
  await expect(field).not.toHaveCSS('caret-color', 'rgba(0, 0, 0, 0)');
  await field.dispatchEvent('compositionend');
  await expect(cursor).toBeVisible();
  await field.selectText();
  await expect(cursor).toBeHidden();
  await field.press('End');
  await expect(cursor).toBeVisible();
  await page.emulateMedia({reducedMotion: 'reduce'});
  await expect(cursor).toBeVisible();
  await expect(cursor).toHaveCSS('animation-name', 'none');
  await expect(field).toHaveAttribute('data-smooth');
});

test('cursor preferences survive restart and follow accent, text direction and grid', async ({
  page,
}) => {
  await page.setViewportSize({width: 1280, height: 800});
  const click = (name: string) =>
    page.getByRole('button', {name, exact: true}).click();
  const choose = async (label: string, name: string) => {
    await page
      .getByRole('radiogroup', {name: label})
      .getByRole('radio', {name, exact: true})
      .check();
  };
  for (const [name, shape] of [
    ['底線', 'UNDERLINE'],
    ['實心方塊', 'FILLED'],
    ['空心方塊', 'OUTLINE'],
  ]) {
    await click('返回筆記');
    await click('設定');
    if (shape === 'UNDERLINE') {
      await click('寫作預設');
      await choose('稿紙輔助線', '作文格');
      await page.keyboard.press('Escape');
    }
    await click('遊標');
    if (shape === 'UNDERLINE') {
      await choose('平滑移動', '即時');
      await page.getByRole('switch', {name: '遊標閃爍'}).click();
    }
    await choose('遊標形狀', name);
    await page.reload();
    await click('本週待辦事項');
    const field = page.locator('textarea');
    const cursor = page.locator('.smoothCaret');
    await field.fill('甲乙');
    await field.press('Control+Home');
    await expect(cursor).toHaveAttribute('data-shape', shape);
    await expect(cursor).toHaveCSS('animation-name', 'none');
    await expect(cursor).toHaveCSS('width', '20px');
    await expect(cursor).toHaveCSS('height', '20px');
    await page.evaluate(() =>
      document.documentElement.style.setProperty(
        '--accent',
        'rgb(20, 140, 110)',
      ),
    );
    await expect(cursor).toHaveCSS('color', 'rgb(20, 140, 110)');
    if (shape === 'UNDERLINE') {
      await expect(cursor).toHaveCSS('border-bottom-width', '2px');
      await enableVertical(page);
      await field.focus();
      await expect(cursor).toHaveCSS('border-right-width', '2px');
      await expect(cursor).toHaveCSS('border-bottom-width', '0px');
    } else if (shape === 'FILLED') {
      await expect(cursor).not.toHaveCSS(
        'background-color',
        'rgba(0, 0, 0, 0)',
      );
    } else {
      await expect(cursor).toHaveCSS('border-left-style', 'solid');
    }
  }
});

test('vertical writing tracks scrolled columns and supports quick inserts in split mode', async ({
  page,
}) => {
  await enableVertical(page);
  await page.getByRole('button', {name: '分欄預覽'}).click();
  const field = page.locator('textarea');
  const cursor = page.locator('.smoothCaret');
  await field.fill('文章\n'.repeat(50) + '末');
  await field.press('Control+End');
  await expect
    .poll(() => field.evaluate(field => field.scrollLeft))
    .toBeLessThan(0);
  await expect(cursor).toBeInViewport();
  await expect(cursor).toHaveCSS('width', '20px');
  await expect(cursor).toHaveCSS('height', '2px');
  await field.press('Control+Home');
  await expect
    .poll(
      async () =>
        (await cursor.boundingBox())!.x - (await field.boundingBox())!.x,
    )
    .toBeGreaterThan(250);
  await field.press('Shift+F10');
  await item(page, '連結').click();
  await expect(field).toHaveValue(/^\[文字\]\(https:\/\/\)文章/);
  await page.getByRole('button', {name: '閱讀', exact: true}).click();
  await expect(field).toBeHidden();
  await expect(cursor).toHaveCount(0);
});
