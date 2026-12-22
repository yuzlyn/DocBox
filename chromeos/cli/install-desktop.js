/**
 * 自动建立桌面快捷方式（XDG .desktop）。
 *
 * 目标：装完之后**应用程式选单里就有「文書匣子」**，点一下就用浏览器打开，
 * 不需要记 `docbox web`。
 *
 * 为什么用 .desktop 而不是打包成 AppImage：
 * - 一个 .desktop 只有 1 KB，AppImage 会多几百 MB
 * - 它就是一个「用浏览器打开这个网址」的捷径，本质和 PWA 一致
 *
 * 两个细节：
 * 1. `Exec` 里**不能**写 `~` 或环境变数 —— .desktop 规范不展开它们，
 *    必须写绝对路径。
 * 2. `Icon` 要给绝对路径。只写名字的话要靠图标主题索引，
 *    使用者目录下的自订图标常常索引不到。
 */
import {existsSync} from 'node:fs';
import {mkdir, writeFile, copyFile, rm} from 'node:fs/promises';
import {homedir} from 'node:os';
import {join} from 'node:path';

const APP_ID = 'docbox-pwa';

function dataDir() {
  const xdg = process.env.XDG_DATA_HOME;
  return xdg && xdg.trim() ? xdg : join(homedir(), '.local', 'share');
}

export function desktopPaths() {
  const data = dataDir();
  return {
    entry: join(data, 'applications', `${APP_ID}.desktop`),
    icon: join(data, 'icons', 'hicolor', '512x512', 'apps', `${APP_ID}.png`),
  };
}

/**
 * 产生 .desktop 内容。
 *
 * `Exec` 指向 `~/.local/bin/docbox`，它是 launcher（会自己找 node）。
 * 直接指 node 也可以，但那样就写死了一个 Node 版本。
 */
export function desktopEntry({launcher, port = 4477}) {
  return `[Desktop Entry]
Type=Application
Version=1.0
Name=文書匣子 DocBox
Name[en]=DocBox
GenericName=Markdown Notes
Comment=Markdown 筆記與書籍閱讀器
Comment[en]=Markdown notes and book reader
Exec=${launcher} web --port ${port}
Icon=${desktopPaths().icon}
Terminal=false
Categories=Office;Utility;
Keywords=markdown;notes;notebook;
StartupNotify=false
`;
}

/**
 * 尝试把同一台机器上的浏览器找出来，让快捷方式**直接开视窗**而不是开分页。
 *
 * 有 Chrome/Chromium 就加 `--app=`，那样没有网址列，看起来就是原生应用。
 * 找不到就退回 launcher 自己用 xdg-open，那会开成普通分页。
 */
function detectBrowserCommand(launcher, port) {
  if (existsSync('/opt/google/cros-containers/bin/garcon')) return null;
  const candidates = [
    'google-chrome-stable',
    'google-chrome',
    'chromium',
    'chromium-browser',
    'microsoft-edge',
  ];
  for (const bin of candidates) {
    const found = ['/usr/bin', '/usr/local/bin', '/opt/google/chrome'].some(
      dir => existsSync(join(dir, bin)),
    );
    if (found) {
      for (const dir of ['/usr/bin', '/usr/local/bin', '/opt/google/chrome']) {
        const full = join(dir, bin);
        if (existsSync(full)) {
          return `${full} --app=http://127.0.0.1:${port}/ --class=DocBox --no-first-run`;
        }
      }
    }
  }
  return null;
}

export async function installDesktop({launcher, port = 4477, iconSource}) {
  const paths = desktopPaths();
  await mkdir(join(paths.entry, '..'), {recursive: true});
  await mkdir(join(paths.icon, '..'), {recursive: true});

  // 图标：优先用专案里的 512px PNG。
  let iconOk = false;
  if (iconSource && existsSync(iconSource)) {
    await copyFile(iconSource, paths.icon);
    iconOk = true;
  }

  // 有本机浏览器就用 --app 模式（无网址列），否则交给 launcher。
  const browserCmd = detectBrowserCommand(launcher, port);
  const exec = browserCmd ?? `${launcher} web --port ${port}`;

  const content = desktopEntry({launcher, port}).replace(
    /^Exec=.*$/m,
    `Exec=${exec}`,
  );
  await writeFile(paths.entry, content, 'utf8');

  return {
    ok: true,
    entry: paths.entry,
    icon: iconOk ? paths.icon : null,
    mode: browserCmd ? 'app-window' : 'browser-tab',
  };
}

export async function uninstallDesktop() {
  const paths = desktopPaths();
  await rm(paths.entry, {force: true});
  await rm(paths.icon, {force: true});
  return {ok: true};
}

export function desktopStatus() {
  const paths = desktopPaths();
  return {
    installed: existsSync(paths.entry),
    entry: paths.entry,
    icon: existsSync(paths.icon),
  };
}
