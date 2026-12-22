# DocBox 桌面版后端

Windows 安装版由 [桌面前端打包脚本](../desktop-frontend/README.md) 自动集成此模块、JRE 21 和 H2。没有显式配置数据库 URL 时，安装版使用本地文件 `%LOCALAPPDATA%\DocBox\docbox.mv.db`，不需要手动建库。服务只监听动态分配的本机端口，由 Electron 为请求添加临时令牌，退出后自动关闭。下文的 MySQL 及固定端口说明适用于独立运行的开发服务。

把 DocBox（Android 上的 Markdown 笔记 + 电子书阅读器）的后端逻辑移植到 Windows：
本地 HTTP 服务 + MySQL，供桌面端前端（Compose Desktop / Electron / WPF 均可）调用。

本模块**只负责后端**：

- 不做界面、不做排版渲染；
- 不负责 PDF / PNG 导出的像素级渲染（那属于前端）；
- 不内置词典数据、不做手机端数据迁移（结构就绪，数据由使用者按需导入）。

## 技术栈

| 类别 | 选择 | 与手机版的对应 |
|---|---|---|
| 语言 | Kotlin 2.2.10 / JVM 21 | 同手机版，领域代码可直接复用 |
| HTTP | JDK 内建 `com.sun.net.httpserver` | 无（手机版是 Activity/ViewModel） |
| 存储 | MySQL 8.0 + JDBC（HikariCP） | Room + SharedPreferences + DataStore |
| JSON | Jackson | Gson |
| HTML / CSV | jsoup / Apache Commons CSV | 同 |
| 文件 | `java.nio.file` | SAF / `content://` |
| PDF 文本 | Apache PDFBox 2.0 | PDFBox-Android |
| 词典归档 | commons-compress + xz | 同 |

## 目录

```
desktop-backend/
├── build.gradle.kts             # 依赖与打包
├── config/application.example.properties
├── scripts/init-db.ps1          # 建库 + 导入 schema
├── src/main/resources/db/schema.sql
├── src/main/kotlin/
│   ├── com/yuzlyn/docbox/desktop/        # 桌面外壳
│   │   ├── Main.kt                       # 入口
│   │   ├── App.kt                        # 依赖装配 + 启动引导
│   │   ├── config/AppConfig.kt
│   │   ├── db/                           # MySQL 仓库与迁移
│   │   └── http/ApiServer.kt, Json.kt    # REST API
│   └── com/yuzlyn/mdeditor/data/         # 从手机版移植的领域层
│       ├── book/                         # EPUB/MOBI/FB2 解析、书库、阅读进度
│       ├── dictionary/                   # 词库包、StarDict、查词
│       ├── importer/                     # DOCX/HTML/PDF/TXT 导入
│       ├── export/                       # Markdown/TXT/DOCX 导出
│       ├── stats/                        # 阅读统计（快照与聚合）
│       ├── repository/                   # 笔记合并与仓储
│       └── …                             # 笔记文件 IO、附件、自动保存
└── src/test/                    # 从手机版复用的 JVM 单测
```

## 快速开始

前置：JDK 21、MySQL 8.0、Windows。

```powershell
cd desktop-backend

# 1. 建库并导入结构（会提示输入密码，脚本参数见文件头）
.\scripts\init-db.ps1 -User root -Password 你的密码

# 2. 写配置（可选；不写就用默认值 + 环境变量）
#    默认：dataDir=%LOCALAPPDATA%\DocBox，notesDir=%USERPROFILE%\Documents\DocBox
copy config\application.example.properties "$env:APPDATA\DocBox\config.properties"

# 3. 启动
.\gradlew.bat run
# 或先打包：.\gradlew.bat installDist  → build\install\docbox-desktop-backend\bin\
```

启动后可访问：

```powershell
curl http://127.0.0.1:8765/api/health
```

环境变量（优先级高于配置文件）：

| 变量 | 说明 |
|---|---|
| `DOCBOX_DB_URL` / `DOCBOX_DB_USER` / `DOCBOX_DB_PASSWORD` | MySQL 连接 |
| `DOCBOX_HOST` / `DOCBOX_PORT` | 监听地址与端口（默认 127.0.0.1:8765） |
| `DOCBOX_DATA_DIR` / `DOCBOX_NOTES_DIR` | 应用数据目录 / 笔记目录 |
| `DOCBOX_CONFIG` | 指定配置文件路径 |

## HTTP API

所有响应统一为 `{"ok":true,"data":…}` 或 `{"ok":false,"error":{"code":…,"message":…}}`。
笔记 id 是相对笔记根目录的路径，放在查询参数里（例：`?id=sub/note_20260101_120000.md`）。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/health` | 健康检查 |
| GET/PATCH | `/api/settings` | 读取 / 局部更新应用设置 |
| GET/PATCH | `/api/profile` | 名片资料 |
| GET | `/api/notes?tag=&sort=` | 笔记列表（`sort=custom/created/modified`） |
| POST | `/api/notes/scan` | 重新扫描笔记目录并合并 |
| POST | `/api/notes/create` | 新建 `.md`（`{title, notebookTag}`） |
| GET/PUT/DELETE | `/api/notes/item?id=` | 读取 / 保存 / 删除一篇笔记 |
| PATCH | `/api/notes/layout?id=` | 单篇排版：`verticalLayout`、`writingGuide`、`backgroundPreset`、`backgroundInk`、`noteFont`；省略保留，`null` 恢复全局设定。不改 Markdown 文件。 |
| POST | `/api/books/export` | `ids` 为书籍 ID 数组。复制原档至导出目录，不覆盖同名文件。 |
| GET/PUT/DELETE | `/api/notes/draft?id=` | 未落盘草稿 |
| POST | `/api/notes/image?id=` | 插入图片（`{path}`，复制进 `images/`） |
| POST | `/api/import` | 导入文档为笔记（`{path}`） |
| POST | `/api/export` | 导出（`{id, format}`，`markdown/txt/docx`） |
| GET | `/api/books` | 书架与来源目录 |
| POST | `/api/books/import` | 导入一本书（`{path}`） |
| DELETE | `/api/books/item?id=` | 删除书 |
| POST/DELETE | `/api/books/folder` | 登记 / 移除来源目录 |
| GET | `/api/books/meta?id=` | 书名、作者、目录、章数 |
| GET | `/api/books/chapter?id=&index=` | 章节 HTML 片段 |
| GET | `/api/books/resource?id=&key=` | 章节内图片 / CSS |
| GET | `/api/books/cover?id=` | 封面 |
| GET/PUT | `/api/books/progress?id=` | 阅读进度（按键为书名+作者+章数的摘要） |
| GET | `/api/dictionaries` | 已安装词典 |
| POST | `/api/dictionaries/import` | 导入词典（`{paths, kind}`） |
| POST | `/api/dictionaries/bundled` | 展开内置词典（`{path}`） |
| POST | `/api/dictionaries/lookup` | 查词（`{term, kind}`） |
| GET | `/api/stats?from=&to=` | 阅读统计（总量 / 排行 / 热力图） |
| POST | `/api/stats/record` | 记录一次事件（`{kind, key, name, value}`） |
| DELETE | `/api/stats` | 清空统计 |
| GET | `/api/fonts` | 字体库（文件列表 + 元数据 + 系统字体） |
| POST | `/api/fonts/import` | 导入字体（`{path}`） |
| DELETE | `/api/fonts/item?file=` | 删除字体 |
| GET | `/api/backgrounds` | 背景图库（文件列表 + 元数据） |
| POST | `/api/backgrounds/import` | 导入背景图（`{path}`） |
| DELETE | `/api/backgrounds/item?path=` | 删除背景图 |

## 从手机版移植了什么

**直接复用（纯 Kotlin，逻辑零改动）**

- `book/`：`Book`、`BookFormat`、`ChapterHtml`（含 `ReaderMode` / 直排分页脚本）、`CornerQuotes`、
  `EpubBook`、`MobiBook`、`MobiCodec`、`Fb2Book`、`ReaderFontCss`、`ReaderPaths`、`ReadingTheme`
- `dictionary/`：`DictionaryPack`（DXDC01 词库包）、`StarDictReader`、`DictionaryParser`、
  `DictionaryQuery`、`DictionaryArchive`、`DictionaryKind`、`DictionaryModel`
- `importer/`：`DocxReader`、`HtmlReader`
- `export/`：`DocxWriter`、`NoteExportFormat`、`CellTextLayout`、`ExportCard`
- `stats/StatsLog`、`note/TaskLines`、`repository/NoteMerge`、`NoteModel`

**改了 IO（Android API → JVM）**

| 手机版 | 桌面版 |
|---|---|
| `SafNoteDataSource`（SAF） | `FsNoteDataSource`（`Path`，原子写入 + 长度校验） |
| `NoteRepository`（Room） | `NoteRepository`（JDBC，接口不变） |
| `BookLibrary`（SAF 目录 + SharedPreferences） | `BookLibrary`（本地目录 + MySQL） |
| `BookOpener`（content:// 转缓存） | `BookOpener`（本地路径直接打开） |
| `ReadingProgressStore`（SharedPreferences） | 同名，改存 `reading_progress` 表 |
| `DictionaryStore`（assets） | 同名，从 `dictionaries/` 目录读取 |
| `StatsStore`（追加日志文件） | 同名，改存 `stats_rows` 表 |
| `AppSettingsPreferences` / `ProfilePreferences`（DataStore） | `SettingsStore` / `ProfileStore`（MySQL 单行表） |
| `FontStore` / `BackgroundStore`（filesDir） | 同名，改用 `Path` |
| `NoteAttachments`（DocumentsContract） | 同名，改用 `Path` |
| `DocumentImporter`（PDFBox-Android） | 同名，改用 Apache PDFBox |
| `NoteExportManager`（FileProvider） | 同名，改为写 `exports/` 目录 |

**没有移植**

- `ui/` 全部、`NoteDocumentRenderer`（PDF/PNG 的 Canvas 排版）、`ExportTheme`（Android 图形类）；
- 更新检查（`data/update` 里的网络请求）；
- 手机端数据迁移脚本（schema 已对齐字段，需要时另行编写）。

## 数据存放

```
%LOCALAPPDATA%\DocBox\
├── books\                 # 书库文件（导入时复制进来）
├── fonts\                 # 导入的 ttf/otf
├── note_backgrounds\      # 背景图
├── dictionaries\          # DXDC01 词库包 + trad-simp.tsv
├── bundled-dictionaries\  # 内置词典来源（可选，手动放置）
├── cache\  exports\  tmp\

%USERPROFILE%\Documents\DocBox\   # 笔记 .md 文件（用户可见）
```

MySQL 里存的是元数据：`notes`、`note_drafts`、`app_settings`、`profile`、`books`、
`book_folders`、`book_ignored`、`reading_progress`、`stats_rows`、`dictionary_packs`、
`fonts`、`note_backgrounds`。表结构见 `src/main/resources/db/schema.sql`。

### 内置词典

手机版的六本词典在 `app/src/main/assets/dictionaries/*.bin`（约 80 MB）。
桌面版不把它们打进 JAR：把需要的 `.bin` 与 `trad-simp.tsv` 复制到
`%LOCALAPPDATA%\DocBox\bundled-dictionaries\`，然后启动（或调用
`POST /api/dictionaries/bundled`）即可展开。缺哪本跳过哪本，不影响其他功能。

## 测试

使用 JDK 21。`check` 同时运行 Spotless 和单元测试。只检查格式可用 `.\gradlew.bat spotlessCheck`，自动排版可用 `.\gradlew.bat spotlessApply`。

```powershell
.\gradlew.bat check --continue
```

复用手机版的 JVM 单测：笔记合并规则、统计聚合、DOCX/HTML 导入、EPUB/MOBI/FB2 解析、
词典包与 StarDict、章节 HTML、任务行、导出布局等，共 100+ 条。
