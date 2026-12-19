/**
 * 檢查更新。
 *
 * 榜樣是 Android 的 `data/update/{UpdateChecker,RemoteRelease,AppVersion}.kt`，
 * 連分類都刻意對齊：四種失敗不是為了顯示得更花俏，而是使用者的下一步不同 ——
 * 網路不通要檢查連線；被限流則什麼都不用做；沒有 release 與格式看不懂都屬於
 * 「作者那邊的事」，重試沒有意義。
 *
 * 這是整個 PWA 唯一會主動連網的地方，而且只在使用者按下「檢查更新」時執行：
 * 不在啟動、不在背景，請求裡也沒有任何本機資料。
 */

/** 與 `package.json` 的 version 同步。Android 從 `version.properties` 讀，這裡只能寫死。 */
export const APP_VERSION = '2.4.4';

/**
 * 專案版本頁。
 *
 * 網頁版裝不了 APK，所以「下載」一律開版本頁；API 在部分網路環境下連不上時，
 * 網頁版通常還開得了，失敗提示也用它當替代出口。
 */
export const PROJECT_RELEASES_URL = 'https://github.com/yuzlyn/DocBox/releases/latest';

/**
 * 用 `/releases/latest` 而不是列表：它會自動跳過 draft 與 prerelease，
 * 正好符合「只提示正式版」。
 */
const LATEST_RELEASE_ENDPOINT = 'https://api.github.com/repos/yuzlyn/DocBox/releases/latest';

/** Android 是 connect 6s + read 8s；瀏覽器分不出這兩段，合成一個 12s 的預算。 */
const TIMEOUT_MS = 12_000;

/** GitHub 的正常回應不到 100 KB；超過 1 MB 就是異常，不必解析。 */
const MAX_BODY_CHARS = 1_024 * 1_024;

// ---------------------------------------------------------------- 版本號

/**
 * 版本號的**可比較**形式。
 *
 * 為什麼不直接比字串：`2.1.10` 的字典序小於 `2.1.9`，但它其實更新——用字串
 * 比大小，遲早會在第十個修補版上誤報「已是最新」。
 *
 * 段數不固定，缺的段補 0：`2.1` 與 `2.1.0` 視為同一版，作者少寫一段不該被
 * 當成「有新版本」。預發布（`-test.1`）沿用 SemVer 的排序：同號時正式版大於
 * 預發布版，預發布之間逐段比、數字段小於字母段。
 */
export class AppVersion {
  readonly segments: readonly number[];

  /** 預發布標記（`-beta.1` 裡的 `beta.1`）；正式版為 null。 */
  readonly prerelease: string | null;

  constructor(segments: readonly number[], prerelease: string | null = null) {
    this.segments = segments;
    this.prerelease = prerelease;
  }

  compareTo(other: AppVersion): number {
    const size = Math.max(this.segments.length, other.segments.length);
    for (let index = 0; index < size; index += 1) {
      const mine = this.segments[index] ?? 0;
      const theirs = other.segments[index] ?? 0;
      if (mine !== theirs) return mine < theirs ? -1 : 1;
    }
    if (this.prerelease === null && other.prerelease === null) return 0;
    if (this.prerelease === null) return 1;
    if (other.prerelease === null) return -1;
    return comparePrerelease(this.prerelease, other.prerelease);
  }

  /**
   * 顯示用：去掉 `v` 前綴，只留數字段（與可選的預發布後綴）。
   *
   * 對話框要寫的是「最新版本 2.2.0」，不是「v2.2.0」——`v` 是 git tag 的語法。
   */
  toString(): string {
    const core = this.segments.join('.');
    return this.prerelease === null ? core : `${core}-${this.prerelease}`;
  }

  /**
   * 解析 `v2.1.2`、`2.1`、`2.1.2-beta.1` 這幾種寫法；其餘一律回 null。
   *
   * 寧可解析失敗也不要猜：`2.1.x`、`latest`、空字串若被硬塞成 0，比對結果會
   * 變成「已是最新」，使用者就再也看不到更新提示了。
   */
  static parse(raw: string | null | undefined): AppVersion | null {
    const trimmed = (raw ?? '').trim();
    if (!trimmed) return null;

    // 去掉 git tag 慣用的 v 前綴與 SemVer 的 build metadata（`+sha` 不參與比較）。
    const text = trimmed.replace(/^[vV]/, '').split('+')[0];
    if (!text) return null;

    const dash = text.indexOf('-');
    const core = dash < 0 ? text : text.slice(0, dash);
    // 與 Kotlin 的 `substringAfter('-', "")` 一致：只切第一個 `-`，後面的破折號
    // 留在預發布標記裡（比對時它是一個字母段）。
    const prerelease = dash < 0 ? '' : text.slice(dash + 1);

    const parts = core.split('.');
    // 四位以上不是這個專案的版本格式，當成解析失敗比亂比安全。
    if (parts.length > 4) return null;

    const segments: number[] = [];
    for (const part of parts) {
      // 長度上限擋住 `99999999999` 這種會溢位的輸入。
      if (!part || part.length > 6) return null;
      if (!/^\d+$/.test(part)) return null;
      segments.push(Number(part));
    }
    return new AppVersion(segments, prerelease ? prerelease : null);
  }
}

/** 預發布標記逐段比：數字段按數值比，數字段小於字母段（SemVer 的規則）。 */
function comparePrerelease(first: string, second: string): number {
  const left = first.split('.');
  const right = second.split('.');
  const size = Math.max(left.length, right.length);
  for (let index = 0; index < size; index += 1) {
    const a = left[index];
    if (a === undefined) return -1;
    const b = right[index];
    if (b === undefined) return 1;
    const aNumber = /^\d+$/.test(a) ? Number(a) : null;
    const bNumber = /^\d+$/.test(b) ? Number(b) : null;
    if (aNumber !== null && bNumber !== null) {
      if (aNumber !== bNumber) return aNumber < bNumber ? -1 : 1;
    } else if (aNumber !== null) {
      return -1;
    } else if (bNumber !== null) {
      return 1;
    } else if (a !== b) {
      return a < b ? -1 : 1;
    }
  }
  return 0;
}

// ---------------------------------------------------------------- 結果型別

/** 失敗原因。資料層只帶碼，句子在畫面層組。 */
export type UpdateError = 'network' | 'rateLimited' | 'noRelease' | 'malformed';

/** GitHub release 的最小投影：只留真的會用到的兩樣。 */
export interface RemoteRelease {
  readonly tag: string;
  readonly version: AppVersion;
  readonly pageUrl: string;
}

export type UpdateResult =
  | { readonly kind: 'available'; readonly release: RemoteRelease }
  | { readonly kind: 'upToDate' }
  | { readonly kind: 'failed'; readonly error: UpdateError };

/**
 * 從 GitHub 的 `/releases/latest` 回應取出需要的欄位。
 *
 * 任一必要欄位缺失就回 null——寧可顯示「版本資訊無法辨識」，也不要拿一個拼出來、
 * 可能指向錯誤頁面的連結讓使用者點。
 *
 * 與 Android 的差異：不解析 APK 附件。網頁版沒有東西可以覆蓋安裝，那個欄位
 * 在這邊只會變成一個永遠用不到的分支。
 */
export function parseRemoteRelease(payload: unknown): RemoteRelease | null {
  if (typeof payload !== 'object' || payload === null) return null;
  const root = payload as Record<string, unknown>;

  const tag = typeof root.tag_name === 'string' ? root.tag_name : null;
  if (!tag) return null;
  const version = AppVersion.parse(tag);
  if (!version) return null;

  // 只接受 https：更新入口是最不該留降級空間的一條路。
  const rawPage = root.html_url;
  const pageUrl =
    typeof rawPage === 'string' && rawPage.startsWith('https://') ? rawPage : null;
  if (!pageUrl) return null;

  return { tag, version, pageUrl };
}

// ---------------------------------------------------------------- 請求

type Fetched =
  | { readonly kind: 'payload'; readonly text: string }
  | { readonly kind: 'rateLimited' }
  | { readonly kind: 'missing' }
  | { readonly kind: 'unreachable' };

async function fetchLatest(): Promise<Fetched> {
  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), TIMEOUT_MS);
  try {
    const response = await fetch(LATEST_RELEASE_ENDPOINT, {
      method: 'GET',
      // `Accept` 在 CORS 安全清單內，不會觸發預檢；瀏覽器也不准設定 User-Agent，
      // 所以這裡沒有 Android 那一行（GitHub 對瀏覽器的匿名請求不會擋）。
      headers: { Accept: 'application/vnd.github+json' },
      signal: controller.signal,
      // 更新提示最怕拿到快取裡的舊答案。
      cache: 'no-store',
    });

    if (response.status === 200) {
      const text = await response.text();
      return text.length > MAX_BODY_CHARS
        ? { kind: 'unreachable' }
        : { kind: 'payload', text };
    }
    if (response.status === 404) return { kind: 'missing' };
    if (response.status === 429) return { kind: 'rateLimited' };
    // 403 有兩種：真的被限流（剩餘次數 0），或來源／權限被拒。兩者對使用者的
    // 建議不同，所以要看標頭再分類。瀏覽器沒把標頭暴露出來時當成連不上。
    if (response.status === 403) {
      return response.headers.get('x-ratelimit-remaining') === '0'
        ? { kind: 'rateLimited' }
        : { kind: 'unreachable' };
    }
    return { kind: 'unreachable' };
  } catch {
    // 斷網、DNS 失敗、被 CORS 擋、逾時 abort 都走到這裡；對使用者而言都是「連不上」。
    return { kind: 'unreachable' };
  } finally {
    window.clearTimeout(timer);
  }
}

/**
 * 向 GitHub 詢問最新 release，並與目前版本比較。
 *
 * 這個函式**不丟例外**：PWA 可能離線、可能被限流、GitHub 可能沒有 release，
 * 這些都是預期內的情況，通通收斂成 `failed`，呼叫端只需要看 `kind`。
 *
 * @param currentVersion 目前安裝的版本，例如 `2.2.0`。
 */
export async function checkForUpdate(currentVersion: string): Promise<UpdateResult> {
  // 本機版本讀不出來就沒得比；回 MALFORMED 比隨便當成 0.0.0 誠實。
  const installed = AppVersion.parse(currentVersion);
  if (!installed) return { kind: 'failed', error: 'malformed' };

  const fetched = await fetchLatest();
  if (fetched.kind === 'rateLimited') return { kind: 'failed', error: 'rateLimited' };
  if (fetched.kind === 'missing') return { kind: 'failed', error: 'noRelease' };
  if (fetched.kind === 'unreachable') return { kind: 'failed', error: 'network' };

  let payload: unknown;
  try {
    payload = JSON.parse(fetched.text) as unknown;
  } catch {
    return { kind: 'failed', error: 'malformed' };
  }

  const release = parseRemoteRelease(payload);
  if (!release) return { kind: 'failed', error: 'malformed' };

  return release.version.compareTo(installed) > 0
    ? { kind: 'available', release }
    : { kind: 'upToDate' };
}
