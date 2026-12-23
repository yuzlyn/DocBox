// Shared by desktop-port and chromeos-port. Check JSX, not comments or strings.
import {parsers} from 'prettier/plugins/typescript';
import {readFileSync, existsSync, readdirSync} from 'node:fs';
import assert from 'node:assert/strict';
const read = file => readFileSync('src/' + file, 'utf8');
const desktop = existsSync('src/Pages.tsx');
const [settings, reader, pdf, shelf] = desktop
  ? ['Preferences.tsx', 'Pages.tsx', 'Pages.tsx', 'Pages.tsx']
  : [
      'screens/SettingsScreen.tsx',
      'screens/ReaderScreen.tsx',
      'screens/PdfScreen.tsx',
      'screens/LibraryScreen.tsx',
    ];
const parsed = new Map();
function tags(file) {
  if (parsed.has(file)) return parsed.get(file);
  const source = read(file);
  const tree = parsers.typescript.parse(source, {filepath: file});
  const tags = [];
  function visit(node) {
    if (!node || typeof node !== 'object') return;
    if (node.type === 'JSXOpeningElement')
      tags.push({
        name: source.slice(...node.name.range),
        props: new Set(node.attributes.map(p => p.name?.name)),
      });
    for (const child of Object.values(node))
      if (Array.isArray(child)) child.forEach(visit);
      else if (child?.type) visit(child);
  }
  visit(tree);
  parsed.set(file, tags);
  return tags;
}
for (const file of new Set([settings, reader, pdf])) {
  const controls = tags(file).filter(t => t.name === 'ReadingOptions');
  assert.ok(
    controls.length >= (reader === pdf && file === reader ? 2 : 1),
    `${file} must reuse ReadingOptions`,
  );
  if (file !== reader || file === pdf)
    assert.ok(
      controls.some(t => t.props.has('pdf')),
      `${file} must expose the PDF controls`,
    );
}
assert.ok(
  tags(pdf).some(t => t.name === 'PdfPages'),
  'Use PdfPages for PDF navigation',
);
const region = tags(shelf).find(t => t.props.has('data-shelf'));
assert.ok(region?.props.has('key'), 'Key the folder transition by shelf');
if (desktop)
  assert.ok(
    region.name === 'motion.div' &&
      region.props.has('animate') &&
      region.props.has('initial') &&
      read(shelf).includes('useReducedMotion('),
    'Animate folder changes with Motion',
  );
else
  assert.match(
    read('screens/library.css'),
    /prefers-reduced-motion:\s*no-preference\)\s*\{\s*\.library-scroll\s*\{[^}]*animation:/,
    'Animate folder changes unless reduced motion is requested',
  );
for (const file of readdirSync('src', {recursive: true}))
  if (
    /\.tsx?$/.test(file) &&
    file !== 'pdf/loadPdf.ts' &&
    file !== 'pdf\\loadPdf.ts'
  )
    assert.doesNotMatch(
      read(file),
      /import\(['"]pdfjs-dist['"]\)/,
      'Route PDF.js loading through loadPdf',
    );
