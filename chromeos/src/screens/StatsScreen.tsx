/**
 * 統計頁（`/stats`）。
 *
 * 版面照 Android 版 `ui/stats/StatsScreen.kt`：招呼卡 → 範圍切換 → 主數字 →
 * 四宮格 → 分佈 → 熱力圖 → 排行榜。
 *
 * 整頁刻意只留一張填色卡（主數字用 `primary-container`），其餘都是
 * `surface-container-high`：統計頁資訊密度已經很高，再多一塊填色就分不出
 * 哪裡是重點，這點跟 Android 版一致。
 *
 * 統計關掉時整頁換成一張說明卡 —— 留著空圖表只會讓人以為資料壞掉。
 */

import {useEffect, useMemo, useRef, useState} from 'react';

import {snapshot} from '../data/stats';
import type {AppStrings, Lang} from '../i18n/strings';
import {navigate} from '../shell';
import {
  Appear,
  Avatar,
  BottomSheet,
  Button,
  Constrained,
  IconButton,
  SegmentedListGroup,
} from '../ui/components';
import {
  ContentMaxWidthDisabledStats,
  ContentMaxWidthStats,
  useExpandedSideBar,
} from '../theme/tokens';
import {useApp} from '../state/app';
import './misc.css';

// ---------------------------------------------------------------- 常數

type Range = 7 | 30 | 365;
const RANGES: Range[] = [7, 30, 365];

/** 熱力圖固定 53 欄（一年）—— 換算成天數是 371，比 365 多一週，剛好卡滿整數格。 */
const HEAT_WEEKS = 53;
const HEAT_CELL = 11;
const HEAT_GAP = 3;
const HEAT_STEP = HEAT_CELL + HEAT_GAP;
/** 最後一欄右邊不該多一格 gap，所以扣掉一個。 */
const HEAT_WIDTH = HEAT_WEEKS * HEAT_STEP - HEAT_GAP;
/** 一列的色階。索引 = level，0 是「沒紀錄」的灰。 */
const HEAT_ALPHA = ['8%', '28%', '48%', '72%'];

const LOCALES: Record<Lang, string> = {
  'zh-TW': 'zh-TW',
  'zh-CN': 'zh-CN',
  'en-US': 'en-US',
  'fr-FR': 'fr-FR',
};

/**
 * 字串表沒有「編輯過的文件」這一項（Android 版只有三塊磚），
 * 但 2×2 需要第四塊。先放本地對照表，等 `statsDocsEdited` 進了字串表再換掉。
 */
const DOCS_EDITED_LABEL: Record<Lang, string> = {
  'zh-TW': '編輯過的文件',
  'zh-CN': '编辑过的文件',
  'en-US': 'Docs edited',
  'fr-FR': 'Documents modifiés',
};

// ---------------------------------------------------------------- 日期

/**
 * 換算範圍標題。
 *
 * Android 版是 `StatsScreen.kt` 裡的私有擴充函式，不是字串表的鍵，
 * 所以這裡照抄同一張對照表而不是新增字串。
 */
function rangeLabel(s: AppStrings, days: number): string {
  if (days === 7) return s.statsRange7;
  if (days === 30) return s.statsRange30;
  return s.statsRange365;
}

/** 本地時區的 `YYYY-MM-DD`。理由同 `data/stats.ts`：`toISOString()` 會跨日。 */
function toDay(date: Date): string {
  const y = date.getFullYear();
  const m = `${date.getMonth() + 1}`.padStart(2, '0');
  const d = `${date.getDate()}`.padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function parseDay(day: string): Date {
  const [y, m, d] = day.split('-').map(Number);
  return new Date(y, m - 1, d);
}

function shiftDay(day: string, delta: number): string {
  const date = parseDay(day);
  date.setDate(date.getDate() + delta);
  return toDay(date);
}

/** 週一 = 0。`getDay()` 是週日 = 0，差一位。 */
function weekdayIndex(day: string): number {
  return (parseDay(day).getDay() + 6) % 7;
}

function startOfWeek(day: string): string {
  return shiftDay(day, -weekdayIndex(day));
}

function shortDate(day: string, locale: string): string {
  return new Intl.DateTimeFormat(locale, {
    month: '2-digit',
    day: '2-digit',
  }).format(parseDay(day));
}

function monthShort(day: string, locale: string): string {
  return new Intl.DateTimeFormat(locale, {month: 'short'}).format(
    parseDay(day),
  );
}

/** 色階門檻與 Android 版一字不差：15/40/90 分。 */
function levelOf(score: number): number {
  if (score <= 0) return 0;
  if (score < 15) return 1;
  if (score < 40) return 2;
  if (score < 90) return 3;
  return 4;
}

function heatColor(level: number): string {
  if (level <= 0)
    return 'color-mix(in srgb, var(--md-on-surface) 8%, transparent)';
  if (level >= 4) return 'var(--md-primary)';
  return `color-mix(in srgb, var(--md-primary) ${HEAT_ALPHA[level - 1]}, transparent)`;
}

// ---------------------------------------------------------------- 主體

export function StatsScreen() {
  const {settings, strings: s, lang, profile, updateSettings} = useApp();
  const [days, setDays] = useState<Range>(7);
  const [menuOpen, setMenuOpen] = useState(false);

  // 側欄在平板橫屏常駐時，這一頁的漢堡鈕沒有意義（再開一個抽屜只是多一層）。
  const [sidebarVisible, setSidebarVisible] = useState(() =>
    useExpandedSideBar(innerWidth, innerHeight),
  );
  useEffect(() => {
    const sync = () =>
      setSidebarVisible(
        useExpandedSideBar(window.innerWidth, window.innerHeight),
      );
    sync();
    window.addEventListener('resize', sync);
    window.addEventListener('orientationchange', sync);
    return () => {
      window.removeEventListener('resize', sync);
      window.removeEventListener('orientationchange', sync);
    };
  }, []);

  // 離開再回來就重讀：統計是別的頁面寫的，不快取。範圍一換也重算。
  const snap = useMemo(() => snapshot(), [days]);

  const header = (
    <header className="stats-header">
      {sidebarVisible ? null : (
        <IconButton
          icon="menu"
          label={s.menu}
          onClick={() => setMenuOpen(true)}
        />
      )}
      <div className="stats-header-text">
        <h1 className="t-headline-small stats-header-title">{s.statsTitle}</h1>
        <div className="t-label-medium stats-header-range">
          {rangeLabel(s, days)}
        </div>
      </div>
      <IconButton
        icon="tune"
        label={s.statsSettingsTitle}
        onClick={() => navigate('/settings/stats')}
      />
    </header>
  );

  if (!settings.statsEnabled) {
    return (
      <div className="stats-page">
        {header}
        <div className="stats-disabled-host">
          <Constrained
            maxWidth={ContentMaxWidthDisabledStats}
            className="stats-disabled-card"
          >
            <div className="t-title-large">{s.statsDisabled}</div>
            <div className="t-body-medium stats-disabled-hint">
              {s.statsDisabledHint}
            </div>
            <Button
              variant="filled"
              onClick={() => updateSettings({statsEnabled: true})}
            >
              {s.statsEnable}
            </Button>
          </Constrained>
        </div>
        <StatsMenu open={menuOpen} onClose={() => setMenuOpen(false)} />
      </div>
    );
  }

  const totals = snap.totals(days);
  const locale = LOCALES[lang];
  const nickname = profile.nickname.trim();
  const empty = snap.isEmpty(days);

  return (
    <div className="stats-page">
      {header}

      <div className="stats-scroll">
        <Constrained maxWidth={ContentMaxWidthStats} className="stats-column">
          {/* 1 ── 招呼 */}
          <Appear>
            <button
              type="button"
              className="stats-greeting"
              onClick={() => navigate('/profile')}
              aria-label={s.profileTitle}
            >
              <Avatar
                src={profile.avatarDataUrl || undefined}
                name={nickname}
                size={56}
                label={s.avatar}
              />
              <span className="stats-greeting-text">
                <span className="t-headline-small stats-greeting-title">
                  {nickname ? s.statsGreeting(nickname) : s.statsGreetingGuest}
                </span>
                <span className="t-body-medium stats-greeting-hint">
                  {s.statsGreetingHint}
                </span>
              </span>
            </button>
          </Appear>

          {/* 2 ── 範圍 */}
          <div className="stats-range" role="group">
            {RANGES.map(option => (
              <button
                key={option}
                type="button"
                className="stats-range-btn t-label-large"
                data-selected={days === option}
                aria-pressed={days === option}
                onClick={() => setDays(option)}
              >
                {rangeLabel(s, option)}
              </button>
            ))}
          </div>

          {/* 3 ── 主數字 */}
          <Appear>
            <div className="stats-hero">
              <div className="t-label-large stats-hero-label">
                {s.statsReadingTime}
              </div>
              <div className="t-display-small stats-hero-value">
                {s.statsDuration(totals.readSeconds)}
              </div>
              <div className="t-body-medium stats-hero-summary">
                {s.statsBooksCount(totals.booksRead)} ·{' '}
                {s.statsDocsCount(totals.docsEdited)}
              </div>
            </div>
          </Appear>

          {/* 4 ── 四宮格 */}
          <Appear>
            <div className="stats-tiles">
              <StatTile label={s.statsBooks} value={totals.booksRead} />
              <StatTile label={s.statsDocs} value={totals.docsOpened} />
              <StatTile
                label={DOCS_EDITED_LABEL[lang]}
                value={totals.docsEdited}
              />
              <StatTile label={s.statsEdits} value={totals.editCount} />
            </div>
          </Appear>

          {/* 5 ── 分佈 */}
          <Appear>
            <DistributionCard snap={snap} days={days} s={s} locale={locale} />
          </Appear>

          {/* 6 ── 熱力圖 */}
          {settings.statsShowHeatmap ? (
            <Appear>
              <HeatmapCard snap={snap} s={s} locale={locale} />
            </Appear>
          ) : null}

          {/* 7 ── 排行榜 */}
          {settings.statsShowRanking ? (
            <Appear>
              <RankingCard snap={snap} days={days} s={s} locale={locale} />
            </Appear>
          ) : null}

          {/* 8 ── 全空 */}
          {empty ? (
            <div className="stats-card">
              <div className="t-title-medium stats-empty-text">
                {s.statsEmpty}
              </div>
            </div>
          ) : null}
        </Constrained>
      </div>

      <StatsMenu open={menuOpen} onClose={() => setMenuOpen(false)} />
    </div>
  );
}

// ---------------------------------------------------------------- 抽屜

/** 統計頁自己的抽屜。首頁已經有一份，但那支沒有匯出，硬拉過來會把兩頁綁死。 */
function StatsMenu({open, onClose}: {open: boolean; onClose: () => void}) {
  const {strings: s} = useApp();
  const go = (path: string) => () => {
    onClose();
    navigate(path);
  };
  return (
    <BottomSheet open={open} onClose={onClose} title={s.menu}>
      <SegmentedListGroup
        rows={[
          {icon: 'notes', title: s.allNotes, onClick: go('/')},
          {icon: 'menu_book', title: s.library, onClick: go('/library')},
          {icon: 'bar_chart', title: s.statsTitle, onClick: go('/stats')},
          {icon: 'person', title: s.profileTitle, onClick: go('/profile')},
          {icon: 'help', title: s.help, onClick: go('/help')},
          {icon: 'info', title: s.authorTitle, onClick: go('/author')},
          {icon: 'settings', title: s.settingsTitle, onClick: go('/settings')},
        ]}
      />
    </BottomSheet>
  );
}

// ---------------------------------------------------------------- 磚

function StatTile({label, value}: {label: string; value: number}) {
  return (
    <div className="stats-tile">
      <div className="t-headline-small stats-tile-value">{value}</div>
      <div className="t-label-medium stats-tile-label">{label}</div>
    </div>
  );
}

// ---------------------------------------------------------------- 分佈

function DistributionCard({
  snap,
  days,
  s,
  locale,
}: {
  snap: ReturnType<typeof snapshot>;
  days: Range;
  s: AppStrings;
  locale: string;
}) {
  const series = useMemo(() => {
    const today = toDay(new Date());
    const from = shiftDay(today, -(days - 1));
    const scores = new Map(
      snap.activity(days).map(item => [item.day, item.score]),
    );

    // 一年：按月合併。365 根 1px 的柱子看不出任何東西，這也是 Android 版的做法。
    if (days === 365) {
      const buckets = new Map<string, number>();
      for (let index = 0; index < days; index += 1) {
        const day = shiftDay(from, index);
        const key = day.slice(0, 7);
        buckets.set(key, (buckets.get(key) ?? 0) + (scores.get(day) ?? 0));
      }
      return {
        values: [...buckets.values()],
        startLabel: monthShort(from, locale),
        endLabel: monthShort(today, locale),
      };
    }

    const values: number[] = [];
    for (let index = 0; index < days; index += 1) {
      const day = shiftDay(from, index);
      values.push(scores.get(day) ?? 0);
    }
    return {
      values,
      startLabel: shortDate(from, locale),
      endLabel: shortDate(today, locale),
    };
  }, [snap, days, locale]);

  const max = Math.max(1, ...series.values);

  return (
    <section className="stats-card">
      <h2 className="t-title-small stats-card-title">
        {days === 365 ? s.statsMonthly : s.statsDistribution}
      </h2>
      <div className="stats-bars" style={{gap: HEAT_GAP}}>
        {series.values.map((value, index) => {
          // 空的一天也要留一道 2px 的底線，否則整條圖會缺格、看不出日期連續。
          const height =
            value <= 0 ? 2 : Math.max(3, Math.round((56 * value) / max));
          const alpha = value <= 0 ? 0 : 0.35 + 0.65 * (value / max);
          return (
            <span
              key={index}
              className="stats-bar"
              style={{
                height,
                background:
                  value <= 0
                    ? 'color-mix(in srgb, var(--md-on-surface) 10%, transparent)'
                    : `color-mix(in srgb, var(--md-primary) ${Math.round(alpha * 100)}%, transparent)`,
              }}
            />
          );
        })}
      </div>
      <div className="stats-bars-labels t-label-small">
        <span>{series.startLabel}</span>
        <span>{series.endLabel}</span>
      </div>
    </section>
  );
}

// ---------------------------------------------------------------- 熱力圖

function HeatmapCard({
  snap,
  s,
  locale,
}: {
  snap: ReturnType<typeof snapshot>;
  s: AppStrings;
  locale: string;
}) {
  const scrollRef = useRef<HTMLDivElement | null>(null);

  const model = useMemo(() => {
    const today = toDay(new Date());
    const start = startOfWeek(shiftDay(today, -370));
    const scores = new Map(
      snap.activity(371).map(item => [item.day, item.score]),
    );

    const weeks: string[][] = [];
    for (let week = 0; week < HEAT_WEEKS; week += 1) {
      const column: string[] = [];
      for (let row = 0; row < 7; row += 1) {
        column.push(shiftDay(start, week * 7 + row));
      }
      weeks.push(column);
    }

    // 月份標籤只在「換月」的那一欄出現，否則 53 欄會擠出 53 個標籤。
    const months: Array<{week: number; label: string}> = [];
    let lastMonth = '';
    weeks.forEach((column, week) => {
      const month = column[0].slice(0, 7);
      if (month !== lastMonth) {
        lastMonth = month;
        months.push({week, label: monthShort(column[0], locale)});
      }
    });

    return {today, weeks, months, scores};
  }, [snap, locale]);

  // 一次能看到的只有十來週，最新的在最右邊，所以掛載後直接捲到底。
  useEffect(() => {
    const node = scrollRef.current;
    if (!node) return;
    const frame = window.requestAnimationFrame(() => {
      node.scrollLeft = node.scrollWidth;
    });
    return () => window.cancelAnimationFrame(frame);
  }, []);

  return (
    <section className="stats-card">
      <h2 className="t-title-small stats-card-title">{s.statsActivity}</h2>

      <div className="stats-heat">
        <div className="stats-heat-gutter">
          <div className="stats-heat-gutter-spacer" />
          {[0, 1, 2, 3, 4, 5, 6].map(row => (
            <div key={row} className="stats-heat-weekday t-label-small">
              {row === 0 || row === 2 || row === 4 ? s.statsWeekdays[row] : ''}
            </div>
          ))}
        </div>

        <div className="stats-heat-scroll" ref={scrollRef}>
          <div className="stats-heat-grid-wrap" style={{width: HEAT_WIDTH}}>
            <div className="stats-heat-months t-label-small">
              {model.months.map(month => (
                <span key={month.week} style={{left: month.week * HEAT_STEP}}>
                  {month.label}
                </span>
              ))}
            </div>
            <div className="stats-heat-grid">
              {model.weeks.flatMap(column =>
                column.map(day => {
                  // 未來的格子不畫，留白才不會讓人以為「今天讀了很多」。
                  if (day > model.today) {
                    return (
                      <span
                        key={day}
                        className="stats-heat-cell stats-heat-cell-blank"
                      />
                    );
                  }
                  const level = levelOf(model.scores.get(day) ?? 0);
                  return (
                    <span
                      key={day}
                      className="stats-heat-cell"
                      style={{background: heatColor(level)}}
                      title={day}
                    />
                  );
                }),
              )}
            </div>
          </div>
        </div>
      </div>

      <div className="stats-heat-legend t-label-small">
        <span>{s.statsLess}</span>
        {[0, 1, 2, 3, 4].map(level => (
          <span
            key={level}
            className="stats-heat-swatch"
            style={{background: heatColor(level)}}
          />
        ))}
        <span>{s.statsMore}</span>
      </div>
      <p className="t-body-small stats-heat-hint">{s.statsActivityHint}</p>
    </section>
  );
}

// ---------------------------------------------------------------- 排行榜

function RankingCard({
  snap,
  days,
  s,
  locale,
}: {
  snap: ReturnType<typeof snapshot>;
  days: Range;
  s: AppStrings;
  locale: string;
}) {
  const [books, setBooks] = useState(true);
  const bookItems = useMemo(() => snap.ranking(days, 'r', 20), [snap, days]);
  const docItems = useMemo(() => snap.ranking(days, 'e', 20), [snap, days]);
  const items = books ? bookItems : docItems;
  const max = Math.max(1, ...items.map(item => item.value));

  // 兩邊都沒紀錄時整張卡收起來，留一張空卡只是佔位；
  // 但只有「目前這個篩選」是空的時候要留著，否則切不回另一個。
  if (bookItems.length === 0 && docItems.length === 0) return null;

  return (
    <section className="stats-card">
      <h2 className="t-title-small stats-card-title">{s.statsRanking}</h2>

      <div className="stats-chips" role="group">
        <button
          type="button"
          className="stats-chip t-label-large"
          data-selected={books}
          aria-pressed={books}
          onClick={() => setBooks(true)}
        >
          {s.statsRankingBooks}
        </button>
        <button
          type="button"
          className="stats-chip t-label-large"
          data-selected={!books}
          aria-pressed={!books}
          onClick={() => setBooks(false)}
        >
          {s.statsRankingDocs}
        </button>
      </div>

      <ol className="stats-ranking">
        {items.map((item, index) => {
          const rank = index + 1;
          const fraction = Math.max(0.02, item.value / max);
          return (
            <li key={item.key}>
              <button
                type="button"
                className="stats-rank-row"
                onClick={() =>
                  navigate(books ? '/library' : `/note/${item.key}`)
                }
              >
                <span
                  className="stats-rank-badge t-label-large"
                  data-top={rank <= 3}
                >
                  {rank}
                </span>
                <span className="stats-rank-body">
                  <span className="t-title-small stats-rank-name">
                    {item.name || '—'}
                  </span>
                  <span className="t-label-small stats-rank-meta">
                    {s.statsStartFrom(shortDate(item.firstDay, locale))}
                  </span>
                  <span className="stats-rank-track">
                    <span
                      className="stats-rank-fill"
                      style={{width: `${fraction * 100}%`}}
                    />
                  </span>
                </span>
                <span className="t-label-large stats-rank-value">
                  {books
                    ? s.statsDuration(item.value)
                    : s.statsTimesCount(item.value)}
                </span>
              </button>
            </li>
          );
        })}
      </ol>
    </section>
  );
}
