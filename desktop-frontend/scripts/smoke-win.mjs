import {_electron} from 'playwright';
import {copyFile, mkdtemp, readFile, rm, writeFile} from 'node:fs/promises';
import {join, resolve} from 'node:path';
import {tmpdir} from 'node:os';
import assert from 'node:assert/strict';

const executablePath = resolve(
  process.argv[2] || 'release/win-unpacked/DocBox.exe',
);
const displayId = process.argv[3];
if (!/^\d+$/.test(displayId ?? '')) {
  throw new Error(
    'Usage: node scripts/smoke-win.mjs <DocBox.exe> <display-id>',
  );
}
const root = await mkdtemp(join(tmpdir(), 'docbox-packaged-'));
const env = {
  ...process.env,
  DOCBOX_INACTIVE_DISPLAY: displayId,
  DOCBOX_CONFIG: join(root, 'config.properties'),
  DOCBOX_DATA_DIR: join(root, 'data'),
  DOCBOX_NOTES_DIR: join(root, 'notes'),
};
delete env.DOCBOX_DB_URL;
delete env.ELECTRON_RUN_AS_NODE;
try {
  const sample = join(root, 'sample.epub');
  await copyFile(
    resolve('../desktop-backend/src/test/resources/books/sample.epub'),
    sample,
  );
  for (const phase of ['create', 'reopen', 'open-with', 'pdf', 'mobi']) {
    const first = phase === 'create';
    const openFile = {
      'open-with': sample,
      pdf: join(root, 'comic.pdf'),
      mobi: resolve('../desktop-backend/src/test/resources/books/combo.mobi'),
    }[phase];
    const app = await _electron.launch({
      executablePath,
      env,
      args: [
        '--user-data-dir=' + join(root, 'profile'),
        ...(openFile ? [openFile] : []),
      ],
      timeout: 20000,
    });
    try {
      const page = await app.firstWindow({timeout: 20000});
      page.setDefaultTimeout(10000);
      {
        const display = await app.evaluate(({BrowserWindow, screen}) => {
          const bounds = BrowserWindow.getAllWindows()[0].getBounds();
          const {id, bounds: area} = screen.getDisplayMatching(bounds);
          const inside =
            bounds.x >= area.x &&
            bounds.y >= area.y &&
            bounds.x + bounds.width <= area.x + area.width &&
            bounds.y + bounds.height <= area.y + area.height;
          return inside ? String(id) : null;
        });
        assert.equal(display, displayId);
        console.log(phase, 'display', display);
      }
      if (phase === 'mobi') {
        const image = page.locator('.singleImagePage[data-ready="true"] > img');
        await image.evaluate(el => el.decode());
        const firstImage = await image.elementHandle();
        await page.keyboard.press('ArrowRight');
        await firstImage.waitForElementState('hidden');
        await image.evaluate(el => el.decode());
        assert.ok(
          await image.evaluate(
            el =>
              el.naturalWidth > 0 &&
              getComputedStyle(el).objectFit === 'contain',
          ),
        );
        console.log(
          'Dual-format MOBI opens, fits and turns to the second image',
        );
        continue;
      }
      if (phase === 'pdf') {
        page.on('console', msg => {
          if (['error', 'warning'].includes(msg.type()))
            console.log(msg.text().slice(0, 200));
        });
        await page
          .locator('.pdfReader .pdf-page[data-page="1"] canvas')
          .waitFor();
        assert.equal(
          await page.locator('.pdf-pages').getAttribute('dir'),
          'rtl',
        );
        assert.equal(
          await page
            .locator('.pdf-page')
            .first()
            .evaluate(el => getComputedStyle(el).padding),
          '0px',
        );
        await page.keyboard.press('F11');
        await page.locator('.pdfReader[data-fullscreen="true"]').waitFor();
        await page.keyboard.press('Escape');
        await page.locator('.pdfReader[data-fullscreen="false"]').waitFor();
        console.log(
          'Open With PDF, native PDF.js worker, RTL, zero margins and fullscreen passed',
        );
        continue;
      }
      if (phase === 'open-with') {
        await writeFile(
          join(root, 'comic.pdf'),
          Buffer.from(
            await app.evaluate(async ({BrowserWindow}) =>
              (
                await BrowserWindow.getAllWindows()[0].webContents.printToPDF(
                  {},
                )
              ).toString('base64'),
            ),
            'base64',
          ),
        );
        await page.locator('.reader .prose p').first().waitFor();
        await page.keyboard.press('F11');
        await page
          .locator('.reader[data-fullscreen="true"][data-chrome="false"]')
          .waitFor();
        await page.locator('header').waitFor({state: 'hidden'});
        assert.ok(
          await app.evaluate(({BrowserWindow, screen}) => {
            const win = BrowserWindow.getAllWindows()[0];
            const bounds = win.getBounds();
            const target = screen.getDisplayMatching(bounds);
            return (
              win.isFullScreen() &&
              Math.abs(bounds.height - target.bounds.height) <= 1 &&
              Math.abs(bounds.width - target.bounds.width) <= 1 &&
              (!process.env.DOCBOX_INACTIVE_DISPLAY ||
                String(target.id) === process.env.DOCBOX_INACTIVE_DISPLAY)
            );
          }),
        );
        await page.keyboard.press('Escape');
        await page.locator('.reader[data-fullscreen="false"]').waitFor();
        await page.locator('header').waitFor();
        console.log(
          'Open With: EPUB loaded, native reader fullscreen and restore passed',
        );
        continue;
      }
      await page.locator('main h1').first().waitFor();
      const person = page.locator('.person');
      await person.click();
      const nickname = page.locator('input[name="nickname"]');
      await nickname.waitFor();
      if (!first) assert.equal(await nickname.inputValue(), '測試使用者');
      await nickname.fill(first ? '測試使用者' : '');
      const update = page.waitForResponse(
        response =>
          response.url().endsWith('/api/profile') &&
          response.request().method() === 'PATCH',
      );
      await page.locator('.profilePage button[type=submit]').click();
      assert.equal(
        (await (await update).json()).data.nickname,
        first ? '測試使用者' : '',
      );
      await page.locator('aside .nav').first().click();
      const result = await page.evaluate(
        async ({create, sample}) => {
          const base = `http://127.0.0.1:${window.desktop.port}/api/`;
          async function request(path, method = 'GET', body) {
            const response = await fetch(base + path, {
              method,
              headers: {'Content-Type': 'application/json'},
              body: JSON.stringify(body),
            });
            if (!response.ok)
              throw Error(
                path + ' ' + response.status + ' ' + (await response.text()),
              );
            return (await response.json()).data;
          }
          const health = await request('health');
          if (create) {
            const book = await request('books/import', 'POST', {
              path: sample,
            });
            await request('books/export', 'POST', {ids: [book.id]});
            await request(
              'books/progress?id=' + encodeURIComponent(book.id),
              'PUT',
              {chapter: 0, fraction: 0.5},
            );
            const {id} = await request('notes/create', 'POST', {
              title: '安裝測試',
            });
            await request('notes/item?id=' + encodeURIComponent(id), 'PUT', {
              title: '安裝測試',
              content: 'Windows 測試',
            });
            await request(
              'notes/layout?id=' + encodeURIComponent(id),
              'PATCH',
              {
                verticalLayout: true,
                writingGuide: 'grid',
                backgroundPreset: 'mint',
              },
            );
            await request('settings', 'PATCH', {
              themeMode: 'MOCHA',
              seedColor: 'TEAL',
              pdfRightToLeft: true,
              pdfMargin: 0,
              caretShape: 'OUTLINE',
              caretBlink: false,
              caretDuration: 0,
            });
          }
          const settings = await request('settings');
          const notes = await request('notes');
          const library = await request('books');
          const bookId = encodeURIComponent(library.books[0].id);
          return {
            fraction: (await request('books/progress?id=' + bookId)).progress
              .fraction,
            chapter: (await request('books/chapter?id=' + bookId + '&index=0'))
              .html.length,
            base,
            database: health.database,
            layout: [
              notes[0]?.verticalLayout,
              notes[0]?.writingGuide,
              notes[0]?.backgroundPreset,
            ],
            dictionaries: (await request('dictionaries')).length,
            matches: (
              await request('dictionaries/lookup', 'POST', {
                term: 'apple',
                kind: 'en-en',
              })
            ).hits.length,
            content: notes[0]?.content,
            color: settings.seedColor,
            caret: [
              settings.caretShape,
              settings.caretBlink,
              settings.caretDuration,
            ],
          };
        },
        {create: first, sample},
      );
      assert.deepEqual(
        await readFile(join(root, 'data', 'exports', 'sample.epub')),
        await readFile(sample),
      );
      assert.equal(result.fraction, 0.5);
      assert.ok(result.chapter > 0);
      console.log(first ? 'Created' : 'Reopened', result);
      assert.equal(result.content, 'Windows 測試');
      assert.deepEqual(result.layout, [true, 'grid', 'mint']);
      assert.equal(result.dictionaries, 6);
      assert.ok(result.matches > 0);
      assert.equal(result.color, 'TEAL');
      assert.deepEqual(result.caret, ['OUTLINE', false, 0]);
      assert.equal(result.database, 'H2');
      assert.equal((await fetch(result.base + 'health')).status, 403);
      if (!first) {
        await page.locator('.notes .card').first().waitFor();
        await page.locator('.notes .card .open').first().click();
        await page.locator('textarea').waitFor();
        await app.evaluate(({BrowserWindow}) =>
          BrowserWindow.getAllWindows()[0].setSize(760, 540),
        );
        const title = page.locator('header input.title');
        await title.click();
        assert.ok(
          await title.evaluate(
            input =>
              document.activeElement === input &&
              getComputedStyle(input).webkitAppRegion === 'no-drag',
          ),
        );
        assert.ok(
          await page.evaluate(() => {
            const overlay =
              navigator.windowControlsOverlay?.getTitlebarAreaRect();
            const actions = document
              .querySelector('.editorHead button:last-child')
              .getBoundingClientRect();
            const format = document.querySelector('.format');
            return (
              actions.right <= (overlay?.right || innerWidth - 138) &&
              format.scrollWidth <= format.clientWidth
            );
          }),
        );
        assert.equal(
          await page
            .locator('textarea')
            .evaluate(element => getComputedStyle(element).writingMode),
          'vertical-rl',
        );
        const toggle = page.locator('.status > button');
        const footer = page.locator('.status');
        const height = (await footer.boundingBox()).height;
        await page.emulateMedia({reducedMotion: 'no-preference'});
        const frames = () =>
          page.evaluate(async () => {
            const root = document.getElementById('root');
            const header = document.querySelector('header');
            const samples = [];
            const start = performance.now();
            while (performance.now() - start < 860) {
              const bounds = root.getBoundingClientRect();
              samples.push([
                innerWidth,
                Math.round(bounds.width),
                header.offsetHeight,
              ]);
              await new Promise(requestAnimationFrame);
            }
            return samples;
          });
        const opening = frames();
        await toggle.click();
        await page.locator('header').waitFor({state: 'hidden'});
        const entered = await opening;
        assert.ok(
          await app.evaluate(({BrowserWindow, screen}) => {
            const win = BrowserWindow.getAllWindows()[0];
            const bounds = win.getBounds();
            const {id, bounds: display} = screen.getDisplayMatching(bounds);
            return (
              String(id) === process.env.DOCBOX_INACTIVE_DISPLAY &&
              win.isFullScreen() &&
              Math.abs(bounds.height - display.height) <= 1 &&
              Math.abs(bounds.width - display.width) <= 1
            );
          }),
        );
        assert.ok(Math.abs((await footer.boundingBox()).height - height) < 0.5);
        assert.ok(await page.locator('.format button').first().isVisible());
        const closing = frames();
        await page.keyboard.press('Escape');
        await title.waitFor();
        const exited = await closing;
        const small = entered[0][0];
        const large = entered.at(-1)[0];
        for (const samples of [entered, exited]) {
          assert.ok(samples.some(([, , height]) => height > 1 && height < 47));
          if (large > small + 40) {
            const widths = samples.map(([, width]) => width);
            const direction = samples === entered ? 1 : -1;
            const reversal = Math.max(
              ...widths
                .slice(1)
                .map((width, index) => direction * (widths[index] - width)),
            );
            assert.ok(
              reversal < 4,
              `Unexpected fullscreen jump: ${reversal}px`,
            );
            assert.ok(
              samples.some(
                ([, width]) => width > small + 10 && width < large - 10,
              ),
            );
            assert.ok(
              samples.every(
                ([, width]) => width >= small - 3 && width <= large + 3,
              ),
            );
          }
        }
        assert.equal(exited.at(-1)[2], 48);
        assert.ok(Math.abs(exited.at(-1)[1] - small) < 3);
        assert.equal(
          await app.evaluate(({BrowserWindow}) =>
            BrowserWindow.getAllWindows()[0].isFullScreen(),
          ),
          false,
        );
        console.log('Profile, compact editor and native fullscreen passed');
        assert.equal(
          await page.evaluate(() =>
            document.documentElement.style.getPropertyValue('--accent'),
          ),
          '#94e2d5',
        );
      }
    } finally {
      await app.close();
    }
  }
} finally {
  await rm(root, {recursive: true, force: true, maxRetries: 10});
}
