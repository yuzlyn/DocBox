/**
 * 個人名片頁（`/profile`）。
 *
 * 這裡沒有「儲存」按鈕，而且不能加 —— 每一鍵都直接寫進 `localStorage`。
 * Android 版就是這樣（`onValueChange` 裡直接 `persist()`）：名片是低風險資料，
 * 多一顆要按的按鈕只是多一個忘記按、然後怪 App 沒存到的機會。
 *
 * 頭像存成 data URL 而不是 `URL.createObjectURL()`：object URL 只在這次分頁
 * 有效，重新整理後就失效，名片上的頭像會變成破圖。data URL 直接跟著
 * `localStorage` 走，代價是體積大一點，所以下面會限制尺寸。
 */

import {useId, useRef, useState} from 'react';

import type {Lang} from '../i18n/strings';
import {goBack, navigate} from '../shell';
import {
  Avatar,
  Button,
  Constrained,
  SegmentedListGroup,
  TopAppBar,
} from '../ui/components';
import {ContentMaxWidthProfile} from '../theme/tokens';
import {useApp} from '../state/app';
import './misc.css';

/** 字串表沒有「讀不到這張圖片」這一條（它是頭像專用的），先放本地對照表。 */
const AVATAR_ERROR: Record<Lang, string> = {
  'zh-TW': '讀不到這張圖片，換一張再試',
  'zh-CN': '读不到这张图片，换一张再试',
  'en-US': "Couldn't read that image. Try another one.",
  'fr-FR': 'Impossible de lire cette image. Essayez-en une autre.',
};

/**
 * 頭像最長邊。
 *
 * 原圖丟進 `localStorage` 很容易撞到 5MB 配額（一張手機照片就 4MB），
 * 而且名片上只顯示 112px，留 512 已經足夠視網膜螢幕。
 */
const AVATAR_MAX_SIDE = 512;

/**
 * 從 GitHub 欄位抽出使用者名稱。
 *
 * 接受 `yuzlyn`、`@yuzlyn`、`https://github.com/yuzlyn`，也容許 `www.`、
 * 結尾斜線與查詢字串。只有裸網域（`github.com`）不算 —— 那不是帳號，
 * 顯示成 `github.com/github.com` 只會鬧笑話。
 */
export function parseGithubHandle(input: string): string | null {
  let text = input.trim();
  if (!text) return null;

  text = text.replace(/^https?:\/\//i, '').replace(/^www\./i, '');
  text = text.replace(/^github\.com\//i, '');
  // 查詢字串與錨點都跟帳號無關，先鋸掉再看。
  text = text.replace(/[?#].*$/, '');
  text = text.replace(/^@/, '');
  text = text.replace(/\/+$/, '');

  // GitHub 帳號只能有英數與連字號，且不能是空字串。
  if (!/^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$/.test(text)) return null;
  return text;
}

export function ProfileScreen() {
  const {strings: s, lang, profile, settings, updateProfile} = useApp();
  const fileRef = useRef<HTMLInputElement | null>(null);
  const [avatarError, setAvatarError] = useState(false);

  const handleFile = (file: File | undefined) => {
    if (!file) return;
    const reader = new FileReader();
    reader.onerror = () => setAvatarError(true);
    reader.onload = () => {
      const result = String(reader.result ?? '');
      if (!result.startsWith('data:image/')) {
        setAvatarError(true);
        return;
      }
      shrink(result)
        .then(dataUrl => {
          updateProfile({avatarDataUrl: dataUrl});
          // 換頭像成功就把上一次的錯誤訊息收掉。
          setAvatarError(false);
        })
        .catch(() => setAvatarError(true));
    };
    reader.readAsDataURL(file);
  };

  const handle = parseGithubHandle(profile.github);

  return (
    <div className="misc-page">
      <TopAppBar title={s.profileTitle} onBack={goBack} backLabel={s.back} />

      <div className="misc-scroll">
        <Constrained
          maxWidth={ContentMaxWidthProfile}
          className="profile-column"
        >
          <div className="profile-avatar-block">
            <Avatar
              src={profile.avatarDataUrl || undefined}
              name={profile.nickname.trim()}
              size={144}
              onClick={() => fileRef.current?.click()}
              label={s.avatar}
            />
            <Button
              variant="text"
              onClick={() => fileRef.current?.click()}
              aria-label={s.uploadAvatar}
            >
              {s.uploadAvatar}
            </Button>
            {avatarError ? (
              <div className="t-body-small profile-avatar-error">
                {AVATAR_ERROR[lang]}
              </div>
            ) : null}
          </div>

          <input
            ref={fileRef}
            type="file"
            accept="image/*"
            hidden
            onChange={event => {
              handleFile(event.target.files?.[0]);
              // 清掉 value：選同一個檔案時才會再觸發一次 onChange。
              event.target.value = '';
            }}
          />

          <TextField
            label={s.nickname}
            value={profile.nickname}
            onChange={value => updateProfile({nickname: value})}
          />
          <TextField
            label={s.email}
            value={profile.email}
            type="email"
            onChange={value => updateProfile({email: value})}
          />
          <TextField
            label={s.github}
            value={profile.github}
            supporting={handle ? s.githubPreview(handle) : s.githubHint}
            onChange={value => updateProfile({github: value})}
          />
          <SegmentedListGroup
            rows={[
              {
                icon: 'person',
                title: s.cardSectionTitle,
                // 副標只講「現在名片會不會附上、附在哪」；
                // 詳細欄位在子頁面，總覽頁不重複列出。
                subtitle: settings.cardEnabled
                  ? settings.cardPosition === 'before'
                    ? s.cardPositionBefore
                    : s.cardPositionAfter
                  : s.cardNotAttached,
                onClick: () => navigate('/settings/card'),
              },
            ]}
          />
        </Constrained>
      </div>
    </div>
  );
}

// ---------------------------------------------------------------- 輸入框

/**
 * 外框文字方塊。
 *
 * `components.tsx` 沒有文字輸入原語（設定頁只用得到開關與清單），所以這裡
 * 自己刻一個：M3 outlined 的 56px 高、1px `outline` 邊框、聚焦時換成
 * `primary` 2px，跟 Compose 的 `OutlinedTextField` 對得上。
 */
function TextField({
  label,
  value,
  supporting,
  type = 'text',
  onChange,
}: {
  label: string;
  value: string;
  supporting?: string;
  type?: 'text' | 'email';
  onChange: (value: string) => void;
}) {
  // `label` 會隨語言變、還可能有空格，不能拿來當 DOM id。
  const id = useId();
  return (
    <label className="misc-field" htmlFor={id}>
      <span className="t-label-large misc-field-label">{label}</span>
      <input
        id={id}
        className="misc-field-input t-body-large"
        type={type}
        value={value}
        autoComplete={type === 'email' ? 'email' : 'off'}
        spellCheck={false}
        onChange={event => onChange(event.target.value)}
      />
      {supporting ? (
        <span className="t-body-small misc-field-supporting">{supporting}</span>
      ) : null}
    </label>
  );
}

// ---------------------------------------------------------------- 縮圖

/**
 * 把選到的圖片縮到 `AVATAR_MAX_SIDE` 以內再轉回 data URL。
 *
 * 用 `canvas` 而不是直接把原檔轉 base64：手機照片動輒 4000px，
 * 原樣塞進 `localStorage` 一次就會把配額吃光，之後連設定都存不進去。
 */
function shrink(dataUrl: string): Promise<string> {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.onerror = () => reject(new Error('image'));
    image.onload = () => {
      const side = Math.max(image.width, image.height);
      const scale = side > AVATAR_MAX_SIDE ? AVATAR_MAX_SIDE / side : 1;
      const width = Math.max(1, Math.round(image.width * scale));
      const height = Math.max(1, Math.round(image.height * scale));

      const canvas = document.createElement('canvas');
      canvas.width = width;
      canvas.height = height;
      const context = canvas.getContext('2d');
      if (!context) {
        reject(new Error('canvas'));
        return;
      }
      context.drawImage(image, 0, 0, width, height);
      // PNG 保留透明背景；頭像是圓形遮罩，透明比白底好看。
      try {
        resolve(canvas.toDataURL('image/png'));
      } catch {
        reject(new Error('encode'));
      }
    };
    image.src = dataUrl;
  });
}
