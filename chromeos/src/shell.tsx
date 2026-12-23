import {changeScreen} from './ui/navigation';
/**
 * 應用外殼：路由、錯誤邊界、全域提示。
 *
 * 為什麼自己寫路由而不是裝 react-router：整個 App 只有三層路徑，而且
 * 需要「上一頁回到對應清單」這種語意（從書櫃開書、從筆記開編輯器）。
 * 用 History API 直接控制比設定一組 Route 樹更短，也更好推理。
 */

import {Component, useEffect, useState, type ReactNode} from 'react';

import {AppProvider} from './state/app';
import {SnackbarProvider} from './ui/components';

export interface Route {
  path: string;
  noteId?: string;
  bookId?: string;
  shelf?: string;
}

function parsePath(): Route {
  const path = window.location.hash.replace(/^#/, '') || '/';
  const noteMatch = path.match(/^\/note\/([^/]+)$/);
  if (noteMatch)
    return {path: '/note', noteId: decodeURIComponent(noteMatch[1])};
  const folder = path.match(/^\/library\/folder\/([^/]+)$/);
  if (folder) return {path: '/library', shelf: folder[1]};
  if (path === '/library/local') return {path: '/library', shelf: ''};
  const bookMatch = path.match(/^\/reader\/([^/]+)$/);
  if (bookMatch)
    return {path: '/reader', bookId: decodeURIComponent(bookMatch[1])};
  return {path};
}

const listeners = new Set<(r: Route) => void>();
let current = parsePath();

function emit() {
  const next = parsePath();
  changeScreen(current, next, () => {
    current = next;
    listeners.forEach(fn => fn(next));
  });
}

window.addEventListener('hashchange', emit);

/** 目前路徑。任何元件都能訂閱。 */
export function useRoute(): Route {
  const [route, setRoute] = useState<Route>(current);
  useEffect(() => {
    const fn = (r: Route) => setRoute(r);
    listeners.add(fn);
    // 訂閱前可能已經變過，補一次。
    setRoute(current);
    return () => {
      listeners.delete(fn);
    };
  }, []);
  return route;
}

export function navigate(path: string): void {
  if (window.location.hash === `#${path}`) return;
  window.location.hash = path;
}

export function goBack(): void {
  // 直接進到深層連結（例如重新整理後在 /note/:id）時 history 沒有上一頁，
  // 退回首頁比留在原地卡住好。
  if (window.history.length > 1) window.history.back();
  else navigate('/');
}

// ---------------------------------------------------------------- 錯誤邊界

interface BoundaryState {
  error: Error | null;
}

/**
 * 錯誤邊界。
 *
 * PWA 最糟的失敗模式是「白畫面」——使用者完全不知道發生什麼事，只能重裝。
 * 這裡至少給他一句話跟一個能按的按鈕，並把原始錯誤留在 console。
 */
class ErrorBoundary extends Component<{children: ReactNode}, BoundaryState> {
  state: BoundaryState = {error: null};

  static getDerivedStateFromError(error: Error): BoundaryState {
    return {error};
  }

  componentDidCatch(error: Error) {
    console.error('[DocBox] 畫面錯誤', error);
  }

  render() {
    if (this.state.error) {
      return (
        <div
          style={{
            height: '100%',
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            justifyContent: 'center',
            gap: 16,
            padding: 24,
            textAlign: 'center',
            color: 'var(--md-on-surface)',
            background: 'var(--md-surface)',
          }}
        >
          <span className="mi s20">sentiment_dissatisfied</span>
          <div className="t-title-medium">畫面發生錯誤</div>
          <pre
            style={{
              maxWidth: 560,
              maxHeight: 200,
              overflow: 'auto',
              fontFamily: 'var(--font-mono)',
              fontSize: 12,
              opacity: 0.7,
              textAlign: 'left',
              whiteSpace: 'pre-wrap',
            }}
          >
            {this.state.error.message}
          </pre>
          <button
            onClick={() => window.location.reload()}
            style={{
              padding: '10px 24px',
              borderRadius: 999,
              background: 'var(--md-primary)',
              color: 'var(--md-on-primary)',
            }}
          >
            重新載入
          </button>
        </div>
      );
    }
    return this.props.children;
  }
}

// ---------------------------------------------------------------- 外殼

/**
 * 外殼。
 *
 * 三件事：提供全域狀態、提供提示條、包住錯誤邊界。
 *
 * 提示條（snackbar）放在這裡而不是各畫面自己包，是因為
 * 「哪個畫面會用到提示」不是固定的——編輯器存檔、書櫃掃描、設定匯出
 * 都會跳。放在外殼等於一次解決，而且切換畫面時提示不會被連根拔掉
 * （不然「已儲存」會在回到首頁的瞬間消失）。
 *
 * 樣式全部由 `tokens.css` 的 `body` 撐起（`height: 100%` + `overflow: hidden`），
 * 所以每個畫面自己管捲動——這跟 Compose 每個 `LazyColumn` 各自捲動同一個模型。
 */
export function AppShell({children}: {children: ReactNode}) {
  return (
    <ErrorBoundary>
      <AppProvider>
        <SnackbarProvider>{children}</SnackbarProvider>
      </AppProvider>
    </ErrorBoundary>
  );
}
