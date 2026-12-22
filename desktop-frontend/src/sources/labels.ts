const words = {
  searchBooks: [
    '搜尋書籍或作者',
    '搜索书籍或作者',
    'Search books or authors',
    'Rechercher un livre',
  ],
  title: ['書名', '书名', 'Title', 'Titre'],
  format: ['格式', '格式', 'Format', 'Format'],
  added: ['加入日期', '添加日期', 'Date added', 'Date d’ajout'],
  online: ['線上', '在线', 'Online', 'En ligne'],
  onlineResults: [
    '線上搜尋結果',
    '在线搜索结果',
    'Online results',
    'Résultats en ligne',
  ],
  failures: [
    '搜尋失敗的書源',
    '搜索失败的书源',
    'Unavailable sources',
    'Sources indisponibles',
  ],
  selectFiles: [
    '選取本機書籍',
    '选择本地书籍',
    'Select local books',
    'Sélectionner les livres locaux',
  ],
  noBooks: [
    '找不到符合的書籍',
    '未找到匹配的书籍',
    'No matching books',
    'Aucun livre correspondant',
  ],
  noSources: [
    '尚未新增書源',
    '尚未添加书源',
    'No sources yet',
    'Aucune source',
  ],
  noEnabled: [
    '沒有已啟用的書源',
    '没有已启用的书源',
    'No enabled sources',
    'Aucune source activée',
  ],
  sourceData: [
    '書源網址或規則',
    '书源网址或规则',
    'Source URL or rules',
    'Adresse ou règles de la source',
  ],
  results: ['搜尋結果', '搜索结果', 'Results', 'Résultats'],
  removed: ['已刪除書源', '已删除书源', 'Source removed', 'Source supprimée'],
  removeSource: [
    '刪除此書源？',
    '删除此书源？',
    'Remove this source?',
    'Supprimer cette source ?',
  ],
  removeHint: [
    '已下載的章節會保留，未下載的內容將無法讀取。',
    '已下载的章节会保留，未下载的内容将无法读取。',
    'Downloaded chapters will remain available. You won’t be able to load new chapters.',
    'Les chapitres téléchargés resteront disponibles. Vous ne pourrez plus en charger de nouveaux.',
  ],
  deleteOffline: [
    '從書庫移除並刪除已下載的章節？',
    '从书库移除并删除已下载的章节？',
    'Remove from the library and delete downloaded chapters?',
    'Retirer de la bibliothèque et supprimer les chapitres téléchargés ?',
  ],
  verifySite: [
    '登入前請核對站點網址。登入狀態僅保留到程式關閉。',
    '登录前请核对站点网址。登录状态仅保留到程序关闭。',
    'Check the site address before signing in. You’ll be signed out when you quit.',
    'Vérifiez l’adresse avant de vous connecter. La session se termine à la fermeture de l’application.',
  ],
  imported: ['已匯入', '已导入', 'Imported', 'Importées'],
  retry: ['再試一次', '重试', 'Try again', 'Réessayer'],

  priority: ['優先搜尋', '优先搜索', 'Search first', 'Rechercher en priorité'],
  PRIORITY_LIMIT: [
    '最多可設定 32 個優先書源',
    '最多可设置 32 个优先书源',
    'Choose up to 32 priority sources',
    '32 sources prioritaires maximum',
  ],
  defaults: ['預設選擇', '默认选择', 'Use defaults', 'Par défaut'],
  scope: [
    '每次最多 32 個書源',
    '每次最多 32 个书源',
    'Up to 32 sources per search',
    '32 sources par recherche maximum',
  ],
  add: ['新增書源', '新增书源', 'Add source', 'Ajouter une source'],
  manage: ['管理書源', '管理书源', 'Manage sources', 'Gérer les sources'],
  file: ['從檔案匯入', '从文件导入', 'Import from file', 'Importer un fichier'],
  import: ['匯入書源', '导入书源', 'Import sources', 'Importer les sources'],
  filter: ['搜尋書源', '搜索书源', 'Filter sources', 'Filtrer les sources'],
  choose: ['選擇書源', '选择书源', 'Choose sources', 'Choisir les sources'],
  search: [
    '搜尋線上書源',
    '搜索在线书源',
    'Search online',
    'Recherche en ligne',
  ],
  check: ['檢查書源', '检查书源', 'Test source', 'Tester la source'],
  keyword: ['關鍵字', '关键词', 'Keyword', 'Mot-clé'],
  update: ['更新訂閱', '更新订阅', 'Update subscription', 'Actualiser'],
  enable: ['啟用', '启用', 'Enabled', 'Activée'],
  off: ['已停用', '已停用', 'Disabled', 'Désactivée'],
  remove: ['刪除', '删除', 'Remove', 'Supprimer'],
  cancel: ['取消', '取消', 'Cancel', 'Annuler'],
  back: ['返回', '返回', 'Back', 'Retour'],
  login: ['登入', '登录', 'Sign in', 'Connexion'],
  logout: ['登出', '退出登录', 'Sign out', 'Déconnexion'],
  signed: ['已登入', '已登录', 'Signed in', 'Connecté'],
  AUTH: ['需登入', '需登录', 'Sign in required', 'Connexion requise'],
  optional: [
    '可選擇登入',
    '可选择登录',
    'Optional sign-in',
    'Connexion facultative',
  ],
  account: ['帳號', '账号', 'Account', 'Compte'],
  password: ['密碼', '密码', 'Password', 'Mot de passe'],
  address: ['站點網址', '站点网址', 'Site URL', 'Adresse du site'],
  more: ['更多結果', '更多结果', 'More results', 'Plus de résultats'],
  saved: ['已加入書庫', '已加入书库', 'In library', 'Dans la bibliothèque'],
  save: ['加入書庫', '加入书库', 'Add to library', 'Ajouter à la bibliothèque'],
  download: ['下載', '下载', 'Download', 'Télécharger'],
  all: ['全部下載', '全部下载', 'Download all', 'Tout télécharger'],
  read: ['閱讀', '阅读', 'Read', 'Lire'],
  refresh: [
    '更新目錄',
    '更新目录',
    'Refresh chapters',
    'Actualiser les chapitres',
  ],
  next: ['下一章', '下一章', 'Next chapter', 'Chapitre suivant'],
  prev: ['上一章', '上一章', 'Previous chapter', 'Chapitre précédent'],
  done: ['已完成', '已完成', 'Done', 'Terminé'],
  skip: ['略過', '跳过', 'Skipped', 'Ignorées'],
  clear: ['清除選擇', '清空选择', 'Clear selection', 'Désélectionner'],
  select: ['全選', '全选', 'Select all', 'Tout sélectionner'],
  empty: ['找不到結果', '未找到结果', 'No results', 'Aucun résultat'],
  busy: ['處理中…', '处理中…', 'Working…', 'En cours…'],
  loginError: ['登入失敗', '登录失败', 'Sign-in failed', 'Échec de connexion'],
  VERIFY: [
    '網站要求瀏覽器驗證',
    '网站要求浏览器验证',
    'Browser verification required',
    'Vérification dans le navigateur requise',
  ],
  TIMEOUT: ['連線逾時', '连接超时', 'Timed out', 'Délai dépassé'],
  NETWORK: [
    '無法連線',
    '无法连接',
    'Connection failed',
    'Connexion impossible',
  ],
  ADDRESS: [
    '請確認公開 HTTPS 網址',
    '请确认公开 HTTPS 网址',
    'Check public HTTPS URL',
    'Vérifiez l’adresse HTTPS publique',
  ],
  RULE: [
    '不支援這份書源規則',
    '不支持此书源规则',
    'Unsupported source rules',
    'Règles non prises en charge',
  ],
  FILE: [
    '沒有可用的檔案',
    '没有可用的文件',
    'No supported file',
    'Aucun fichier compatible',
  ],
  EMPTY: [
    '找不到內容',
    '找不到内容',
    'No content found',
    'Contenu introuvable',
  ],
  DISABLED: [
    '書源已停用或刪除',
    '书源已停用或删除',
    'Source disabled or removed',
    'Source désactivée ou supprimée',
  ],
  LIMIT: ['超過上限', '超出限制', 'Limit exceeded', 'Limite dépassée'],
  SERVICE: [
    '請啟動本機 DocBox 服務',
    '请启动本机 DocBox 服务',
    'Start the local DocBox service',
    'Démarrez le service local DocBox',
  ],
  storage: [
    '無法儲存',
    '无法保存',
    'Storage unavailable',
    'Stockage indisponible',
  ],
};
export function labels(locale: string) {
  const i = ['zh-TW', 'zh-CN', 'en-US', 'fr-FR'].indexOf(locale);
  return Object.fromEntries(
    Object.entries(words).map(([key, v]) => [key, v[i] || v[2]]),
  ) as Record<keyof typeof words, string>;
}
export function explain(e: unknown, t: ReturnType<typeof labels>) {
  const error = e instanceof Error ? e.message : '';
  const [code, num] = error.split(' ');
  if (e instanceof DOMException) return t.storage;
  if (code === 'HTTP') return error;
  if (code === 'VERIFY') return `${t.VERIFY} · HTTP ${num}`;
  if (['DNS', 'TLS', 'REDIRECT'].includes(code))
    return `${t.NETWORK} · ${code}`;
  return Object.hasOwn(t, code)
    ? t[code as keyof typeof t]
    : e instanceof TypeError
      ? t.NETWORK
      : t.RULE;
}
