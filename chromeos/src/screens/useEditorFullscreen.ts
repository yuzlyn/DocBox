import {useEffect, useRef, useState} from 'react';

// 沿用 desktop-port 的瀏覽器全螢幕流程。不能使用全螢幕 API 時保留視窗內沉浸編輯。
export function useEditorFullscreen() {
  const [fullscreen, setFullscreen] = useState(false);
  const entering = useRef<Promise<void> | null>(null);

  useEffect(() => {
    const sync = () =>
      setFullscreen(document.fullscreenElement === document.documentElement);
    document.addEventListener('fullscreenchange', sync);
    return () => {
      document.removeEventListener('fullscreenchange', sync);
      if (document.fullscreenElement === document.documentElement)
        void document.exitFullscreen().catch(() => {});
    };
  }, []);

  async function leave() {
    setFullscreen(false);
    await entering.current;
    if (document.fullscreenElement === document.documentElement)
      await document.exitFullscreen().catch(() => {});
  }

  function toggle() {
    if (fullscreen || entering.current) return void leave();
    setFullscreen(true);
    if (document.fullscreenEnabled) {
      entering.current = document.documentElement
        .requestFullscreen({navigationUI: 'hide'})
        .catch(() => {})
        .finally(() => {
          entering.current = null;
        });
    }
  }
  return {fullscreen, toggle, leave};
}
