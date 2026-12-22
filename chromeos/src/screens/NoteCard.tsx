/**
 * 筆記卡片。
 *
 * 對應 `ui/screen/MainScreen.kt:1083-1171` 的 `NoteCard`。
 *
 * 兩個容易做錯的地方，這裡特別處理：
 *
 * 1. **格式徽章不能另開一列。** 168px 寬的卡片一列只放得下兩三個字，
 *    徽章佔一列等於吃掉一行標題。所以徽章用 `float` 黏在標題最後一行，
 *    由 `::after` 清浮動——這正是 Android 版用 `appendInlineContent` 做的事。
 *
 * 2. **選中不用邊框。** 邊框在任何底色上都會多出一圈雜訊，而且和圓角
 *    打架。只改容器色（surfaceContainerLow → secondaryContainer），
 *    再用 `outline` 描一圈極淡的線保住深色模式下的邊界感。
 */

import {useEffect, useRef} from 'react';

import type {Note} from '../data/note';
import {summaryOf} from '../data/note';
import {cardRadius} from '../settings/model';
import {useApp} from '../state/app';
import {Icon, formatIconName} from '../ui/Icon';
import {Pressable} from '../ui/components';

/** 每種來源格式的徽章色與文字。色票刻意不走主題色，否則六種來源長得一樣。 */
const FORMAT_BADGE: Record<string, {label: string; bg: string; fg: string}> = {
  docx: {
    label: 'DOCX',
    bg: 'var(--md-primary-container)',
    fg: 'var(--md-on-primary-container)',
  },
  pdf: {
    label: 'PDF',
    bg: 'var(--md-error-container)',
    fg: 'var(--md-on-error-container)',
  },
  markdown: {
    label: 'MD',
    bg: 'var(--md-secondary-container)',
    fg: 'var(--md-on-secondary-container)',
  },
  text: {
    label: 'TXT',
    bg: 'var(--md-surface-container-highest)',
    fg: 'var(--md-on-surface-variant)',
  },
  epub: {
    label: 'EPUB',
    bg: 'var(--md-tertiary-container)',
    fg: 'var(--md-on-tertiary-container)',
  },
  mobi: {
    label: 'MOBI',
    bg: 'var(--md-tertiary-container)',
    fg: 'var(--md-on-tertiary-container)',
  },
  azw3: {
    label: 'AZW3',
    bg: 'var(--md-tertiary-container)',
    fg: 'var(--md-on-tertiary-container)',
  },
  html: {
    label: 'HTML',
    bg: 'var(--md-primary-container)',
    fg: 'var(--md-on-primary-container)',
  },
};

const DATE_FORMAT = new Intl.DateTimeFormat('sv-SE', {
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false,
});

export function NoteCard({
  note,
  selected,
  showDetails,
  appear,
  onClick,
  onLongPress,
}: {
  note: Note;
  selected: boolean;
  /** 瀑布流要多顯示內容摘要；清單模式只留一行，否則卡片會高得不一致。 */
  showDetails: boolean;
  /** 進場動畫的序號；`null` = 不播（超過前 16 張就不播，否則整頁像在抽絲）。 */
  appear: number | null;
  onClick: () => void;
  onLongPress: () => void;
}) {
  const {strings: s, settings} = useApp();
  const radius = cardRadius(settings.cardShape);
  const hold = useRef(0);
  const consumed = useRef(false);
  const cancel = () => window.clearTimeout(hold.current);
  useEffect(() => cancel, []);
  const select = () => {
    cancel();
    if (!consumed.current) onLongPress();
    consumed.current = true;
  };

  const badge = note.sourceFormat ? FORMAT_BADGE[note.sourceFormat] : undefined;
  const title = note.title.trim() || s.untitled;
  const excerpt = note.content.trimStart();

  return (
    <Pressable
      className={`note-card ${selected ? 'selected' : ''}`}
      style={{borderRadius: radius}}
      data-source={'note:' + note.id}
      data-appear={appear !== null ? '' : undefined}
      onClick={event => {
        if (!consumed.current || !event.detail) onClick();
      }}
      onPointerDown={e => {
        consumed.current = false;
        if (e.button === 0) hold.current = window.setTimeout(select, 500);
      }}
      onPointerUp={cancel}
      onPointerLeave={cancel}
      onPointerCancel={cancel}
      onContextMenu={e => {
        e.preventDefault();
        select();
      }}
    >
      {note.notebookTag ? (
        <div className="t-label-medium note-card-tag ellipsis-1">
          {note.notebookTag}
        </div>
      ) : null}

      <div
        className={`t-title-large note-card-title clamp-${showDetails ? 3 : 2}`}
      >
        <span>{title}</span>
        {badge ? (
          <span
            className="note-card-badge"
            style={{background: badge.bg, color: badge.fg}}
          >
            <Icon
              name={formatIconName[note.sourceFormat] ?? 'description'}
              size={12}
            />
            <span className="t-label-small">{badge.label}</span>
          </span>
        ) : null}
      </div>

      {note.contentUnavailable ? (
        <div className="t-body-small note-card-missing">
          {s.msgCannotOpenFile}
        </div>
      ) : excerpt ? (
        <div
          className={`t-body-small note-card-excerpt clamp-${showDetails ? 3 : 1}`}
        >
          {summaryOf(excerpt, showDetails ? 80 : 120)}
        </div>
      ) : null}

      <div className="t-label-small note-card-date">
        {DATE_FORMAT.format(new Date(note.lastModified)).replace('T', ' ')}
      </div>
    </Pressable>
  );
}
