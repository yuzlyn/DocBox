import assert from 'node:assert/strict';
import JSZip from 'jszip';
import {createServer} from 'vite';

const server = await createServer({server: {middlewareMode: true, hmr: false}});
try {
  const {detectFormat, readZipDirectory} =
    await server.ssrLoadModule('/src/data/books.ts');
  const archive = new JSZip();
  archive.file('META-INF/container.xml', '<container/>');
  archive.file('章節/第一章.xhtml', '測試');
  for (const compression of ['DEFLATE', 'STORE']) {
    const bytes = await archive.generateAsync({
      type: 'uint8array',
      streamFiles: true,
      compression,
    });
    assert.equal(await detectFormat('test.epub', bytes), 'epub');
    assert.equal(await detectFormat('test.bin', bytes), 'epub');
    const zip = await readZipDirectory(bytes);
    assert.equal(await zip.file('章節/第一章.xhtml').async('string'), '測試');
    await assert.rejects(detectFormat('test.epub', bytes.slice(0, -22)), {
      code: 'notEpub',
    });
  }
  await assert.rejects(detectFormat('test.epub', new Uint8Array(6)), {
    code: 'fileTooSmall',
  });
  console.log('OK EPUB, Unicode, ZIP data descriptors and truncated files');
  const {parseDictionaryText} = await server.ssrLoadModule(
    '/src/data/dictionary.ts',
  );
  const csv = '# name: Test\r\n"a,b","one\r\n""two"""\r\nc,three,four';
  const parsed = parseDictionaryText(csv);
  assert.equal(parsed.name, 'Test');
  assert.deepEqual(parsed.entries, [
    {headword: 'a,b', definition: 'one\r\n"two"'},
    {headword: 'c', definition: 'three,four'},
  ]);
  assert.throws(() => parseDictionaryText(csv, 'demo.csv', 1), {
    code: 'too-large',
  });
  assert.equal(
    parseDictionaryText('apple, n. 蘋果, 蘋果樹').entries[0].definition,
    'n. 蘋果, 蘋果樹',
  );
  assert.equal(
    parseDictionaryText('key\tleft, right').entries[0].definition,
    'left, right',
  );
  const {recordStat, snapshot, clearStats} =
    await server.ssrLoadModule('/src/data/stats.ts');
  const values = new Map();
  globalThis.window = {
    localStorage: {
      getItem: key => values.get(key),
      setItem: (key, value) => values.set(key, value),
      removeItem: key => values.delete(key),
    },
  };
  recordStat('r', 'key', 'Old', 60);
  const before = snapshot();
  recordStat('r', 'key', 'New', 120);
  recordStat('e', 'note', 'Note', 2);
  recordStat('r', 'key', 'Invalid', NaN);
  const after = snapshot();
  assert.equal(before.totals(7).readSeconds, 60);
  assert.equal(after.totals(7).readSeconds, 180);
  assert.equal(after.ranking(7, 'r')[0].name, 'New');
  assert.equal(after.activity(7)[0].score, 5);
  values.set('docbox.stats', '2099-12-31\tr\t5\tfuture\tLater');
  recordStat('e', 'today', 'Earlier', 1);
  assert.equal(
    values.get('docbox.stats').split('\n')[0].split('\t')[3],
    'today',
  );
  clearStats();
  assert.equal(snapshot().isEmpty(7), true);
  assert.equal(after.isEmpty(7), false);
  console.log('OK dictionary CSV, TSV and statistics');
} finally {
  delete globalThis.window;
  await server.close();
}
