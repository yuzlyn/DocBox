// Render the same vector as the title bar, with a little more ink at small sizes.
import { chromium } from "playwright";
import { readFile, writeFile } from "node:fs/promises";

const asset = (extension) =>
  new URL("../public/docbox." + extension, import.meta.url);
const vector = await readFile(asset("svg"), "utf8");
const sizes = [16, 20, 24, 28, 32, 40, 48, 64, 96, 128, 256];
const browser = await chromium.launch();
try {
  const page = await browser.newPage();
  const render = async (size) => {
    const weight =
      size <= 20 ? 1.9 : size <= 32 ? 1.25 : size <= 48 ? 0.8 : 0.45;
    const svg = vector.replace(
      'stroke-width=".45"',
      'stroke-width="' + weight + '"',
    );
    await page.setViewportSize({ width: size, height: size });
    await page.setContent(
      "<style>body{margin:0}svg{display:block;width:100%;height:100%}</style>" +
        svg,
    );
    return page.screenshot({ omitBackground: true });
  };
  await writeFile(asset("png"), await render(512));

  // ICONDIR followed by one 16-byte ICONDIRENTRY per transparent PNG.
  const header = Buffer.alloc(6 + sizes.length * 16);
  header.writeUInt16LE(1, 2);
  header.writeUInt16LE(sizes.length, 4);
  const frames = [];
  let offset = header.length;
  for (const [i, size] of sizes.entries()) {
    const png = await render(size);
    const entry = 6 + i * 16;
    header[entry] = header[entry + 1] = size % 256;
    header.writeUInt16LE(1, entry + 4);
    header.writeUInt16LE(32, entry + 6);
    header.writeUInt32LE(png.length, entry + 8);
    header.writeUInt32LE(offset, entry + 12);
    frames.push(png);
    offset += png.length;
  }
  await writeFile(asset("ico"), Buffer.concat([header, ...frames]));
} finally {
  await browser.close();
}
