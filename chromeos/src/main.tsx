import "@fontsource-variable/roboto";
/**
 * React 進入點。
 *
 * 這個檔只做四件事：掛載、套主題、註冊 Service Worker、攔截「這是第二次載入」。
 * 所有畫面邏輯都在 `<App>` 底下。
 */

import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';

import { App } from './App';
import { AppShell } from './shell';
import './styles/tokens.css';
import './preview/preview.css';
import "./styles/mochi.css";

const container = document.getElementById('root');
if (!container) throw new Error('找不到 #root');

createRoot(container).render(
  <StrictMode>
    <AppShell>
      <App />
    </AppShell>
  </StrictMode>,
);

// Service Worker：只在 production build 註冊。
// dev 伺服器的模組圖每秒都在變，快取它只會製造「改了沒反應」的假象。
if ('serviceWorker' in navigator && import.meta.env.PROD) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => {
      /* 安裝失敗（例如用 http 開局域網 IP）不影響功能，只是不能離線 */
    });
  });
}
