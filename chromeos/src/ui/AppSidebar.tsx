import {useEffect, useState} from 'react';
import {Icon} from './Icon';
import {IconButton} from './components';
import {navigate, useRoute} from '../shell';
import {useApp} from '../state/app';
import {SideBarWidth, useExpandedSideBar} from '../theme/tokens';
export function useSidebarVisible(): boolean {
  const [wide, setWide] = useState(() =>
    useExpandedSideBar(innerWidth, innerHeight),
  );

  useEffect(() => {
    const check = () =>
      setWide(useExpandedSideBar(window.innerWidth, window.innerHeight));
    check();
    window.addEventListener('resize', check);
    window.addEventListener('orientationchange', check);
    return () => {
      window.removeEventListener('resize', check);
      window.removeEventListener('orientationchange', check);
    };
  }, []);

  return wide;
}

/** 側欄本身。外殼只在天寬 ≥ 840 且橫向時渲染它。 */
export function AppSidebar() {
  const {
    strings: s,
    settings,
    selectedTag,
    setSection,
    setSelectedTag,
    homeSection,
    setHomeSection,
    requestSort,
    updateSettings,
    profile,
  } = useApp();
  const route = useRoute();

  const onNotes = route.path === '/';
  const nickname = profile.nickname.trim();

  return (
    <aside
      className="app-sidebar"
      style={{'--sidebar-width': SideBarWidth + 'px'} as React.CSSProperties}
      aria-label={s.appName}
    >
      <header className="sidebar-head">
        <div className="sidebar-brand t-title-large">{s.appName}</div>

        <div className="sidebar-actions">
          {/*
          排版與排序是「首頁」的動作：在設定、統計、說明頁按了沒有意義。
          Android 版用 `pageTools` 參數把它們藏起來，這裡照做。
        */}
          {onNotes || route.path === '/library' ? (
            <>
              <IconButton
                icon={settings.noteLayout === 'masonry' ? 'list' : 'grid_on'}
                label={s.toggleLayout}
                onClick={() =>
                  updateSettings({
                    noteLayout:
                      settings.noteLayout === 'masonry' ? 'list' : 'masonry',
                  })
                }
              />
              <IconButton
                icon="sort"
                label={s.sort}
                onClick={
                  onNotes
                    ? requestSort
                    : () =>
                        window.dispatchEvent(new Event('docbox:library-sort'))
                }
              />
            </>
          ) : null}
        </div>
      </header>
      <nav className="sidebar-nav">
        <SidebarEntry
          icon="search"
          label={s.searchPageTitle}
          active={route.path === '/search'}
          onClick={() => navigate('/search')}
        />
        <SidebarEntry
          icon="notes"
          label={s.allNotes}
          active={onNotes && homeSection === 'notes' && !selectedTag}
          onClick={() => {
            // 先改 store 再換頁：順序反過來的話，HomeScreen 還沒掛載就收不到通知。
            setSection('notes');
            setHomeSection('notes');
            setSelectedTag('');
            navigate('/');
          }}
        />

        <SidebarEntry
          icon="folder"
          label={s.notebooks}
          active={onNotes && homeSection === 'notebooks'}
          onClick={() => {
            setSection('notes');
            setHomeSection('notebooks');
            setSelectedTag('');
            navigate('/');
          }}
        />
        <SidebarEntry
          icon="menu_book"
          label={s.library}
          active={route.path.startsWith('/library')}
          onClick={() => navigate('/library')}
        />
        {settings.statsEnabled ? (
          <SidebarEntry
            icon="insights"
            label={s.stats}
            active={route.path === '/stats'}
            onClick={() => navigate('/stats')}
          />
        ) : null}
        <div className="sidebar-divider" />

        <SidebarEntry
          icon="settings"
          label={s.settingsTitle}
          active={route.path.startsWith('/settings')}
          onClick={() => navigate('/settings')}
        />
        <SidebarEntry
          icon="help"
          label={s.help}
          active={route.path === '/help'}
          onClick={() => navigate('/help')}
        />
        <SidebarEntry
          icon="person"
          label={s.authorTitle}
          active={route.path === '/author'}
          onClick={() => navigate('/author')}
        />
      </nav>

      <button className="sidebar-profile" onClick={() => navigate('/profile')}>
        <span className="sidebar-avatar">
          {profile.avatarDataUrl ? (
            <img src={profile.avatarDataUrl} alt="" />
          ) : (
            <Icon name="person" size={20} />
          )}
        </span>
        <span className="t-title-medium sidebar-profile-name">
          {nickname || s.profileTitle}
        </span>
      </button>
    </aside>
  );
}

function SidebarEntry({
  icon,
  label,
  active = false,
  small = false,
  onClick,
}: {
  icon: Parameters<typeof Icon>[0]['name'];
  label: string;
  active?: boolean;
  small?: boolean;
  onClick: () => void;
}) {
  return (
    <button
      className={`sidebar-entry ${active ? 'active' : ''} ${small ? 'small' : ''}`.trim()}
      onClick={onClick}
      aria-current={active ? 'page' : undefined}
    >
      <Icon name={icon} size={small ? 18 : 22} />
      <span className="sidebar-entry-label t-title-small">{label}</span>
    </button>
  );
}
