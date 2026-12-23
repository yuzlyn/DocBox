import {useState, type ReactNode} from 'react';
import {
  Folder48Filled,
  Checkmark16Regular,
  ChevronDown16Regular,
  ChevronUp16Regular,
} from '@fluentui/react-icons';
import {useStrings} from './i18n';
import {useText} from './sources/platform';
import {Button} from './ui';
import './books.css';

export type ShelfItem = {
  id: string;
  title: string;
  format: string;
  cover?: string;
  folder?: boolean;
  subtitle?: string;
  added?: number;
  action?: ReactNode;
  selected?: boolean;
  open: () => void;
};

// 無封面時使用穩定的書衣圖樣，排序與切換檢視不會改變配色。
function Jacket({id, cover}: Pick<ShelfItem, 'id' | 'cover'>) {
  const [missing, setMissing] = useState(false);
  if (cover && !missing)
    return (
      <img
        className="jacket"
        src={cover}
        alt=""
        loading="lazy"
        draggable={false}
        onLoad={({currentTarget: img}) => {
          // Some EPUBs use a one-pixel placeholder as their cover.
          if (img.naturalWidth <= 1 || img.naturalHeight <= 1) setMissing(true);
        }}
        onError={() => setMissing(true)}
      />
    );
  let seed = 0;
  for (const letter of id) seed = (seed * 31 + letter.charCodeAt(0)) >>> 0;
  return (
    <svg
      className="jacket"
      data-design={seed % 5}
      viewBox="0 0 120 168"
      aria-hidden="true"
    >
      <rect width="120" height="168" fill="var(--cloth)" />
      <circle cx="81" cy="50" r="19" fill="var(--foil)" />
      <g stroke="currentColor" fill="none" strokeWidth="1.3">
        {Array.from({length: 10}, (_, i) => (
          <path
            key={i}
            d={
              [
                `M-4 ${86 + i * 7} Q30 ${39 + i * 8} 68 ${87 + i * 6} T128 ${82 + i * 8}`,
                `M${18 + i * 7} 170 V${100 + i * 4} Q${18 + i * 7} ${56 + i * 5} 124 ${56 + i * 5}`,
                `M-4 ${82 + i * 6} L42 ${55 + i * 7} L87 ${109 + i * 6} L124 ${80 + i * 6}`,
              ][seed % 3]
            }
          />
        ))}
      </g>
      <path d="M0 0H8V168H0z" fill="black" opacity=".13" />
      <path d="M9 0V168" stroke="white" opacity=".26" />
    </svg>
  );
}

type Key = 'title' | 'format' | 'added';
export type ShelfSort = {key: Key; ascending: boolean};
export function BookShelf({
  coverStyle,
  items,
  list,
  sort,
  setSort,
}: {
  coverStyle?: string;
  items: ShelfItem[];
  list: boolean;
  sort?: ShelfSort;
  setSort: (next: ShelfSort) => void;
}) {
  const ui = useStrings(),
    t = useText();
  const date = new Intl.DateTimeFormat(ui.locale);
  const collator = new Intl.Collator(ui.locale, {numeric: true});
  const columns = {title: t.title, format: t.format, added: t.added};
  const sorted = sort
    ? [...items].sort((a, b) => {
        const diff =
          sort.key === 'added'
            ? (a.added || 0) - (b.added || 0)
            : collator.compare(a[sort.key], b[sort.key]);
        return sort.ascending ? diff : -diff;
      })
    : items;
  return (
    <div
      data-cover={coverStyle}
      className={list ? 'books bookList' : 'books bookGrid'}
    >
      {list && (
        <div className="bookColumns">
          {(Object.keys(columns) as Key[]).map(key => (
            <Button
              key={key}
              className="flat"
              aria-pressed={sort?.key === key}
              onClick={() =>
                setSort({
                  key,
                  ascending:
                    sort?.key === key ? !sort.ascending : key !== 'added',
                })
              }
            >
              {columns[key]}
              {sort?.key === key &&
                (sort.ascending ? (
                  <ChevronUp16Regular />
                ) : (
                  <ChevronDown16Regular />
                ))}
            </Button>
          ))}
        </div>
      )}
      {sorted.map(item => (
        <div className="bookEntry" key={item.id}>
          <Button
            id={'book-' + item.id}
            className="book flat"
            aria-label={item.title}
            aria-description={[
              item.subtitle,
              item.format,
              list && item.added && date.format(item.added),
            ]
              .filter(Boolean)
              .join(' · ')}
            title={item.title}
            aria-pressed={item.selected}
            onClick={item.open}
          >
            {item.folder ? (
              <span className="seriesIcon" aria-hidden>
                <Folder48Filled />
              </span>
            ) : (
              coverStyle !== 'hidden' && (
                <Jacket id={item.id} cover={item.cover} />
              )
            )}
            <span className="bookName">
              <strong>{item.title}</strong>
              {item.subtitle && (
                <small className="ellipsis">{item.subtitle}</small>
              )}
            </span>
            <span className="bookFormat">{item.format}</span>
            {list &&
              (item.added ? (
                <time dateTime={new Date(item.added).toISOString()}>
                  {date.format(item.added)}
                </time>
              ) : (
                <span className="bookDate">—</span>
              ))}
            {item.selected !== undefined && (
              <span className="bookCheck" aria-hidden>
                {item.selected && <Checkmark16Regular />}
              </span>
            )}
          </Button>
          {item.action}
        </div>
      ))}
    </div>
  );
}
