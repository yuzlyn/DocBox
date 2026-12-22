/**
 * 自動安装常驻服务（systemd --user）。
 *
 * 目标：用户执行一次 `docbox install` 之后，**开机就自动跑着**，
 * 之后任何时候打开浏览器就能用，不需要再记任何命令。
 *
 * 为什么是 systemd --user 而不是 system：
 * - 不需要 root
 * - 用户登录就启动，登出就停（符合「个人应用」的定位）
 * - ChromeOS 的 Linux 容器里，`Linger=yes` 能让它跨重登录存活
 *
 * 为什么不做成开机自启的 .desktop（XDG autostart）：
 * systemd 有 Restart=always、有日志（journalctl）、能 systemctl status，
 * 这些 autostart 都没有。出问题时能查比什么都重要。
 */
import {execFileSync} from 'node:child_process';
import {existsSync} from 'node:fs';
import {mkdir, writeFile, rm} from 'node:fs/promises';
import {homedir} from 'node:os';
import {join} from 'node:path';

const UNIT_NAME = 'docbox-pwa.service';

function run(cmd, args) {
  try {
    return {
      ok: true,
      out: execFileSync(cmd, args, {encoding: 'utf8', stdio: 'pipe'}).trim(),
    };
  } catch (error) {
    return {
      ok: false,
      out: '',
      err: error.stderr?.toString?.() ?? error.message,
    };
  }
}

/** 这个环境能不能用 systemd --user。 */
export function systemdAvailable() {
  if (process.platform !== 'linux') return false;
  if (!existsSync('/run/systemd/system')) return false;
  return run('systemctl', ['--user', 'list-units']).ok;
}

function unitDir() {
  const xdg = process.env.XDG_CONFIG_HOME;
  const base = xdg && xdg.trim() ? xdg : join(homedir(), '.config');
  return join(base, 'systemd', 'user');
}

/**
 * 产生 unit 文件内容。
 *
 * 几个关键选择：
 * - `ExecStart` 用绝对路径的 `~/.local/bin/docbox`：不依赖 PATH，
 *   systemd 的环境非常干净，找不到 nvm 那些东西。
 * - `--no-open`：服务没有图形界面，硬开浏览器会卡住。
 * - `Restart=always` + `RestartSec=2`：挂了自动起。
 */
export function unitContent({launcher, port = 4477, host = '127.0.0.1'}) {
  return `[Unit]
Description=DocBox PWA（文書匣子）
After=network.target

[Service]
Type=simple
WorkingDirectory=${process.cwd()}
ExecStart=${launcher} web --no-open --port ${port} --host ${host}
Restart=always
RestartSec=2
# KillMode=control-group 很重要：Node 會 fork 子行程（未來若加 Worker 也是），
# 預設只殺主行程的話，舊的子行程會繼續佔著埠，新行程起不來。
KillMode=control-group
# SIGTERM 給 CLI 一點時間跑它的優雅關閉（server.close）。
TimeoutStopSec=10
# 日志走 journald，用 journalctl --user -u ${UNIT_NAME} -f 看
StandardOutput=journal
StandardError=journal

[Install]
WantedBy=default.target
`;
}

export async function installService({
  launcher,
  port = 4477,
  host = '127.0.0.1',
}) {
  if (!systemdAvailable()) {
    return {ok: false, reason: 'no-systemd'};
  }
  const dir = unitDir();
  await mkdir(dir, {recursive: true});
  const path = join(dir, UNIT_NAME);
  await writeFile(path, unitContent({launcher, port, host}), 'utf8');

  run('systemctl', ['--user', 'daemon-reload']);

  /*
   * 先 `enable` 設定開機自啟，再 `restart`。
   *
   * 不能只 `enable --now`：如果服務**已經在跑**，`--now` 等於什麼都不做，
   * 舊行程（可能是從別的目錄啟動的、或舊版的程式）會繼續佔著埠。
   * 踩過一次：在 A 目錄安裝過，之後在 B 目錄再裝，服務還是服務 A 的檔案，
   * 而 A 已經被刪掉 → 每個請求都 500。
   */
  const enabled = run('systemctl', ['--user', 'enable', UNIT_NAME]);
  if (!enabled.ok) {
    return {ok: false, reason: 'enable-failed', detail: enabled.err};
  }
  const restarted = run('systemctl', ['--user', 'restart', UNIT_NAME]);
  if (!restarted.ok) {
    return {ok: false, reason: 'restart-failed', detail: restarted.err};
  }

  // 等它真的 listening，再回报成功。只报「已启用」而不验证，
  // 等于把问题丢给使用者。
  for (let i = 0; i < 20; i++) {
    const probe = run('systemctl', ['--user', 'is-active', UNIT_NAME]);
    if (probe.out === 'active') {
      return {ok: true, path, port};
    }
    await new Promise(r => setTimeout(r, 250));
  }
  return {
    ok: false,
    reason: 'not-active',
    detail: run('systemctl', ['--user', 'status', UNIT_NAME, '--no-pager']).out,
  };
}

export async function uninstallService() {
  if (!systemdAvailable()) return {ok: false, reason: 'no-systemd'};
  run('systemctl', ['--user', 'disable', '--now', UNIT_NAME]);
  const path = join(unitDir(), UNIT_NAME);
  if (existsSync(path)) await rm(path, {force: true});
  run('systemctl', ['--user', 'daemon-reload']);
  return {ok: true};
}

export function serviceStatus() {
  if (!systemdAvailable()) return {available: false, active: false};
  const active = run('systemctl', ['--user', 'is-active', UNIT_NAME]).out;
  const enabled = run('systemctl', ['--user', 'is-enabled', UNIT_NAME]).out;
  return {available: true, active, enabled, unit: UNIT_NAME};
}

export {UNIT_NAME};
