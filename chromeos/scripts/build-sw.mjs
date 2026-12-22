import {cp} from 'node:fs/promises';
/**
 * 把 `scripts/sw.template.js` 產成 `dist/sw.js`，並把建置產物清單塞進去。
 *
 * 為什麼要這一步：
 * Vite 給每個 chunk 的檔名都帶內容雜湊（`index-D-sMN2m1.js`），
 * service worker 沒辦法在執行期「猜」出建置當下有哪些檔案。
 * 如果只 precache `/` 和 `/index.html`，那離線時 HTML 出得來、
 * 但 JavaScript 全部 404——畫面就是一片空白，而且看起來像壞掉。
 *
 * 所以建置完之後掃 `dist/`，把 `.js` / `.css` / 圖示 / 字型全部列進
 * `PRECACHE_MANIFEST`，SW 安裝時一次抓齊。
 */
import {readdir, readFile, writeFile, stat} from 'node:fs/promises';
import {join, relative, sep} from 'node:path';

const DIST = new URL('../dist/', import.meta.url).pathname;
const TEMPLATE = new URL('./sw.template.js', import.meta.url).pathname;

/** 遞迴走訪 dist，回傳所有可 precache 的網址路徑。 */
async function walk(dir) {
  const out = [];
  for (const entry of await readdir(dir, {withFileTypes: true})) {
    const full = join(dir, entry.name);
    if (entry.isDirectory()) {
      // 書櫃的書籍檔不在 dist 裡（存在 IndexedDB），這裡只會看到 assets/icons/fonts。
      out.push(...(await walk(full)));
      continue;
    }
    const url = '/' + relative(DIST, full).split(sep).join('/');
    if (shouldPrecache(url)) out.push(url);
  }
  return out;
}

function shouldPrecache(url) {
  if (url === '/sw.js') return false; // SW 自己不能被自己 precache
  if (url === '/index.html' || url === '/manifest.webmanifest') return false; // 外殼已含
  if (url.startsWith('/icons/')) return true;
  if (url.startsWith('/fonts/')) return true;
  if (url.startsWith('/assets/')) return true;
  if (url.endsWith('.svg') || url.endsWith('.png') || url.endsWith('.ico'))
    return true;
  // 離線公式預覽
  if (url === '/tex-svg.js') return true;
  return false;
}

await cp(
  new URL('../../app/src/main/assets/dictionaries/', import.meta.url),
  join(DIST, 'dictionaries'),
  {recursive: true},
);
const files = (await walk(DIST)).sort();
const template = await readFile(TEMPLATE, 'utf8');
const out = template.replace(
  '__PRECACHE_MANIFEST__',
  JSON.stringify(files, null, 2),
);

if (out === template) {
  console.error(
    'build-sw: 樣板裡找不到 __PRECACHE_MANIFEST__，SW 會少 precache 一批檔案',
  );
  process.exit(1);
}

await writeFile(join(DIST, 'sw.js'), out);

// 順便檢查 dist 真的存在、而且不是空殼。
const indexPath = join(DIST, 'index.html');
const indexStat = await stat(indexPath);
if (indexStat.size < 200) {
  console.error('build-sw: dist/index.html 太小，建置可能沒完成');
  process.exit(1);
}

console.log(`build-sw: precache ${files.length} 個檔案 → dist/sw.js`);
for (const f of files) console.log(`  ${f}`);
