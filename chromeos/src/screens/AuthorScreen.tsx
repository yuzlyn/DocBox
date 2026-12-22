/**
 * 作者頁（`/author`）。
 *
 * 這是「關於這個 App 是誰寫的」的獨立頁面，不是個人名片頁 ——
 * 名片頁（`/profile`）存的是使用者自己的資料，這一頁是寫死的作者資訊，
 * 兩者混在一起會讓使用者以為可以改。
 *
 * 沒有作者的照片素材，所以頭像用名字首字。這不是偷懶：用一個假人像
 * 比用首字更糟 —— 首字至少誠實表達「這裡沒有照片」。
 */

import {Constrained, SegmentedListGroup, TopAppBar} from '../ui/components';
import {goBack, navigate} from '../shell';
import {ContentMaxWidthSettings} from '../theme/tokens';
import {useApp} from '../state/app';
import {APP_VERSION} from '../data/update';
import './misc.css';

/** 作者名稱。與 Android 版的 `AUTHOR_GITHUB_USER` 同一個值。 */
const AUTHOR = 'yuzlyn';
const AUTHOR_EMAIL = 'cebrayu@qq.com';
const AUTHOR_GITHUB = 'https://github.com/yuzlyn';
const PROJECT_REPO = 'https://github.com/yuzlyn/DocBox';
/** 外部連結一律另開，否則 PWA 會被導離而且回不來。 */
function openExternal(url: string): void {
  window.open(url, '_blank', 'noopener,noreferrer');
}

export function AuthorScreen() {
  const {strings: s} = useApp();

  return (
    <div className="misc-page">
      <TopAppBar title={s.authorTitle} onBack={goBack} backLabel={s.back} />

      <div className="misc-scroll">
        <Constrained
          maxWidth={ContentMaxWidthSettings}
          className="author-column"
        >
          <div className="author-head">
            <div
              className="author-avatar t-display-small"
              aria-label={s.authorTitle}
            >
              {AUTHOR.charAt(0).toUpperCase()}
            </div>
            <div className="t-headline-medium author-name">{AUTHOR}</div>
            <div className="t-label-large author-role">{s.authorRole}</div>
          </div>

          {/* 引言區用左側 3px 主色豎條，比整塊填色更輕，長文才不會壓迫。 */}
          <blockquote className="author-bio t-body-medium">
            {s.authorBio}
          </blockquote>

          <SegmentedListGroup
            title={s.authorTitle}
            rows={[
              {
                // 字串表與 Icon 對照表都沒有 `mail_outline`，用 `mail` 才保證畫得出來。
                icon: 'mail',
                title: s.authorEmail,
                subtitle: AUTHOR_EMAIL,
                onClick: () => openExternal(`mailto:${AUTHOR_EMAIL}`),
              },
              {
                icon: 'code',
                title: s.authorGithub,
                subtitle: 'github.com/yuzlyn',
                onClick: () => openExternal(AUTHOR_GITHUB),
              },
              {
                icon: 'folder',
                title: s.authorRepo,
                subtitle: 'github.com/yuzlyn/DocBox',
                onClick: () => openExternal(PROJECT_REPO),
              },
              {
                icon: 'favorite',
                title: s.authorSupportTitle,
                subtitle: s.authorSupportEntry,
                // 收款碼在獨立一頁（與 Android 的 Author → Support 同一個走向）。
                onClick: () => navigate('/support'),
              },
            ]}
          />

          <div className="t-body-small author-footer">{`${s.appName} ${APP_VERSION}`}</div>
        </Constrained>
      </div>
    </div>
  );
}
