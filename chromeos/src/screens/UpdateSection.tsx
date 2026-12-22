/**
 * 檢查更新的那一列 + 新版本提示。
 *
 * 為什麼是一個自成一格的元件而不是寫在設定頁裡：這一列是整個 PWA **唯一**會
 * 主動連網的地方，把它連同「忙碌、成功、失敗」三種狀態收在同一個檔案，
 * 想確認「有哪些地方會連出去」時只需要看這裡與 `data/update.ts`。
 *
 * 行為對齊 Android 的 `ui/screen/SettingsScreen.kt`（`checkForUpdates` 與
 * `pendingRelease` 那一段）：不在啟動時自動檢查、只在這一列被按下時發一次 GET；
 * 已是最新就彈一句提示；有新版本才開對話框；失敗則給一句話加一個「開啟版本頁面」
 * 的替代出口。與 Android 唯一的差異是「下載」：網頁版沒有 APK 可以覆蓋安裝，
 * 所以它開的是版本頁，而不是假裝下載。
 *
 * 刻意不接受任何 props：宿主只要把它放進「關於」那一組就好，狀態不必外流，
 * 也不會因為宿主重繪而重置。
 */

import {useEffect, useRef, useState, type JSX, type ReactNode} from 'react';

import {
  APP_VERSION,
  PROJECT_RELEASES_URL,
  checkForUpdate,
  type RemoteRelease,
  type UpdateError,
} from '../data/update';
import {useApp} from '../state/app';
import {Button, Dialog, SegmentedListGroup, Spinner} from '../ui/components';

/** 外部連結一律另開；`noopener` 同時切斷 opener，否則被開的分頁能拿回這個視窗。 */
function openExternal(url: string): void {
  window.open(url, '_blank', 'noopener,noreferrer');
}

/**
 * 失敗原因 → 一句話。
 *
 * 資料層只回碼，人話組在畫面層（與 Android 的 `LocalizedLabels.updateError`
 * 同一個位置）：同一個碼在不同語言要換說法，而資料層不該認識字串表。
 */
function errorText(
  s: ReturnType<typeof useApp>['strings'],
  error: UpdateError,
): string {
  switch (error) {
    case 'rateLimited':
      return s.updateErrRateLimited;
    case 'noRelease':
      return s.updateErrNoRelease;
    case 'malformed':
      return s.updateErrMalformed;
    default:
      // 其餘（含逾時、斷網、被 CORS 擋）對使用者而言都是「連不上」。
      return s.updateErrNetwork;
  }
}

export function UpdateSection({
  /**
   * 群組標題。預設是「關於」，也就是它自成一個群組的用法；
   * 宿主若要把這一列併進既有的「關於」群組，傳 `null` 就不會重複一個標題。
   */
  title,
}: {
  title?: ReactNode;
} = {}): JSX.Element {
  const {strings: s} = useApp();

  const [checking, setChecking] = useState(false);
  /*
   * 只留一個「待確認的新版本」，而不是「有沒有更新 + 版本號」兩個變數：
   * 兩個變數就有機會對不上（對話框關了、旗標還亮著），下次進設定頁又彈一次。
   */
  const [pendingRelease, setPendingRelease] = useState<RemoteRelease | null>(
    null,
  );

  /*
   * 自己畫提示條，而不是用外殼的 `useSnackbar`。
   *
   * 那個提示條掛在 `<SnackbarProvider>` 底下，元件不保證被它包住；
   * 而這一列是自成一格的，宿主換了也不該整組壞掉。所以只在「檢查完且不是
   * 有新版本」時渲染一條訊息，四秒後自己收掉 —— 與 Android 的 Short 時長一致。
   */
  const [notice, setNotice] = useState<{
    text: string;
    action?: {label: string; onClick: () => void};
  } | null>(null);

  // 卸載後才回來的請求不該再碰 state：使用者可能早就離開設定頁了。
  const alive = useRef(true);
  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
    };
  }, []);

  // 有訊息就起一個四秒的計時器；換下一則訊息時舊計時器會被清掉。
  useEffect(() => {
    if (!notice) return;
    const timer = window.setTimeout(() => setNotice(null), 4000);
    return () => window.clearTimeout(timer);
  }, [notice]);

  const check = async () => {
    if (checking) return;
    setChecking(true);
    try {
      // `checkForUpdate` 不丟例外：離線、逾時、被限流都收斂成 `failed`。
      const result = await checkForUpdate(APP_VERSION);
      if (!alive.current) return;

      if (result.kind === 'available') {
        setNotice(null);
        setPendingRelease(result.release);
      } else if (result.kind === 'upToDate') {
        setNotice({text: s.updateUpToDate});
      } else {
        /*
         * 失敗時附一個替代出口：GitHub 的 API 在部分網路環境下連不上，
         * 但網頁版通常還開得了。與其讓使用者卡在一句錯誤訊息，不如把唯一
         * 可行的路徑直接放在他手邊（Android 對失敗提示也是同一個處理）。
         */
        setNotice({
          text: errorText(s, result.error),
          action: {
            label: s.openReleasesPage,
            onClick: () => openExternal(PROJECT_RELEASES_URL),
          },
        });
      }
    } finally {
      if (alive.current) setChecking(false);
    }
  };

  /** 對話框的兩個動作都開版本頁；先關再開，否則對話框會擋住剛開的分頁。 */
  const goToReleases = () => {
    const target = pendingRelease?.pageUrl ?? PROJECT_RELEASES_URL;
    setPendingRelease(null);
    openExternal(target);
  };

  return (
    <>
      <SegmentedListGroup
        title={title === undefined ? s.about : title}
        rows={[
          {
            icon: 'system_update',
            title: s.checkUpdate,
            // 忙碌時副標換成「正在檢查」，與書庫掃描同一套回饋。
            subtitle: checking
              ? s.checkingUpdate
              : s.currentVersion(APP_VERSION),
            // 這一列是動作不是導覽：箭頭會讓人以為點下去會換頁。
            showChevron: false,
            // 忙碌時列尾換成圈圈，而不是另外長出一顆按鈕（整列仍是唯一入口）。
            trailing: checking ? <Spinner size={18} /> : undefined,
            onClick: () => {
              void check();
            },
          },
        ]}
      />

      {/* 提示條：與全域 `SnackbarProvider` 同一個位置（畫面下緣），不擋操作。 */}
      {notice ? (
        <div className="snackbar" role="status">
          <span className="t-body-medium snackbar-text">{notice.text}</span>
          {notice.action ? (
            <button
              className="snackbar-action t-label-large"
              onClick={() => {
                notice.action?.onClick();
                setNotice(null);
              }}
            >
              {notice.action.label}
            </button>
          ) : null}
        </div>
      ) : null}

      {/*
        新版本提示。用既有的 `Dialog` 而不是自製圖層：更新是「打斷一次、要你
        決定」的訊息，兩個按鈕（下載／稍後）剛好對上它的語義。
      */}
      <Dialog
        open={pendingRelease !== null}
        onClose={() => setPendingRelease(null)}
        title={s.updateAvailableTitle}
        actions={
          <>
            <Button variant="text" onClick={() => setPendingRelease(null)}>
              {s.later}
            </Button>
            <Button variant="text" onClick={goToReleases}>
              {s.openReleasesPage}
            </Button>
            <Button variant="filled" onClick={goToReleases}>
              {s.downloadUpdate}
            </Button>
          </>
        }
      >
        {pendingRelease ? (
          <div>{s.updateAvailableBody(pendingRelease.version.toString())}</div>
        ) : null}
      </Dialog>
    </>
  );
}
