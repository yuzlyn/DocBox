/**
 * 應用程式外殼：把路由接到畫面。
 *
 * 這個檔案是唯一知道「哪個網址對應哪個畫面」的地方。
 * 畫面本身不 import 彼此，全部由這裡接起來——
 * 否則編輯器遲早會為了「回到首頁」去 import 首頁，
 * 然後首頁為了「開筆記」再 import 編輯器，變成循環。
 *
 * 路由用 hash（`#/note/xxx`）而不是 History API：
 * PWA 離線時所有路徑都要能從同一個快取的 index.html 打開，
 * 用 History API 就得要求伺服器對每個路徑都回傳 index.html。
 * 而 DocBox 的筆記全存在本機，也沒有「分享連結給別人」的需求，
 * hash 的成本只是網址多一個 `#`。
 */
import {lazy, Suspense, useEffect, type ComponentType} from 'react';
import {useApp} from './state/app';
import {useRoute, navigate, type Route} from './shell';
import {HomeScreen} from './screens/HomeScreen';
import {Spinner} from './ui/components';
import {AppSidebar, useSidebarVisible} from './ui/AppSidebar';

/**
 * 延遲載入一個模組裡的「具名」匯出。
 *
 * React 的 `lazy` 只認預設匯出。這個專案的畫面一律用具名匯出
 * （和 Android 版一個畫面一個檔案、類名即匯出名的習慣對齊），
 * 所以需要這層轉接，而不是為了迎合 lazy 去把每個檔案都補一個 default。
 */
function lazyNamed<K extends string>(
  loader: () => Promise<Record<K, ComponentType>>,
  name: K,
) {
  return lazy(async () => ({default: (await loader())[name]}));
}

/**
 * 次要畫面拆出主 bundle。
 *
 * 首頁和編輯器是熱路徑，直接進主要 bundle；
 * 設定、閱讀器、統計這些一次只會開一個，拆出去讓首次載入少幾百 KB，
 * 對「手機上第一次開」這個場景差很多。
 */
const EditorScreen = lazyNamed(
  () => import('./screens/EditorScreen'),
  'EditorScreen',
);
const SourcePage = lazyNamed(
  () => import('./sources/SourcePage'),
  'SourcePage',
);
const SettingsScreen = lazyNamed(
  () => import('./screens/SettingsScreen'),
  'SettingsScreen',
);
const ThemeSettingsScreen = lazyNamed(
  () => import('./screens/SettingsDetail'),
  'ThemeSettingsScreen',
);
const DarkModeSettingsScreen = lazyNamed(
  () => import('./screens/SettingsDetail'),
  'DarkModeSettingsScreen',
);
const LanguageSettingsScreen = lazyNamed(
  () => import('./screens/SettingsDetail'),
  'LanguageSettingsScreen',
);
const LayoutSettingsScreen = lazyNamed(
  () => import('./screens/SettingsDetail'),
  'LayoutSettingsScreen',
);
const FontSettingsScreen = lazyNamed(
  () => import('./screens/SettingsDetail'),
  'FontSettingsScreen',
);
const FolderSettingsScreen = lazyNamed(
  () => import('./screens/SettingsDetail'),
  'FolderSettingsScreen',
);
const DictionarySettingsScreen = lazyNamed(
  () => import('./screens/SettingsDetail'),
  'DictionarySettingsScreen',
);
const CardSettingsScreen = lazyNamed(
  () => import('./screens/SettingsDetail'),
  'CardSettingsScreen',
);
const NoteBackgroundSettingsScreen = lazyNamed(
  () => import('./screens/SettingsDetail'),
  'NoteBackgroundSettingsScreen',
);
const StatsSettingsScreen = lazyNamed(
  () => import('./screens/SettingsDetail'),
  'StatsSettingsScreen',
);
const LibraryScreen = lazyNamed(
  () => import('./screens/LibraryScreen'),
  'LibraryScreen',
);
const ReaderScreen = lazyNamed(
  () => import('./screens/ReaderScreen'),
  'ReaderScreen',
);
/**
 * PDF 檢視器。
 *
 * 路由用 `/pdf` 而不是 `/pdf/:id`，原因在 `shell.tsx` 的 `parsePath` 不在
 * 這支檔案的改動範圍內 —— 它parse 不出 `/pdf/:id`，整條路徑會原樣落到
 * `screenFor` 的 `default`（首頁）。所以這裡只認 `/pdf`，`noteId` 由畫面
 * 自己從網址讀（見 `PdfScreen` 的 `readNoteIdFromHash`）。
 * 網址長什麼樣兩種都接受：`#/pdf/<id>` 或 `#/pdf?note=<id>`。
 */
const PdfScreen = lazyNamed(() => import('./screens/PdfScreen'), 'PdfScreen');
const SearchScreen = lazyNamed(
  () => import('./screens/SearchScreen'),
  'SearchScreen',
);
const StatsScreen = lazyNamed(
  () => import('./screens/StatsScreen'),
  'StatsScreen',
);
const ProfileScreen = lazyNamed(
  () => import('./screens/ProfileScreen'),
  'ProfileScreen',
);
const AuthorScreen = lazyNamed(
  () => import('./screens/AuthorScreen'),
  'AuthorScreen',
);
const HelpScreen = lazyNamed(
  () => import('./screens/HelpScreen'),
  'HelpScreen',
);
const SupportScreen = lazyNamed(
  () => import('./screens/SupportScreen'),
  'SupportScreen',
);

/** 載入中的填塞畫面。刻意只放 spinner，避免版面跳動。 */
function RouteFallback() {
  return (
    <div
      style={{
        display: 'grid',
        placeItems: 'center',
        height: '100%',
        background: 'var(--md-surface)',
      }}
    >
      <Spinner />
    </div>
  );
}

function screenFor(route: Route) {
  /**
   * PDF 檢視器要放在 switch 之前判斷。
   *
   * `parsePath` 不認得 `/pdf/:id`，會把整條路徑（連同 `?query`）原樣留在
   * `route.path` 裡，所以這裡用前綴比對，三種寫法都命中：
   * `/pdf`、`/pdf/<id>`、`/pdf?note=<id>`。
   */
  if (/^\/pdf(?:[/?]|$)/.test(route.path)) return <PdfScreen />;

  switch (route.path) {
    case '/note':
      return <EditorScreen />;
    case '/settings/caret':
    case '/settings/reading':
    case '/settings/cover':
    case '/settings':
      return <SettingsScreen />;
    case '/settings/sources':
    case '/settings/sources/add':
      return <SourcePage />;
    case '/settings/theme':
      return <ThemeSettingsScreen />;
    case '/settings/dark':
      return <DarkModeSettingsScreen />;
    case '/settings/language':
      return <LanguageSettingsScreen />;
    case '/settings/layout':
      return <LayoutSettingsScreen />;
    case '/settings/fonts':
      return <FontSettingsScreen />;
    case '/settings/folders':
      return <FolderSettingsScreen />;
    case '/settings/dictionaries':
      return <DictionarySettingsScreen />;
    case '/settings/card':
      return <CardSettingsScreen />;
    case '/settings/background':
      return <NoteBackgroundSettingsScreen />;
    case '/settings/stats':
      return <StatsSettingsScreen />;
    case '/search':
      return <SearchScreen />;
    case '/library/folders':
    case '/library':
      return <LibraryScreen />;
    case '/reader':
      return <ReaderScreen />;
    case '/stats':
      return <StatsScreen />;
    case '/profile':
      return <ProfileScreen />;
    case '/author':
      return <AuthorScreen />;
    case '/help':
      return <HelpScreen />;
    case '/support':
      return <SupportScreen />;
    default:
      return <HomeScreen />;
  }
}

export function App() {
  const route = useRoute();
  const {loaded, lang} = useApp();
  const sidebarVisible = useSidebarVisible();

  /**
   * 沒有 History API，返回鍵的行為要自己補。
   *
   * 手機的實體／手勢返回在 PWA 裡是 `popstate`，
   * 而 hash 變更本身不觸發 popstate——所以直接監聽 hashchange 就夠，
   * 這裡只需要確保「瀏覽器上一頁」不會把使用者留在一個空白的 `#` 上。
   */
  useEffect(() => {
    const onPop = () => {
      if (!window.location.hash) navigate('/');
    };
    window.addEventListener('popstate', onPop);
    return () => window.removeEventListener('popstate', onPop);
  }, []);

  /**
   * 語言變更時同步 `<html lang>`。
   *
   * 影響兩件事：螢幕閱讀器的發音，
   * 以及 CJK 文字的標點擠壓行為會跟著語言走。
   */
  useEffect(() => {
    document.documentElement.lang =
      lang === 'zh-TW' ? 'zh-Hant' : lang === 'zh-CN' ? 'zh-Hans' : lang;
  }, [lang]);

  // 首頁等筆記讀完再畫，避免「沒有筆記」的空狀態閃一下又變成有筆記。
  if (!loaded && route.path === '/') return <RouteFallback />;

  /**
   * 側欄放在這裡，跟 Android 的 `MainActivity` 同一個位置。
   *
   * 它是「外殼」而不是「某一頁的一部分」：切頁時它不動，
   * 選中項跟著路由換。之前放在首頁／書櫃／統計裡各畫一份，
   * 結果是三個長得不太一樣的側欄，而且設定頁完全沒有導覽入口。
   */
  return (
    <div className={`app-shell ${sidebarVisible ? 'with-sidebar' : ''}`}>
      {sidebarVisible ? <AppSidebar /> : null}
      {/*
        key 換成路徑 = 換頁時整棵子樹重掛，轉場才會播。
        只加 CSS class 而不改 key 的話，React 會沿用舊節點，
        動畫連一次都不會跑——這是 React 上做路由轉場最常見的坑。
      */}
      <div className="app-shell-content">
        <Suspense fallback={<RouteFallback />}>
          <div
            key={route.noteId ?? route.bookId ?? route.shelf ?? route.path}
            className="page-enter app-shell-page"
            data-path={route.path}
          >
            {screenFor(route)}
          </div>
        </Suspense>
      </div>
    </div>
  );
}

export {App as default};
