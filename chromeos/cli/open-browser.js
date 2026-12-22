/**
 * 把 URL 交給「真正的瀏覽器」。
 *
 * 這一段是整個 CLI 最不像程式碼、卻最關鍵的部分。不同環境差很多：
 *
 * - **ChromeOS 的 Linux 容器（Crostini）**：容器裡沒有瀏覽器，URL 要交給
 *   `garcon --client --url`，由它在主系統的 Chrome 開啟。環境變數 `BROWSER`
 *   通常已經指向 `/usr/bin/garcon-url-handler`，但那是個 shell wrapper，
 *   失敗時會靜默——所以我們自己直接叫 garcon，比較好判斷成功與否。
 * - **一般 Linux 桌面**：`xdg-open` 就對了。
 * - **macOS / Windows**：`open` / `start`。
 * - **WSL**：沒有原生瀏覽器，用 `wslview` 或 `powershell.exe` 叫 Windows 那側。
 * - **遠端 / 無桌面（SSH、CI、伺服器）**：沒有任何 GUI，硬開只會卡住。
 *   这时候**不要**試，直接告訴使用者網址，讓他自己複製。
 *
 * 「靜默失敗」是這裡最糟的結果：使用者看到 `docbox web` 跑起來了、
 * 卻沒有瀏覽器打開，會以為程式壞了。所以每一條路徑都要能回報「我試了沒成功」。
 */
import {spawn} from 'node:child_process';
import {existsSync} from 'node:fs';

const isChromeOS = () =>
  existsSync('/opt/google/cros-containers/bin/garcon') ||
  existsSync('/dev/.cros_milestone') ||
  !!process.env.CROSTINI;

const isWSL = () =>
  !!process.env.WSL_DISTRO_NAME ||
  existsSync('/proc/sys/fs/binfmt_misc/WSLInterop');

/** 有沒有「可以真的開視窗」的環境。沒有就不要試。 */
export function hasDisplay() {
  if (process.platform === 'darwin' || process.platform === 'win32')
    return true;
  // ChromeOS 容器：只要 garcon 在，就能把 URL 送給主系統，
  // 不需要 X11/Wayland——這正是它跟一般 headless 容器不同的地方。
  if (isChromeOS()) return true;
  if (isWSL()) return true;
  return !!(process.env.DISPLAY || process.env.WAYLAND_DISPLAY);
}

/** 這個環境建議用什麼方式開。只做判斷，不執行——給訊息用。 */
export function openerName() {
  if (process.platform === 'darwin') return 'open';
  if (process.platform === 'win32') return 'start';
  if (isChromeOS()) return 'garcon（交給 ChromeOS 主系統的 Chrome）';
  if (isWSL()) return 'wslview';
  if (existsSync('/usr/bin/xdg-open')) return 'xdg-open';
  return '無';
}

function run(cmd, args) {
  return new Promise(resolve => {
    let settled = false;
    const done = ok => {
      if (settled) return;
      settled = true;
      resolve(ok);
    };
    let child;
    try {
      child = spawn(cmd, args, {stdio: 'ignore', detached: true});
    } catch {
      done(false);
      return;
    }
    child.on('error', () => done(false));
    child.on('exit', code => done(code === 0));
    // 有些 launcher 會一直活著（例如 xdg-open 轉手給瀏覽器後不退出），
    // 所以給一個上限；只要沒立刻報錯就當它成功。
    setTimeout(() => done(true), 1200);
    child.unref?.();
  });
}

/**
 * 嘗試開啟 URL。回傳 true 代表「交出去了」，不代表瀏覽器真的畫出來了
 * ——那件事我們無從得知，也不該假裝知道。
 */
export async function openUrl(url) {
  if (process.platform === 'darwin') return run('open', [url]);
  if (process.platform === 'win32') return run('cmd', ['/c', 'start', '', url]);

  if (isChromeOS()) {
    // 直接叫 garcon，不經 xdg-open：多一層 wrapper 就多一個靜默失敗點。
    const ok = await run('/opt/google/cros-containers/bin/garcon', [
      '--client',
      '--url',
      url,
    ]);
    if (ok) return true;
    // garcon 不在預期位置時，退回 BROWSER 或 xdg-open。
  }

  if (isWSL()) {
    if (await run('wslview', [url])) return true;
  }

  if (existsSync('/usr/bin/xdg-open')) {
    if (await run('/usr/bin/xdg-open', [url])) return true;
  }

  // 最後手段：環境變數 BROWSER（有些系統會指到自訂 launcher）。
  const browser = process.env.BROWSER;
  if (browser) {
    const [cmd, ...rest] = browser.split(/\s+/);
    if (await run(cmd, [...rest, url])) return true;
  }

  return false;
}
