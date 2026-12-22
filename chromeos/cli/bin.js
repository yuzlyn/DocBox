#!/usr/bin/env node
/**
 * `docbox` 命令列入口。
 *
 * 用法（照 DSH 的形狀設計，因為使用者就是用 `dsh web` 的習慣來的）：
 *
 *   docbox             等於 `docbox web`
 *   docbox web         起本機伺服器並用瀏覽器打開
 *   docbox build       重建 dist/（含 service worker）
 *   docbox doctor      檢查環境：能不能開瀏覽器、dist 在不在、能不能離線
 *   docbox install     把 PWA 裝成桌面應用（產生啟動器項目）
 *   docbox version     版本
 *
 * 為什麼預設是 `web` 而不是顯示說明：這個 CLI 存在的唯一目的就是
 * 「輸入 docbox 就打開」。要說明請打 `docbox --help`。
 *
 * 為什麼不打包成單一 .exe / .AppImage：那樣會肥十倍（Electron）。
 * 這個 CLI 只是一支 200 行的 Node 腳本 + 已經建置好的靜態檔，
 * 加起來不到 10 MB，跟原生軟體同一量級。
 */
import {spawn} from 'node:child_process';
import {existsSync, readFileSync} from 'node:fs';
import {mkdir, readFile, writeFile} from 'node:fs/promises';
import {dirname, join, resolve} from 'node:path';
import {fileURLToPath} from 'node:url';
import {hasDisplay, openerName, openUrl} from './open-browser.js';
import {startServer} from './serve.js';

const HERE = dirname(fileURLToPath(import.meta.url));
const PACKAGE_ROOT = resolve(HERE, '..');
const DEFAULT_ROOT = join(PACKAGE_ROOT, 'dist');

// ── 輸出小工具 ────────────────────────────────────────────────────────
// CLI 的輸出就是它的介面。用顏色區分「資訊／成功／警告／錯誤」，
// 但尊重 NO_COLOR 與非 TTY（管線輸出時不該塞 ANSI 逃脫碼）。
const useColor = process.stdout.isTTY && !process.env.NO_COLOR;
const paint = code => text => (useColor ? `\x1b[${code}m${text}\x1b[0m` : text);
const bold = paint('1');
const dim = paint('2');
const cyan = paint('36');
const green = paint('32');
const yellow = paint('33');
const red = paint('31');

const log = (...args) => console.log(...args);
const info = msg => log(`${cyan('●')} ${msg}`);
const ok = msg => log(`${green('✓')} ${msg}`);
const warn = msg => log(`${yellow('!')} ${msg}`);
const fail = msg => log(`${red('✗')} ${msg}`);

// ── 參數解析 ──────────────────────────────────────────────────────────

/** 極簡 argv 解析。沒有依賴，行為也比較可預期。 */
function parseArgs(argv) {
  const out = {_: [], flags: {}};
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (!arg.startsWith('-')) {
      out._.push(arg);
      continue;
    }
    const key = arg.replace(/^--?/, '');
    // 支援 --key=value 與 --key value 兩種寫法。
    if (key.includes('=')) {
      const at = key.indexOf('=');
      out.flags[key.slice(0, at)] = key.slice(at + 1);
      continue;
    }
    const next = argv[i + 1];
    if (next !== undefined && !next.startsWith('-')) {
      out.flags[key] = next;
      i++;
    } else {
      out.flags[key] = true;
    }
  }
  return out;
}

function usage() {
  log(`
${bold('docbox')} — 文書匣子 PWA 的本機啟動器

${bold('用法')}
  docbox [web] [選項]        起伺服器並在瀏覽器打開（預設指令）
  docbox build               重新建置 dist/
  docbox doctor              檢查環境
  docbox install [選項]      一鍵設定：常駐服務 + 桌面捷徑
  docbox uninstall          移除服務與桌面捷徑
  docbox status             看目前裝了什麼
  docbox version             顯示版本

${bold('web 選項')}
  --port <port>        監聽埠，給 0 讓系統挑一個空閒的（預設 4477）
  --host <host>        綁定位址（預設 127.0.0.1；要讓手機連就給 0.0.0.0）
  --no-open            不要把瀏覽器打開
  --no-reuse           即使已經有實例在跑，也強制啟動新的
  --root <dir>         靜態檔根目錄（預設 dist/）
  --tls-cert <file>    PEM 憑證；需要 --tls-key。區域網路上要能安裝 PWA 就得用 HTTPS
  --tls-key <file>     PEM 私鑰

${bold('install 選項')}
  --port <port>        服務用的埠（預設 4477）
  --host <host>        服務綁定位址（預設 127.0.0.1）
  --no-service         不裝常駐服務
  --no-desktop         不建桌面捷徑

${bold('範例')}
  docbox                     本機打開
  docbox --port 0            自動挑空閒埠
  docbox --host 0.0.0.0      讓同網段裝置連進來
  docbox --no-open           只起伺服器（給 systemd 或 Docker 用）
`);
}

function version() {
  try {
    const pkg = JSON.parse(
      readFileSync(join(PACKAGE_ROOT, 'package.json'), 'utf8'),
    );
    return pkg.version ?? '0.0.0';
  } catch {
    return '0.0.0';
  }
}

// ── build ─────────────────────────────────────────────────────────────

async function commandBuild(flags) {
  const runner = existsSync(join(PACKAGE_ROOT, 'node_modules', '.bin', 'vite'));
  if (!runner) {
    fail('找不到 vite。請先在專案目錄執行 `npm install`。');
    return 1;
  }
  info('建置中…');
  const code = await new Promise(resolveSpawn => {
    const child = spawn('npm', ['run', 'build'], {
      cwd: PACKAGE_ROOT,
      stdio: 'inherit',
      shell: process.platform === 'win32',
    });
    child.on('exit', c => resolveSpawn(c ?? 1));
    child.on('error', () => resolveSpawn(1));
  });
  if (code !== 0) {
    fail('建置失敗。');
    return code;
  }
  ok('建置完成。');
  return 0;
}

// ── web ───────────────────────────────────────────────────────────────

/**
 * 問一個位址上是不是「已經有一個 DocBox 在跑」。
 *
 * 為什麼需要這個：使用者的實際用法是「輸入 docbox web，然後把視窗關掉，
 * 之後再輸入一次」。如果第一次的伺服器還活著（終端機沒關、或背景系統服務
 * 在跑），第二次啟動就會撞埠。與其報 EADDRINUSE 讓使用者困惑，
 * 不如直接把既有的那個打開——那才是他想要的結果。
 *
 * 判斷方式：抓 `/manifest.webmanifest` 並看 name 有沒有我們的名字。
 * 不用 `/`：任何 SPA 的 `/` 都長得差不多，會誤判成別的 App。
 */
async function probeExisting(host, port) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 600);
  try {
    const res = await fetch(`http://${host}:${port}/manifest.webmanifest`, {
      signal: controller.signal,
    });
    if (!res.ok) return false;
    const data = await res.json();
    return typeof data?.name === 'string' && data.name.includes('DocBox');
  } catch {
    return false;
  } finally {
    clearTimeout(timer);
  }
}

async function commandWeb(flags) {
  const root = flags.root ? resolve(String(flags.root)) : DEFAULT_ROOT;
  const host = flags.host ? String(flags.host) : '127.0.0.1';
  // 沒有給 --port 就用 4477（好記），但被佔用時自動往上找——
  // 「輸入 docbox 就該能用」不該因為一個埠被占就失敗。
  const wantedPort = flags.port !== undefined ? Number(flags.port) : 4477;

  let tls;
  if (flags['tls-cert'] || flags['tls-key']) {
    if (!flags['tls-cert'] || !flags['tls-key']) {
      fail('--tls-cert 與 --tls-key 必須成對使用。');
      return 1;
    }
    try {
      tls = {
        cert: await readFile(String(flags['tls-cert'])),
        key: await readFile(String(flags['tls-key'])),
      };
    } catch (error) {
      fail(`讀不到憑證：${error.message}`);
      return 1;
    }
  }

  /*
   * 已經有一個在跑？直接打開它就好。
   *
   * 這是「以後每次打開都可以這樣」的關鍵：第二次輸入 `docbox web` 時，
   * 不該再起一個伺服器，也不該報埠被佔用——直接把瀏覽器指向既有的那個。
   *
   * 但這條路徑**會讓 systemd 陷入無限重啟**（踩過）：
   * 服務啟動 → 發現別人在跑 → 印一句話 → 正常結束(status 0)
   * → Restart=always 認為它掛了 → 兩秒後再啟 → 又是同一個判斷…
   * 所以 `--no-open`（服務模式）時**不啟用**這個捷徑；
   * 服務要的是「我就是要佔住這個埠」，不是「幫你開瀏覽器」。
   */
  const reuseAllowed = !tls && !flags['no-reuse'] && !flags['no-open'];
  if (reuseAllowed && (await probeExisting('127.0.0.1', wantedPort))) {
    const existing = `http://127.0.0.1:${wantedPort}/`;
    ok(`已經在跑了：${bold(existing)}`);
    log(`  ${dim('（沿用既有的伺服器，不再啟動新的）')}`);
    if (flags['no-open']) {
      info('已略過自動開啟（--no-open）。');
    } else if (!hasDisplay()) {
      log(`  請手動打開：${bold(existing)}`);
    } else {
      const opened = await openUrl(existing);
      if (opened) ok('已開啟。');
      else log(`  請手動打開：${bold(existing)}`);
    }
    return 0;
  }

  // 自動選埠：從 wantedPort 往上試幾個。使用者沒指定時才這樣做；
  // 指定了就尊重，被占用直接報錯（否則 systemd 會以為起在別的埠）。
  const candidates =
    flags.port === undefined
      ? [wantedPort, wantedPort + 1, wantedPort + 2, 0]
      : [wantedPort];
  let started = null;
  let lastError = null;
  for (const port of candidates) {
    try {
      started = await startServer({root, host, port, tls});
      break;
    } catch (error) {
      lastError = error;
      if (error.code !== 'EADDRINUSE') break;
    }
  }

  if (!started) {
    fail(lastError?.message ?? '伺服器啟動失敗。');
    if (lastError?.code === 'EADDRINUSE') {
      warn(`埠 ${wantedPort} 已被占用。`);
      log(
        '  如果那是先前開著的 DocBox，關掉它，或用 `docbox --port 0` 換一個埠。',
      );
      log(
        '  （用 --no-open 跑服務時不會自動沿用既有實例，因為那會讓服務一直重啟。）',
      );
    }
    return 1;
  }

  const {server, port, url} = started;
  ok(`DocBox 已經跑起來了：${bold(url)}`);
  log(`  根目錄  ${dim(root)}`);
  log(
    `  綁定    ${dim(`${host}:${port}`)}${host === '127.0.0.1' ? dim('（只有本機能連）') : ''}`,
  );

  // 安裝提示：只有 http://127.0.0.1 或 https 才能註冊 Service Worker。
  // 用區網 IP + http 的話「離線」和「安裝」都不會成立，這件事要當場講。
  const isLoopback =
    host === '127.0.0.1' || host === 'localhost' || host === '::1';
  if (!tls && !isLoopback) {
    warn(
      '用 http + 非 localhost 開時，Service Worker 不會註冊：離線與「安裝為應用」都不可用。',
    );
    warn('要在區網上安裝，請給 --tls-cert / --tls-key，或改用 localhost。');
  }

  if (flags['no-open']) {
    info('已略過自動開啟（--no-open）。');
  } else if (!hasDisplay()) {
    warn(
      '這個環境沒有圖形介面（沒有 DISPLAY / 也不是 ChromeOS 容器），不會自動開瀏覽器。',
    );
    log(`  請手動打開：${bold(url)}`);
  } else {
    info(`用 ${openerName()} 開啟…`);
    const opened = await openUrl(url);
    if (opened) {
      ok('已送出開啟請求。');
    } else {
      warn('沒辦法自動開啟瀏覽器。');
      log(`  請手動打開：${bold(url)}`);
    }
  }

  log(`\n${dim('按 Ctrl+C 結束。')}\n`);

  // 優雅關閉：Ctrl+C 要能真的停掉，否則埠會卡著，
  // 下一次 `docbox` 就得往上找埠——使用者會覺得「怎麼越開越多個」。
  let closing = false;
  const shutdown = signal => {
    if (closing) return;
    closing = true;
    log(`\n${dim(`收到 ${signal}，關閉中…`)}`);
    server.close(() => process.exit(0));
    // 有連線還掛著時 close() 不會回呼，補一個保險。
    setTimeout(() => process.exit(0), 2000).unref();
  };
  process.on('SIGINT', () => shutdown('SIGINT'));
  process.on('SIGTERM', () => shutdown('SIGTERM'));

  // 一直活著直到被關掉。
  await new Promise(() => {});
  return 0;
}

// ── doctor ────────────────────────────────────────────────────────────

async function commandDoctor(flags) {
  const root = flags.root ? resolve(String(flags.root)) : DEFAULT_ROOT;
  let problems = 0;

  log(`\n${bold('DocBox 環境檢查')}\n`);

  // Node 版本：用到了 `node:fs/promises` 的現代 API 與 top-level await。
  const major = Number(process.versions.node.split('.')[0]);
  if (major >= 20) ok(`Node ${process.versions.node}`);
  else {
    fail(`Node ${process.versions.node} 太舊（需要 ≥ 20）`);
    problems++;
  }

  log(`  平台 ${dim(`${process.platform} ${process.arch}`)}`);

  // 靜態檔
  const index = join(root, 'index.html');
  const sw = join(root, 'sw.js');
  const manifest = join(root, 'manifest.webmanifest');
  if (existsSync(index)) ok(`dist/ 就緒 ${dim(root)}`);
  else {
    fail(`找不到 ${index}`);
    log('    → 先執行 `docbox build`');
    problems++;
  }
  // sw.js 是最容易「建置完卻忘了產生」的一個，單獨檢查。
  if (existsSync(sw)) ok('service worker 存在');
  else {
    fail('缺少 sw.js（離線與安裝都會失效）');
    log('    → 執行 `npm run build`（它會接 `scripts/build-sw.mjs`）');
    problems++;
  }
  if (existsSync(manifest)) ok('manifest 存在');
  else {
    fail('缺少 manifest.webmanifest');
    problems++;
  }

  // 瀏覽器
  if (hasDisplay()) {
    ok(`可以開瀏覽器（${openerName()}）`);
  } else {
    warn('沒有圖形介面，`docbox` 只會起伺服器，不會自動開瀏覽器');
  }

  // 埠
  try {
    const probe = await startServer({root, host: '127.0.0.1', port: 0});
    await new Promise(r => probe.server.close(r));
    ok('可以綁定本機埠');
  } catch (error) {
    fail(`綁定失敗：${error.message}`);
    problems++;
  }

  log('');
  if (problems === 0) ok('一切就緒。直接輸入 `docbox`。');
  else fail(`${problems} 個問題待處理。`);
  return problems === 0 ? 0 : 1;
}

// ── install ───────────────────────────────────────────────────────────

/**
 * 產生桌面啟動器項目。
 *
 * 只做「本機 Linux 桌面」這一種，而且只寫使用者目錄、不需要 root。
 * ChromeOS 的 Linux 容器裡這一步意義不大（那邊的啟動器是主系統管的），
 * 所以要特別提醒使用者：PWA 的「安裝」是瀏覽器自己的動作，
 * 不是寫一個 .desktop 就算裝好。
 */
/**
 * 一鍵設定：常駐服務 + 桌面捷徑。
 *
 * 這是「傻瓜式」的核心：使用者只要跑一次，之後**不需要記任何指令**。
 * 裝完之後有兩條路可以打開：
 *   1. 應用程式選單點「文書匣子」（桌面捷徑）
 *   2. 直接在瀏覽器輸入 http://127.0.0.1:4477/
 * 兩條都不需要終端機。
 */
async function commandInstall(flags) {
  const port = Number(flags.port ?? 4477);
  const host = String(flags.host ?? '127.0.0.1');
  const launcher = join(process.env.HOME ?? '', '.local/bin/docbox');
  const iconSource = join(PACKAGE_ROOT, 'public/icons/icon-512.png');

  if (process.platform !== 'linux') {
    warn('這個子指令目前只支援 Linux。');
    log('  macOS / Windows 請改用 `docbox web`，或瀏覽器的「安裝應用程式」。');
    return 1;
  }

  log(`\n${bold('設定 DocBox')}\n`);

  // ── 1. 常駐服務 ────────────────────────────────────────────────────
  const {systemdAvailable, installService, installDesktop} =
    await import('./install-service.js').then(async serviceMod => ({
      systemdAvailable: serviceMod.systemdAvailable,
      installService: serviceMod.installService,
      installDesktop: (await import('./install-desktop.js')).installDesktop,
    }));

  if (flags['no-service']) {
    info('跳過常駐服務（--no-service）。');
  } else if (!systemdAvailable()) {
    warn('這個環境沒有 systemd --user，無法設定常駐服務。');
    log(`  之後請手動執行 ${bold('docbox web')} 啟動。`);
  } else {
    if (!existsSync(launcher)) {
      fail(`找不到 ${launcher}。請先執行 ./install.sh 建立全域指令。`);
      return 1;
    }
    info(`設定常駐服務（埠 ${port}，綁 ${host}）…`);
    const result = await installService({launcher, port, host});
    if (result.ok) {
      ok(`服務已啟用，之後開機自動啟動（${result.path}）`);
    } else {
      fail(`服務設定失敗：${result.reason}`);
      if (result.detail) log(dim(result.detail.slice(0, 300)));
      // 服務失敗不該擋住桌面捷徑，繼續往下。
    }
  }

  // ── 2. 桌面捷徑 ────────────────────────────────────────────────────
  if (flags['no-desktop']) {
    info('跳過桌面捷徑（--no-desktop）。');
  } else {
    info('建立桌面捷徑…');
    const desktop = await installDesktop({launcher, port, iconSource});
    ok(`已加入應用程式選單（${desktop.entry}）`);
    if (desktop.mode === 'app-window') {
      log(dim('  點它會用無網址列的模式開啟，看起來和原生應用一樣。'));
    }
  }

  // ── 3. 告訴使用者怎麼用 ────────────────────────────────────────────
  log(`\n${bold('完成。之後這樣打開：')}\n`);
  log(`  ① 應用程式選單 → ${bold('文書匣子')}`);
  log(`  ② 或瀏覽器輸入 ${bold(`http://127.0.0.1:${port}/`)}`);
  log(`  ③ 或終端機輸入 ${bold('docbox web')}（已開著就直接開，不會重啟）`);
  log('');
  log(dim(`  服務狀態： systemctl --user status docbox-pwa`));
  log(dim(`  服務日誌： journalctl --user -u docbox-pwa -f`));
  log('');

  // 提醒：要裝成「真正的 PWA」（離線可用、獨立視窗），
  // 還是得在瀏覽器裡點一次安裝。這件事 CLI 做不到。
  if (host !== '127.0.0.1' && host !== 'localhost') {
    warn(`綁 ${host} 時，瀏覽器會用非 localhost 存取，Service Worker 不註冊。`);
    log('  想「離線可用」請改用 localhost（但那樣只有本機能連）。');
    log('');
  }
  log(dim('  要變成「可安裝的 PWA」，請在瀏覽器點網址列的安裝圖示。'));
  log('');
  return 0;
}

async function commandUninstall(flags) {
  const {uninstallService} = await import('./install-service.js');
  const {uninstallDesktop} = await import('./install-desktop.js');
  log('');
  const svc = await uninstallService();
  if (svc.ok) ok('常駐服務已移除');
  else warn('沒有可移除的服務（或環境不支援）');
  const desk = await uninstallDesktop();
  if (desk.ok) ok('桌面捷徑已移除');
  log('');
  log(dim(`  全域指令仍在： rm ~/.local/bin/docbox`));
  log(dim(`  專案檔案仍在，刪除目錄即可。`));
  log('');
  return 0;
}

async function commandStatus() {
  const {serviceStatus} = await import('./install-service.js');
  const {desktopStatus} = await import('./install-desktop.js');
  const svc = serviceStatus();
  const desk = desktopStatus();
  const launcher = join(process.env.HOME ?? '', '.local/bin/docbox');

  log(`\n${bold('DocBox 狀態')}\n`);
  log(
    `  全域指令  ${existsSync(launcher) ? green('✓') + ' ' + launcher : red('✗') + ' 未安裝'}`,
  );
  if (svc.available) {
    const active = svc.active === 'active';
    // systemctl is-active 在「沒裝」時輸出 `inactive` 或 `failed`，
    // 但也可能什麼都不輸出——所以要給一個合理的退路，不能印空白。
    const state = svc.active && svc.active !== '' ? svc.active : '未安裝';
    log(
      `  常駐服務  ${active ? green('✓') + ' 執行中' : red('✗') + ' ' + state}${svc.enabled === 'enabled' ? dim('（開機自啟）') : ''}`,
    );
  } else {
    log(`  常駐服務  ${dim('此環境不支援 systemd --user')}`);
  }
  log(
    `  桌面捷徑  ${desk.installed ? green('✓') + ' ' + desk.entry : red('✗') + ' 未建立'}`,
  );
  log('');
  return 0;
}

// ── 主流程 ────────────────────────────────────────────────────────────

async function main() {
  const argv = process.argv.slice(2);
  const {_, flags} = parseArgs(argv);
  const command = _[0] ?? 'web';

  if (flags.help || command === 'help' || flags.h) {
    usage();
    return 0;
  }
  if (flags.version || command === 'version' || command === '-v') {
    log(version());
    return 0;
  }

  switch (command) {
    case 'web':
    case 'start':
    case 'dev':
      return commandWeb(flags);
    case 'build':
      return commandBuild(flags);
    case 'doctor':
    case 'check':
      return commandDoctor(flags);
    case 'install':
      return commandInstall(flags);
    case 'uninstall':
      return commandUninstall(flags);
    case 'status':
      return commandStatus();
    default:
      fail(`不認得的指令：${command}`);
      usage();
      return 1;
  }
}

main()
  .then(code => {
    // `web` 會一直掛著，不會走到這裡；其餘指令正常結束。
    if (typeof code === 'number' && code !== 0) process.exit(code);
  })
  .catch(error => {
    fail(error?.stack ?? String(error));
    process.exit(1);
  });
