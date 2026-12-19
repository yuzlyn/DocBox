/**
 * 統計紀錄檔。
 *
 * 榜樣是 Android 版的 `data/stats/StatsLog.kt` + `StatsStore.kt`：一行一筆，
 * TAB 分隔的 `day \t kind \t value \t key \t name`，寫進 `localStorage['docbox.stats']`。
 *
 * 為什麼是「追加一行」而不是每次重寫 JSON：這個檔每次翻頁、每次存檔都會動，
 * 重寫整份等於每次都序列化全部歷史；追加一行只有幾十 bytes，而且——
 * 這點在行動端最要緊——寫到一半被砍掉，最多損失最後一行，前面的紀錄都還在。
 *
 * 為什麼仍然要 prune：追加久了檔案會長到幾十萬行。400 天前的資料統計頁
 * 根本看不到（最長的範圍是 365 天），留著只是讓讀取變慢，所以每次寫入時順手鋸掉。
 */

export type StatKind = 'r' | 'o' | 'e';

export interface StatTotals {
  readSeconds: number;
  booksRead: number;
  docsOpened: number;
  docsEdited: number;
  editCount: number;
}

export interface StatDay {
  day: string;
  score: number;
}

export interface StatSnapshot {
  totals(days: number): StatTotals;
  ranking(
    days: number,
    kind: 'r' | 'e',
    limit?: number,
  ): Array<{ key: string; name: string; value: number; firstDay: string }>;
  activity(days: number): StatDay[];
  isEmpty(days: number): boolean;
}

interface StatRow {
  day: string;
  kind: StatKind;
  key: string;
  name: string;
  value: number;
}

const STORAGE_KEY = 'docbox.stats';

/** 沒有書可歸的閱讀秒數都併到這個保留 key，避免排行榜被切成一堆碎片。 */
const READER_KEY = '__reader__';

/** 超過這個天數的紀錄直接丟掉。365 天的範圍再加一點餘裕。 */
const KEEP_DAYS = 400;

const DAY_MS = 86_400_000;

// ---------------------------------------------------------------- 日期

/**
 * 一律用本地時區算 `YYYY-MM-DD`，不用 `toISOString()`。
 *
 * `toISOString()` 是 UTC：在 UTC+8，晚上 8 點之後的紀錄會被算到「明天」，
 * 於是熱力圖上今天的格子永遠是空的，而明天那格已經有色——這在 Android 版
 * 是使用者真的回報過的問題，所以照本地時區切日。
 */
function dayOf(ms: number): string {
  const d = new Date(ms);
  const y = d.getFullYear();
  const m = `${d.getMonth() + 1}`.padStart(2, '0');
  const day = `${d.getDate()}`.padStart(2, '0');
  return `${y}-${m}-${day}`;
}

function today(): string {
  return dayOf(Date.now());
}

/** 往前 n 天。走 `Date` 的建構子而不是減毫秒，跨日光節約才不會差一小時。 */
function daysAgo(n: number): string {
  const d = new Date();
  d.setDate(d.getDate() - n);
  return dayOf(d.getTime());
}

function isDay(text: string): boolean {
  return /^\d{4}-\d{2}-\d{2}$/.test(text);
}

// ---------------------------------------------------------------- 編碼

/**
 * key／name 可能是書名或筆記標題，裡面會有 TAB 與換行。
 *
 * 不跳脫就會把一筆紀錄切成好幾欄，整份檔案從那行之後全部讀錯。
 * 這裡用 URL 編碼而不是 Base64（Android 版是 Base64）：`localStorage` 存的是
 * 字串，編碼後要能一眼看出是什麼字比較好除錯，而且不必自己處理 padding。
 */
function encodeText(text: string): string {
  return encodeURIComponent(text);
}

function decodeText(text: string): string {
  try {
    return decodeURIComponent(text);
  } catch {
    // 手動改壞的資料不該讓整個統計頁掛掉。
    return '';
  }
}

function encodeRow(row: StatRow): string {
  return [row.day, row.kind, `${row.value}`, encodeText(row.key), encodeText(row.name)].join('\t');
}

function decodeRow(line: string): StatRow | null {
  const parts = line.split('\t');
  if (parts.length < 5) return null;
  const [day, kind, rawValue, rawKey, rawName] = parts;
  if (kind !== 'r' && kind !== 'o' && kind !== 'e') return null;
  if (!isDay(day)) return null;
  const value = Number(rawValue);
  // 0 或負數是壞資料或「什麼都沒發生」，兩種都沒有記錄的必要。
  if (!Number.isFinite(value) || value <= 0) return null;
  const key = decodeText(rawKey);
  if (!key) return null;
  return { day, kind, key, name: decodeText(rawName), value };
}

// ---------------------------------------------------------------- 讀寫

function readRows(): StatRow[] {
  let raw = '';
  try {
    raw = window.localStorage.getItem(STORAGE_KEY) ?? '';
  } catch {
    // 無痕模式或使用者關掉儲存空間。統計是附加功能，不該因此讓頁面炸掉。
    return [];
  }
  if (!raw) return [];
  const rows: StatRow[] = [];
  for (const line of raw.split('\n')) {
    if (!line) continue;
    const row = decodeRow(line);
    if (row) rows.push(row);
  }
  return rows;
}

function writeRows(rows: StatRow[]): void {
  const cutoff = daysAgo(KEEP_DAYS);
  const kept = rows.filter((row) => row.day >= cutoff);
  // 依日期排序：檔案用 `diff` 看才會是「今天加了哪幾行」，而不是散在各處。
  kept.sort((a, b) => (a.day < b.day ? -1 : a.day > b.day ? 1 : 0));
  try {
    window.localStorage.setItem(STORAGE_KEY, kept.map(encodeRow).join('\n'));
  } catch {
    // 配額滿了就算了，統計不值得擋住使用者正在做的事。
  }
}

/**
 * 記一筆。
 *
 * 同一天、同一種、同一個 key 的紀錄會合併成一行（值相加），
 * 否則一本書讀三小時會變成上千行，讀取時光解析就慢了。
 */
export function recordStat(kind: StatKind, key: string, name: string, value = 1): void {
  if (!key || value <= 0) return;
  const day = today();
  const rows = readRows();
  const existing = rows.find((row) => row.day === day && row.kind === kind && row.key === key);
  if (existing) {
    existing.value += value;
    // 標題可能改過，以最新的為準。
    if (name) existing.name = name;
  } else {
    rows.push({ day, kind, key, name, value });
  }
  writeRows(rows);
}

/**
 * 閱讀秒數。
 *
 * `bookId` 由呼叫端給。有書就記在書上，`booksRead` 才算得出「讀過幾本」；
 * 沒有的話（閱讀器以外的計時來源）全部併到 `__reader__`，
 * 否則每次翻頁都會新冒出一個排行榜項目。
 */
export function recordReading(seconds: number, bookId?: string, title?: string): void {
  const key = bookId && bookId.trim() ? bookId : READER_KEY;
  recordStat('r', key, title ?? '', Math.round(seconds));
}

export function recordBookOpen(bookId: string, title: string): void {
  recordStat('o', bookId, title);
}

export function recordNoteSaved(noteId: string, title: string): void {
  recordStat('e', noteId, title);
}

/** 打開筆記就算「看過」。同 Android `FileViewModel.onNoteLoaded`。 */
export function recordNoteOpened(noteId: string, title: string): void {
  recordStat('o', noteId, title);
}

// ---------------------------------------------------------------- 查詢

function currentDay(): string {
  return today();
}

function fromDay(days: number): string {
  return daysAgo(Math.max(1, days) - 1);
}

function inRange(rows: StatRow[], days: number): StatRow[] {
  const from = fromDay(days);
  const to = currentDay();
  // 純字串比較就好：`YYYY-MM-DD` 的字典序就是時間序。
  return rows.filter((row) => row.day >= from && row.day <= to);
}

function buildSnapshot(): StatSnapshot {
  const rows = readRows();

  function totalsOf(days: number): StatTotals {
    const readKeys = new Set<string>();
    const editKeys = new Set<string>();
    let readSeconds = 0;
    let docsOpened = 0;
    let editCount = 0;
    for (const row of inRange(rows, days)) {
      if (row.kind === 'r') {
        readSeconds += row.value;
        readKeys.add(row.key);
      } else if (row.kind === 'o') {
        docsOpened += row.value;
      } else {
        editCount += row.value;
        editKeys.add(row.key);
      }
    }
    return {
      readSeconds,
      booksRead: readKeys.size,
      docsOpened,
      docsEdited: editKeys.size,
      editCount,
    };
  }

  return {
    totals: totalsOf,

    ranking(days: number, kind: 'r' | 'e', limit = 20) {
      const scoped = inRange(rows, days).filter((row) => row.kind === kind);
      const byKey = new Map<string, { key: string; name: string; value: number; firstDay: string; lastDay: string }>();
      for (const row of scoped) {
        const found = byKey.get(row.key);
        if (found) {
          found.value += row.value;
          if (row.day < found.firstDay) found.firstDay = row.day;
          // 標題取最近一次的名字（書名或筆記標題改過就看新的）。
          if (row.day >= found.lastDay) {
            found.lastDay = row.day;
            if (row.name) found.name = row.name;
          }
        } else {
          byKey.set(row.key, {
            key: row.key,
            name: row.name,
            value: row.value,
            firstDay: row.day,
            lastDay: row.day,
          });
        }
      }
      return [...byKey.values()]
        .sort((a, b) => b.value - a.value || (a.lastDay < b.lastDay ? 1 : a.lastDay > b.lastDay ? -1 : 0))
        .slice(0, limit)
        .map((item) => ({ key: item.key, name: item.name, value: item.value, firstDay: item.firstDay }));
    },

    activity(days: number): StatDay[] {
      const scores = new Map<string, number>();
      for (const row of inRange(rows, days)) {
        // 閱讀以「一分鐘 ≈ 存一次檔」折算成分數，兩種行為才能放在同一條色階上；
        // 直接加秒數的話，讀 10 分鐘就會把寫 10 次的格子蓋成最深色。
        const score = row.kind === 'r' ? row.value / 60 : row.value;
        scores.set(row.day, (scores.get(row.day) ?? 0) + score);
      }
      return [...scores.entries()]
        .map(([day, score]) => ({ day, score: Math.floor(score) }))
        .sort((a, b) => (a.day < b.day ? -1 : a.day > b.day ? 1 : 0));
    },

    isEmpty(days: number): boolean {
      const t = totalsOf(days);
      return t.readSeconds === 0 && t.docsOpened === 0 && t.editCount === 0;
    },
  };
}

/** 目前的統計快照。每次呼叫都重讀，因為寫入端可能來自另一個分頁。 */
export function snapshot(): StatSnapshot {
  return buildSnapshot();
}

export function clearStats(): void {
  try {
    window.localStorage.removeItem(STORAGE_KEY);
  } catch {
    // 同上，清不掉也不該拋。
  }
}
