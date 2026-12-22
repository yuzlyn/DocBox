import {catScheme, palettes} from '../theme/cat';
/**
 * 全域狀態。
 *
 * 一個 context 裝完所有東西，理由是這些狀態彼此高度耦合：換語言要重算字串、
 * 換種子色要重算配色、改字型要重繪筆記列表。拆成多個 context 只會讓
 * 「一次改動要觸發幾件事」散落在各處，而且會出現中間狀態（新配色 + 舊字串）。
 *
 * 寫入一律由此檔的動作函式負責，畫面不直接碰 localStorage / IndexedDB。
 */

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';

import {loadAllNotes, saveNote, deleteNotes} from '../data/db';
import {sortNotes, type Note} from '../data/note';
import {appStrings} from '../i18n/strings';
import {
  DEFAULT_SETTINGS,
  resolveLanguage,
  seedHex,
  type AppSettings,
  type Lang,
} from '../settings/model';
import {loadSettings, saveSettings} from '../settings/store';
import {isDarkMode} from '../theme/m3';
import {applyScheme} from '../theme/apply';
import {buildScheme, type ColorScheme} from '../theme/m3';

export type Section = 'notes' | 'library' | 'stats';

export interface Profile {
  nickname: string;
  email: string;
  github: string;
  avatarDataUrl: string;
}

const PROFILE_KEY = 'docbox.profile';
const EMPTY_PROFILE: Profile = {
  nickname: '',
  email: '',
  github: '',
  avatarDataUrl: '',
};

function loadProfile(): Profile {
  try {
    const raw = localStorage.getItem(PROFILE_KEY);
    if (!raw) return {...EMPTY_PROFILE};
    return {...EMPTY_PROFILE, ...(JSON.parse(raw) as Partial<Profile>)};
  } catch {
    return {...EMPTY_PROFILE};
  }
}

interface AppState {
  settings: AppSettings;
  strings: ReturnType<typeof appStrings>;
  lang: Lang;
  scheme: ColorScheme;
  isDark: boolean;
  notes: Note[];
  loaded: boolean;
  profile: Profile;
  section: Section;
  selectedTag: string;
  setSection: (section: Section) => void;
  /**
   * 首頁的「全部筆記 / 筆記本」子分區。
   *
   * 這個狀態原本住在 `HomeScreen` 裡，側欄用 `CustomEvent` 通知它切換。
   * 問題是從別的頁面點側欄時，`HomeScreen` 根本還沒掛載，
   * 事件打進空氣——使用者看到的就是「點了沒反應」。
   * 放進 store 之後，順序就無關了：先改狀態、再跳頁，兩件事互不依賴。
   */
  homeSection: 'notes' | 'notebooks';
  setHomeSection: (section: 'notes' | 'notebooks') => void;
  /** 側欄的排序鈕要能叫出首頁的排序面板，同樣不能靠事件。 */
  sortRequest: number;
  requestSort: () => void;
  setSelectedTag: (tag: string) => void;
  updateSettings: (patch: Partial<AppSettings>) => void;
  updateProfile: (patch: Partial<Profile>) => void;
  upsertNote: (note: Note) => Promise<boolean>;
  createNote: () => Note;
  removeNotes: (ids: string[]) => void;
}

const AppContext = createContext<AppState | null>(null);

export function AppProvider({children}: {children: ReactNode}) {
  const [settings, setSettings] = useState<AppSettings>(() => loadSettings());
  const [notes, setNotes] = useState<Note[]>([]);
  const [loaded, setLoaded] = useState(false);
  const [profile, setProfile] = useState<Profile>(loadProfile);
  const [section, setSection] = useState<Section>(() => {
    // 首頁顯示哪一區由設定決定（startPage）。
    return (loadSettings().homeTarget as Section) ?? 'notes';
  });
  const [selectedTag, setSelectedTag] = useState('');
  const [homeSection, setHomeSection] = useState<'notes' | 'notebooks'>(
    'notes',
  );
  const [sortRequest, setSortRequest] = useState(0);
  // 用序號而不是布林值：連按兩次也能各開一次面板。
  const requestSort = useCallback(() => setSortRequest(n => n + 1), []);

  const prefersDarkRef = useRef(false);
  const [prefersDark, setPrefersDark] = useState(false);

  // 系統深色偏好：使用者選「跟隨系統」時要即時反應，不能在載入時讀一次就定案。
  useEffect(() => {
    const query = window.matchMedia('(prefers-color-scheme: dark)');
    const sync = () => {
      prefersDarkRef.current = query.matches;
      setPrefersDark(query.matches);
    };
    sync();
    query.addEventListener('change', sync);
    return () => query.removeEventListener('change', sync);
  }, []);

  const isDark = useMemo(
    () =>
      settings.themeMode in palettes
        ? settings.themeMode !== 'Latte'
        : isDarkMode(settings.darkMode, prefersDark),
    [settings.darkMode, prefersDark, settings.themeMode],
  );

  const scheme = useMemo(() => {
    const base = buildScheme(seedHex(settings.seedColor), isDark);
    const mode = settings.themeMode;
    return mode === 'custom-seed' || mode === 'monet'
      ? base
      : catScheme(base, mode, settings.catAccent);
  }, [settings.seedColor, isDark, settings.themeMode, settings.catAccent]);

  // 配色只寫進 DOM，不進 React 樹：換色時整個畫面不必重繪。
  useEffect(() => {
    applyScheme(scheme, isDark);
  }, [scheme, isDark]);

  const lang = useMemo(
    () => resolveLanguage(settings.language),
    [settings.language],
  );
  const strings = useMemo(() => appStrings(lang), [lang]);

  // 語言也反映在 <html lang>，讓瀏覽器選對字型與斷行規則。
  useEffect(() => {
    document.documentElement.lang = lang;
  }, [lang]);

  // 初次載入筆記。
  useEffect(() => {
    let cancelled = false;
    loadAllNotes()
      .then(all => {
        if (!cancelled) setNotes(all);
      })
      .catch(() => {
        /* 讀不到就是空的，不擋開機 */
      })
      .finally(() => {
        if (!cancelled) setLoaded(true);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const updateSettings = useCallback((patch: Partial<AppSettings>) => {
    setSettings(prev => {
      const next = {...prev, ...patch};
      saveSettings(next);
      return next;
    });
  }, []);

  const updateProfile = useCallback((patch: Partial<Profile>) => {
    setProfile(prev => {
      const next = {...prev, ...patch};
      try {
        localStorage.setItem(PROFILE_KEY, JSON.stringify(next));
      } catch {
        /* 配額滿了（頭像可能很大）就只留在記憶體 */
      }
      return next;
    });
  }, []);

  const upsertNote = useCallback((note: Note) => {
    setNotes(prev => {
      const index = prev.findIndex(n => n.id === note.id);
      const next =
        index >= 0
          ? prev.map(n => (n.id === note.id ? note : n))
          : [note, ...prev];
      return next;
    });
    return saveNote(note).then(
      () => true,
      () => false,
    );
  }, []);

  const create = useCallback((): Note => {
    const now = Date.now();
    const note: Note = {
      id:
        typeof crypto !== 'undefined' && 'randomUUID' in crypto
          ? crypto.randomUUID()
          : `${now.toString(36)}-${Math.random().toString(36).slice(2, 10)}`,
      title: '',
      content: '',
      notebookTag: selectedTag,
      lastModified: now,
      createdAt: now,
      verticalLayout: null,
      writingGuide: null,
      backgroundPreset: null,
      backgroundInk: null,
      noteFont: null,
      contentUnavailable: false,
      sourceFormat: '',
    };
    setNotes(prev => [note, ...prev]);
    void saveNote(note).catch(() => {});
    return note;
  }, [selectedTag]);

  const removeNotes = useCallback((ids: string[]) => {
    setNotes(prev => prev.filter(n => !ids.includes(n.id)));
    void deleteNotes(ids).catch(() => {});
  }, []);

  const sortedNotes = useMemo(
    () => sortNotes(notes, settings.noteSort),
    [notes, settings.noteSort],
  );

  const value = useMemo<AppState>(
    () => ({
      settings,
      strings,
      lang,
      scheme,
      isDark,
      notes: sortedNotes,
      loaded,
      profile,
      section,
      selectedTag,
      setSection,
      homeSection,
      setHomeSection,
      sortRequest,
      requestSort,
      setSelectedTag,
      updateSettings,
      updateProfile,
      upsertNote,
      createNote: create,
      removeNotes,
    }),
    [
      settings,
      strings,
      lang,
      scheme,
      isDark,
      sortedNotes,
      loaded,
      profile,
      section,
      selectedTag,
      homeSection,
      sortRequest,
      requestSort,
      updateSettings,
      updateProfile,
      upsertNote,
      create,
      removeNotes,
    ],
  );

  return <AppContext.Provider value={value}>{children}</AppContext.Provider>;
}

export function useApp(): AppState {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error('useApp 必須在 <AppProvider> 內使用');
  return ctx;
}

export {DEFAULT_SETTINGS};
