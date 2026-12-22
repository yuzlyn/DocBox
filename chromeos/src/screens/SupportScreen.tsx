/**
 * 支持作者（`/support`）。
 *
 * 對應 Android 的 `ui/screen/SupportScreen.kt`：一頁只放兩張收款碼，
 * 從作者頁那一列進來，返回鍵回作者頁。
 *
 * 與 Android 的**唯一**差異是素材：APK 把 `support_wechat` / `support_alipay`
 * 打包在 drawable 裡，網頁版沒有這兩張圖。這裡不放假圖、也不假裝能掃，
 * 而是把「這裡沒有那張圖」直接寫在卡片上 —— 一個點不開的放大圖比空卡片更糟。
 * 所以 Android 的 `QrCard` 點擊放大（`QrZoomDialog`）在這裡沒有對應物：
 * 沒有圖可以放大，就不該長出一個點了沒反應的熱區。
 */

import {Constrained, SegmentedListGroup, TopAppBar} from '../ui/components';
import {Icon} from '../ui/Icon';
import {goBack, navigate} from '../shell';
import {ContentMaxWidthSettings} from '../theme/tokens';
import {useApp} from '../state/app';
import './misc.css';

/**
 * 兩種收款方式的清單。
 *
 * 與 Android `SupportCodes.kt` 的 `supportCodes()` 同一份順序（微信在前）；
 * 品牌色寫在 CSS 的 `[data-code]` 上，這裡只留識別用的 id。
 */
const SUPPORT_CODES = [
  {id: 'wechat', labelKey: 'authorSupportWechat'},
  {id: 'alipay', labelKey: 'authorSupportAlipay'},
] as const satisfies ReadonlyArray<{
  id: 'wechat' | 'alipay';
  labelKey: 'authorSupportWechat' | 'authorSupportAlipay';
}>;

export function SupportScreen() {
  const {strings: s} = useApp();

  return (
    <div className="misc-page">
      <TopAppBar
        title={s.authorSupportTitle}
        onBack={goBack}
        backLabel={s.back}
      />

      <div className="misc-scroll">
        <Constrained
          maxWidth={ContentMaxWidthSettings}
          className="support-column"
        >
          {/* 用作者頁那條入口的文案開場，兩頁讀起來才是同一件事。 */}
          <p className="t-body-large support-lead">{s.authorSupportLead}</p>

          <div className="support-codes">
            {SUPPORT_CODES.map(code => (
              <div
                key={code.id}
                data-code={code.id}
                className="support-code-card"
              >
                {/*
                  佔位框而不是空 div：留一個「這裡本來該有一張碼」的形狀，
                  使用者才看得出是素材缺席，不是版面壞掉。
                */}
                <div className="support-code-placeholder" aria-hidden="true">
                  <Icon
                    name="grid_on"
                    size={40}
                    className="support-code-glyph"
                  />
                </div>
                <div className="t-title-small support-code-label">
                  <span className="support-code-dot" />
                  {s[code.labelKey]}
                </div>
                {/*
                  字串表沒有「這一版沒有打包收款碼」的鍵，而 strings.ts 由
                  AppStrings.kt 自動產生、不能手改。`bookErrFileNotFound`
                  （找不到這個檔案）是既有鍵裡唯一直說缺席、又不帶錯誤語氣的一句：
                  卡片代表的就是一張圖檔，圖沒跟著一起打包，就是找不到。
                */}
                <div className="t-body-small support-code-note">
                  {s.bookErrFileNotFound}
                </div>
              </div>
            ))}
          </div>

          {/*
            回作者頁走路由而不是 `goBack()`：重新整理後直接開在 /support 時
            history 裡沒有上一頁，`goBack()` 會退到首頁，而使用者只是想回作者頁。
          */}
          <div className="support-back">
            <SegmentedListGroup
              rows={[
                {
                  icon: 'person',
                  title: s.authorTitle,
                  subtitle: s.authorRole,
                  onClick: () => navigate('/author'),
                },
              ]}
            />
          </div>
        </Constrained>
      </div>
    </div>
  );
}
