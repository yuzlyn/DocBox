# DocBox 桌面端移植 · 数据库设计与实现报告

> **项目名称**：DocBox 桌面端个人知识管理系统（Markdown 笔记 + 多格式电子书阅读器）  
> **数据库平台**：MySQL 8.0（实测版本 `8.0.28`，`InnoDB` 引擎，`utf8mb4` 字符集）  
> **后端接口层**：Kotlin / JVM 21 + JDK HttpServer + Jackson + JDBC / HikariCP（`127.0.0.1:8765`，42 个 REST 端点）  
> **文档状态**：定稿（汇总 [01-概念设计.md](file:///d:/DocBox/docs/database/01-概念设计.md) 至 [05-测试验证.md](file:///d:/DocBox/docs/database/05-测试验证.md) 并补充工程权衡章节）

---

## 一、应用背景与系统需求分析

### 1.1 应用背景
**DocBox** 原为 Android 端个人知识管理应用，提供 Markdown 笔记编辑与自动保存、多格式文档导入导出、电子书书库管理与阅读（EPUB / MOBI / FB2）、多语言词典查词、阅读与编辑统计及个性化主题/字体/背景配置。  
在向 Windows 桌面端移植的过程中，团队将原本分散在 Android 端的 **Room SQLite、SharedPreferences、DataStore 与追加日志文件** 统一重构为 **“本地文件系统 + MySQL 8.0 关系型数据库”混合存储架构**：

```text
+-----------------------+       HTTP JSON (127.0.0.1:8765)       +----------------------------------+
|  Windows 桌面前端 UI  | <------------------------------------> |  desktop-backend (Kotlin/JVM 21) |
|     (前端同学开发)     |          42 个 REST API 端点           |  JDK HttpServer + Jackson + JDBC |
+-----------------------+                                        +----------------+-----------------+
                                                                                  |
                                               +----------------------------------+------------------------+
                                               v                                                           v
                                +-----------------------------+                         +---------------------------------+
                                |     MySQL 8.0 (docbox)      |                         |           本地文件系统           |
                                |  结构化元数据 / 进度 / 统计  |                         |  笔记 .md / 电子书 / DXDC01词库 |
                                |  设置 / 名片 / 草稿 / 审计   |                         |  字体 / 背景图 / 导出文件       |
                                +-----------------------------+                         +---------------------------------+
```

- **本地文件系统负责**：用户可直接打开编辑的 `.md` 笔记源文件与插图、大体积电子书原文件、38MB 级 DXDC01 二进制词库、字体文件（`.ttf/.otf`）、背景图片与导出文件。
- **MySQL 8.0 负责**：结构化业务元数据、未落盘草稿、书库目录关系、阅读进度快照、按日聚合统计事实、全局应用设置与个人名片、结构版本与变更审计。

### 1.2 功能模块与数据存储映射

| 功能模块 | 核心业务能力 | MySQL 表 | 本地文件存放 | 原 Android 存储 |
|---|---|---|---|---|
| 笔记与草稿 | 列表/标签筛选/排序、CRUD、自动保存草稿、目录扫描合并、插图 | `notes`, `note_drafts` | `%USERPROFILE%\Documents\DocBox\*.md` 及 `images\` | Room（`mdeditor_notes` / `mdeditor_note_drafts`） |
| 文档导入导出 | 导入 DOCX/PDF/MD/TXT/HTML 为笔记；导出 MD/TXT/DOCX | `notes`（`source_format`/`source_uri`） | `exports\` | SAF + FileProvider |
| 书库与阅读器 | 书籍导入、来源目录登记与扫描、删除忽略名单、阅读进度恢复 | `book_folders`, `books`, `book_ignored`, `reading_progress` | `%LOCALAPPDATA%\DocBox\books\` | SharedPreferences |
| 词典查词 | 6 种语言方向 DXDC01 / StarDict 词库包管理与二分查词 | `dictionary_packs` | `%LOCALAPPDATA%\DocBox\dictionaries\*.bin` | Assets + 文件目录 |
| 阅读与编辑统计 | 按日记录阅读秒数 `r` / 打开次数 `o` / 编辑次数 `e`，支撑排行与热力图 | `stats_rows` | 无（已完全入库） | 追加日志 `reading_stats.log` |
| 设置与个性化 | 35 项全局设置、个人名片、自定义字体与背景图 | `app_settings`, `profile`, `fonts`, `note_backgrounds` | `%LOCALAPPDATA%\DocBox\fonts\`、`note_backgrounds\` | DataStore + `filesDir` |
| 系统管理与审计 | 健康检查、自动建表版本追踪、关键变更审计 | `schema_version`, `db_audit_log` | `%APPDATA%\DocBox\config.properties` | Room schema version |

### 1.3 非功能需求
1. **单用户本机访问**：仅监听回环地址 `127.0.0.1:8765`，启动快、零额外中间件依赖。
2. **数据安全与原子落盘**：笔记通过临时文件 + 原子移动写盘，数据库写失败不破坏用户 `.md` 源文件。
3. **严格幂等初始化与升级**：所有建表、约束、索引、视图、触发器、存储过程与函数脚本支持对新库和老库重复执行无报错。
4. **向后兼容**：数据库优化与高级对象上线不破坏后端既有 42 个 API 契约与 129 条既有单测，后端零代码改动即可运行。

---

## 二、概念结构设计

### 2.1 14 个实体与 6 大分类

| 实体分类 | 包含实体（表名） | 核心职责 |
|---|---|---|
| **核心业务实体（3）** | 笔记（`notes`）、书库来源目录（`book_folders`）、书籍（`books`） | 承载用户核心知识资产与书架目录组织 |
| **附属状态实体（2）** | 笔记草稿（`note_drafts`）、阅读进度（`reading_progress`） | 承载编辑未落盘草稿与电子书阅读位置快照 |
| **全局单例实体（2）** | 应用设置（`app_settings`）、个人名片（`profile`） | 通过 `CHECK (id = 1)` 约束全表恒为单行 |
| **资源元数据实体（4）** | 词典包（`dictionary_packs`）、字体（`fonts`）、背景图（`note_backgrounds`）、忽略书名（`book_ignored`） | 管理本地静态资源目录索引与扫描黑名单 |
| **统计事实实体（1）** | 每日统计事实（`stats_rows`） | “一天一格”聚合事实表，主码 `(day, kind, object_key)` |
| **系统管理实体（2）** | 结构版本（`schema_version`）、变更审计日志（`db_audit_log`） | 管理数据库迁移版本（v1 → v2）与关键操作审计轨迹 |

### 2.2 三类实体联系
系统中的实体联系按约束强度明确划分为三类：
1. **物理外键联系（实线）**：`book_folders` `1 : 0..N` `books`（`books.folder_id → book_folders.id ON DELETE SET NULL`），移除来源目录时保留已收入书架的书籍并置空目录引用。
2. **逻辑关联（虚线，无物理外键）**：`notes` `1 : 0..1` `note_drafts`（`note_drafts.note_id` 对应 `notes.id`），由 `NoteStore.delete()` 在单篇删除时同事务清理，避免启动全量扫描误删草稿。
3. **派生 / 约定关联（虚线，无连接键）**：
   - `books` `0..1 : 0..1` `reading_progress`：`book_key = sha1("title|author|chapterCount")` 前 20 位，与 `books.id` 取值空间不同，重导或换目录仍可接续进度；
   - `notes` / `books` `1 : 0..N` `stats_rows`：通过 `object_key` 逻辑指向，并冗余保留 `name` 以保留已删除对象的历史统计。

### 2.3 概念结构 ER 图

```mermaid
erDiagram
    BOOK_FOLDERS ||--o{ BOOKS : "包含(物理外键 ON DELETE SET NULL)"
    NOTES ||..o| NOTE_DRAFTS : "拥有草稿(逻辑关联,无物理FK)"
    BOOKS |o..o| READING_PROGRESS : "记录进度(内容摘要派生,无连接键)"
    NOTES ||..o{ STATS_ROWS : "编辑/打开统计(object_key约定)"
    BOOKS ||..o{ STATS_ROWS : "阅读/打开统计(object_key约定)"

    BOOK_FOLDERS {
        varchar id PK
        varchar path
        varchar name
        bigint added_at
        bigint last_scan_at
    }
    BOOKS {
        varchar id PK
        varchar file_name
        varchar display_name
        bigint added_at
        bigint last_opened_at
        varchar folder_id FK
    }
    NOTES {
        varchar id PK
        varchar title
        varchar uri_string
        longtext content
        varchar notebook_tag
        bigint last_modified
        bigint created_at
        varchar source_format
    }
    NOTE_DRAFTS {
        varchar note_id PK
        varchar title
        longtext content
        bigint updated_at
    }
    READING_PROGRESS {
        varchar book_key PK
        int chapter
        varchar anchor
        double fraction
        bigint updated_at
    }
    STATS_ROWS {
        date day PK
        char kind PK
        varchar object_key PK
        varchar name
        bigint value
    }
    APP_SETTINGS {
        tinyint id PK "CHECK id=1"
        varchar language
        varchar theme_mode
        int reader_text_scale
        int reader_line_height
        int reader_margin
        tinyint stats_enabled
    }
    PROFILE {
        tinyint id PK "CHECK id=1"
        varchar nickname
        varchar email
        varchar github
        varchar avatar_path
    }
    DICTIONARY_PACKS {
        varchar id PK
        varchar kind
        varchar name
        tinyint builtin
        int entry_count
        bigint byte_size
    }
    FONTS {
        varchar file_name PK
        varchar display_name
        bigint byte_size
        bigint added_at
    }
    NOTE_BACKGROUNDS {
        varchar file_name PK
        varchar path
        bigint byte_size
        bigint added_at
    }
    BOOK_IGNORED {
        varchar file_name PK
    }
    SCHEMA_VERSION {
        int version PK
        bigint applied_at
    }
    DB_AUDIT_LOG {
        bigint id PK "AUTO_INCREMENT"
        varchar table_name
        varchar action_type
        varchar record_key
        varchar detail
        bigint created_at
    }
```

> **正式 EER 图说明**：当前 `docbox_demo` 与 `docbox` 均已完整落地全部 14 张表、主外键与约束；提交课程纸质/PDF 报告前，可直接通过 **MySQL Workbench → Database → Reverse Engineer** 连接 `docbox_demo` 一键导出正式 EER 图并插入此处。

---

## 三、逻辑结构设计与数据字典

### 3.1 14 张基本表结构摘要
全部 14 张表的逐字段类型、可空性、默认值与业务说明已完整归档于 [02-逻辑设计与数据字典.md](file:///d:/DocBox/docs/database/02-逻辑设计与数据字典.md)，核心结构汇总如下：

| 表名 | 主码 | 外键 / 关联 | 索引 | CHECK 约束 |
|---|---|---|---|---|
| `schema_version` | `version` | — | PK | — |
| `db_audit_log`（v2 新增） | `id`（自增） | 弱引用 `(table_name, record_key)` | `idx_audit_table_time (table_name, created_at)` | — |
| `notes` | `id` | 被 `note_drafts` 逻辑关联 | `idx_notes_last_modified`、`idx_notes_created_at`、`idx_notes_tag`、**`idx_notes_tag_modified (notebook_tag, last_modified)`** | — |
| `note_drafts` | `note_id` | 逻辑 `→ notes.id` | `idx_drafts_updated_at` | — |
| `app_settings` | `id` | — | PK | `id = 1`、`reader_text_scale ∈ [70,200]`、`reader_line_height ∈ [13,21]`、`reader_margin ∈ [12,40]` |
| `profile` | `id` | — | PK | `id = 1` |
| `book_folders` | `id` | 被 `books.folder_id` 引用 | `idx_book_folders_path (path(191))` | — |
| `books` | `id` | `FK folder_id → book_folders(id) ON DELETE SET NULL` | `idx_books_folder`、`idx_books_last_opened` | — |
| `book_ignored` | `file_name` | — | PK | — |
| `reading_progress` | `book_key` | 内容摘要派生 | `idx_progress_updated` | `chapter >= 0`、`fraction BETWEEN 0 AND 1` |
| `stats_rows` | `(day, kind, object_key)` | 约定关联笔记/书籍 | **`idx_stats_kind_day (kind, day)`**（已替代原 `idx_stats_kind`） | `kind IN ('r','o','e')`、`value > 0` |
| `dictionary_packs` | `id` | — | `idx_dictionary_kind` | `entry_count >= 0`、`byte_size >= 0` |
| `fonts` | `file_name` | — | PK | `byte_size >= 0` |
| `note_backgrounds` | `file_name` | — | PK | `byte_size >= 0` |

### 3.2 范式分析
- **1NF / 2NF / 3NF / BCNF**：除 `stats_rows` 外，其余 13 张表全部满足 1NF–3NF/BCNF，无多值列、无部分依赖、无传递依赖（如 `books` 仅存 `folder_id` 外键，不冗余目录名与路径）。
- **受控反范式与宽表取舍**：`app_settings` 采用单行宽表而非 EAV 键值表以换取强类型、`CHECK` 约束与单次点查性能；`stats_rows` 保留 `name` 快照以保证主实体删除后历史排行榜仍可展示名称（详见第七节）。

---

## 四、物理设计与高级 SQL 实现

核心代码位于 [schema.sql](file:///d:/DocBox/desktop-backend/src/main/resources/db/schema.sql)、[advanced.sql](file:///d:/DocBox/desktop-backend/scripts/sql/advanced.sql)、[queries_demo.sql](file:///d:/DocBox/desktop-backend/scripts/sql/queries_demo.sql) 与 [users_grants.sql](file:///d:/DocBox/desktop-backend/scripts/sql/users_grants.sql)。

### 4.1 幂等 DDL 辅助过程与 13 项 `CHECK` 约束
MySQL 8.0 不支持 `ADD CONSTRAINT IF NOT EXISTS` 与 `CREATE INDEX IF NOT EXISTS`。为保证新库初始化与老库升级均可重复执行，`advanced.sql` 编写了 3 个查询 `information_schema` 后动态 `PREPARE / EXECUTE` 的辅助过程：`_docbox_add_check`、`_docbox_add_index`、`_docbox_drop_index`。  
全库共落地 **13 项 `CHECK` 约束**（含原有 2 项单行约束、阶段二 9 项业务约束、阶段三 2 项 `reading_progress` 约束），上线前均通过违规数据预检查（全部 0 违规）。

### 4.2 基于 `EXPLAIN` 实测的索引优化
在 `docbox_demo` 注入 300 条跨 5 标签笔记与跨 90 天统计基准数据后，对 4 条高频查询实测 `EXPLAIN`：

| 查询 | 业务场景 | 优化前 | 优化后 | 索引决策 |
|---|---|---|---|---|
| **Q1** | `WHERE notebook_tag = '学习笔记' ORDER BY last_modified DESC LIMIT 20` | `idx_notes_tag` / `Using filesort` | **`idx_notes_tag_modified`** / **`Backward index scan`** | **新增复合索引**：彻底消除 `Using filesort` |
| **Q2** | `WHERE kind = 'r' AND day BETWEEN ... GROUP BY day` | `PRIMARY` / `range` / `filtered=33.33%` | 候选键含 **`idx_stats_kind_day`**，并删除左前缀冗余的 `idx_stats_kind` | **替代冗余单列索引**：小表下 InnoDB 避免回表仍走聚簇主键，大表与覆盖计数受益且消除冗余写入 |
| **Q3** | `WHERE day >= ... AND day <= ... ORDER BY day` | `PRIMARY` / `range` / `filtered=100%` | 同左 | **不建 `stats_rows(day)` 单列索引**：主键首列已是 `day` |
| **Q4** | `WHERE title LIKE '%数据库%'` | `type = ALL`（全表扫描） | 同左 | **不建 `notes.title` 前缀 B-Tree 索引**：前导 `%` 无法命中 B-Tree |

### 4.3 高级数据库对象清单

| 类别 | 对象名称 | 核心业务与课程知识点 |
|---|---|---|
| **视图（4）** | `v_book_shelf`、`v_note_draft_overview`、`v_stats_daily_summary`、`v_notebook_tag_stats` | `LEFT JOIN` 保留无目录书籍、`CASE WHEN` 派生状态、草稿领先时长、按日/按标签聚合 |
| **触发器（4）** | `trg_book_folders_after_delete`、`trg_reading_progress_before_insert`、`trg_reading_progress_before_update`、`trg_notes_before_update` | 删目录审计、`INSERT/UPDATE` 双路径钳制越界阅读进度、保护 `created_at` 不被清零 |
| **存储过程（3 业务 + 3 辅助）** | `sp_record_stat`、`sp_search_notes`、`sp_delete_note_with_audit` | `SIGNAL SQLSTATE '45000'` 参数校验、`ON DUPLICATE KEY UPDATE` 累加、**显式事务 `START TRANSACTION / COMMIT` + `EXIT HANDLER` `ROLLBACK + RESIGNAL`** |
| **自定义函数（1）** | `fn_note_tag_count(p_tag)` | 显式声明 `READS SQL DATA` 适配 `log_bin = 1` 且 `log_bin_trust_function_creators = 0` |
| **综合查询（8）** | `queries_demo.sql`（查询 1–8） | 覆盖 `LEFT/INNER JOIN`、`GROUP BY + HAVING`、`NOT EXISTS`、`UNION ALL`、`WITH` + 窗口函数 `RANK()`、日期函数、`CASE WHEN` 条件聚合、函数与视图联查 |
| **权限管理** | `users_grants.sql` | 最小权限原则：`docbox_app`（DML + `EXECUTE` + 启动 `migrate()` 所需 DDL）、`docbox_readonly`（仅 `SELECT`）；附 `SHOW GRANTS`、`REVOKE` 及只读账号执行 `DELETE` 被拒（`ERROR 1142`）实测 |

---

## 五、数据库加载接口设计（双口径）

详细设计见 [04-加载接口设计.md](file:///d:/DocBox/docs/database/04-加载接口设计.md)，分为离线与在线两套口径：

1. **口径一：离线初始化与升级接口（[init-db.ps1](file:///d:/DocBox/desktop-backend/scripts/init-db.ps1) + 启动 `Database.migrate()`）**
   - `init-db.ps1` 支持 `-User / -Password / -Database / -Mysql / -WithAdvanced / -WithSeed / -Verify`；密码经 `MYSQL_PWD` 传递并在 `finally` 清除；内置防误操作保护默认禁止向 `docbox` 导入 `seed.sql`；
   - 按 `建库(utf8mb4) → schema.sql → advanced.sql → (可选)seed.sql → (可选)verify.sql` 顺序执行，所有 `mysql` 调用强制 `--default-character-set=utf8mb4`，严格检查 `$LASTEXITCODE`，结束后输出对象数量摘要；
   - 后端启动时 `DocBoxApp.bootstrap()` 仅执行 `schema.sql`，确保运行期零权限/binlog 风险。
2. **口径二：在线应用数据加载接口（REST API）**
   - 覆盖 `POST /api/import`、`POST /api/notes/scan`、`POST /api/books/import`、`POST /api/books/folder`、`POST /api/dictionaries/import`、`POST /api/dictionaries/bundled`、`POST /api/fonts/import`、`POST /api/backgrounds/import`、`POST /api/stats/record` 共 9 个数据加载端点，统一返回 `{"ok":true,"data":…}` / 错误结构。
3. **演示数据与自动校验**
   - [seed.sql](file:///d:/DocBox/desktop-backend/scripts/sql/seed.sql)：面向 `docbox_demo` 的幂等中文演示数据（相对 `CURDATE()` 动态生成近 30 天统计）；
   - [verify.sql](file:///d:/DocBox/desktop-backend/scripts/sql/verify.sql)：封装自清理校验过程 `_docbox_run_verify()`，自动断言对象数量、触发器行为、过程/函数结果以及 `CHECK` 拒绝违规写入反例。

---

## 六、整体测试与回归验证

完整命令与实测输出见 [05-测试验证.md](file:///d:/DocBox/docs/database/05-测试验证.md)，全部 5 项核心回归均已通过：

1. **`docbox_demo` 删除重建一键全流程**：首次与重复执行 `init-db.ps1 -Database docbox_demo -WithSeed -Verify` 均输出 `PASS`，对象摘要为 `BASE TABLES=14 / VIEWS=4 / TRIGGERS=4 / PROCEDURES=6 / FUNCTIONS=1`，中文无乱码；`queries_demo.sql` 8 条综合查询全部返回预期结果。
2. **真实老库 `docbox`（v1 → v2）增量升级**：不带 `-WithSeed` 执行 `init-db.ps1 -Database docbox -Verify`，`version = 1` 保留原始时间戳，`version = 2` 平滑追加，`verify.sql` 输出 `PASS`。
3. **回归缺陷发现与修复**：在默认中文 Windows GBK（代码页 936）PowerShell 5.1 环境下捕获到无 BOM UTF-8 脚本中文解析错位问题，已将 `init-db.ps1` 转为 **UTF-8 with BOM** 修复并复测通过。
4. **JVM 单元测试全绿**：在 [SqlStatementsTest.kt](file:///d:/DocBox/desktop-backend/src/test/kotlin/com/yuzlyn/docbox/desktop/db/SqlStatementsTest.kt) 新增 2 条真实 `schema.sql` 与 `advanced.sql` 分句器解析校验用例，`.\gradlew.bat test` **131 / 131 全部通过**。
5. **后端连真实 `docbox` 全链路 HTTP API 实测**：
   - `GET /api/health` 返回 `ok=true, database="mysql"`；
   - 笔记创建/编辑/草稿保存后执行 `POST /api/notes/scan`，**草稿完好保留**；
   - `PUT /api/books/progress` 写入越界 `fraction = 1.5`，经触发器钳制为 `1` 并通过 `CHECK` 约束，接口与实表均读回 `(chapter=1, fraction=1)`；
   - `POST /api/stats/record`（`kind="r", value=180`）通过 `CHECK` 约束并在 `GET /api/stats` 中正确聚合为 `readSeconds=180`。

---

## 七、核心工程权衡总结

本设计并非纸面建表，而是深度结合 DocBox 桌面端后端源码与 MySQL 8.0 引擎机制做出了 7 项关键工程权衡：

1. **`note_drafts` 刻意不建 `ON DELETE CASCADE` 外键与清草稿触发器**  
   后端每次启动及 `POST /api/notes/scan` 都会调用 `NoteStore.replaceAll()`，先执行 `DELETE FROM notes` 再整批重插合并结果。若按常规教科书做法在 `note_drafts` 上建级联删除外键或在 `notes` 上挂 `AFTER DELETE` 清草稿触发器，每次启动都会清空用户全部未落盘草稿。因此草稿清理改由单篇删除方法 `NoteStore.delete()` 在同一事务内完成，数据库层保留逻辑关联。
2. **`notes` 不建 `AFTER INSERT / AFTER DELETE` 审计触发器**  
   同理，由于 `replaceAll()` 每次扫描都会删插全表笔记，若在 `notes` 上挂插入/删除审计触发器，每次打开软件都会把全库笔记刷进 `db_audit_log` 造成日志爆炸。审计聚焦于真正的低频关键变更（如 `book_folders` 删除与事务演示过程 `sp_delete_note_with_audit`），且 `trg_notes_before_update` 仅保护 `created_at` 不被清零、不干预 `last_modified`（允许外部旧文件覆盖时的合法时间回退）。
3. **InnoDB 外键级联动作不触发子表触发器**  
   `books.folder_id` 设置了 `ON DELETE SET NULL`。MySQL 8.0 / InnoDB 中由外键级联引发的子表更新**不会**激活子表 `books` 上的 `BEFORE/AFTER UPDATE` 触发器；因此来源目录删除的审计触发器必须挂在被直接删除的父表 `book_folders` 上（`trg_book_folders_after_delete`）。
4. **`reading_progress` 与 `books` 无连接键的派生关联**  
   `reading_progress.book_key` 沿用 Android 端规则，取 `sha1("title|author|chapterCount")` 前 20 位，与 `books.id` 不相等。视图与综合查询严格不连接这两张表；换取的业务收益是同一本电子书即使删后重导或更换目录路径，依然能够自动接续之前的阅读进度。
5. **钳制触发器与 `CHECK` 约束的协同顺序**  
   源码核查发现 `ProgressStore.save()` 写入 `fraction` 时未做范围钳制，且使用 `INSERT ... ON DUPLICATE KEY UPDATE`。若直接加 `CHECK (fraction BETWEEN 0 AND 1)` 会导致越界值写入直接抛异常；因此必须先上线 `BEFORE INSERT` 与 `BEFORE UPDATE` 两个钳制触发器，再通过 `_docbox_add_check` 添加 `CHECK` 约束，实现“先规范化、再兜底校验”。
6. **`schema.sql` 与 `advanced.sql` 的执行分层**  
   MySQL 8.0 默认开启 `log_bin = 1` 且 `log_bin_trust_function_creators = 0`，将视图、触发器、存储过程与函数与启动自动执行的 `schema.sql` 分离，独立放入 `scripts/sql/advanced.sql` 由 `init-db.ps1` 加载，既满足课程高级对象要求，又确保后端启动零风险。
7. **单行宽表 `app_settings` 与受控反范式 `stats_rows.name`**  
   `app_settings` 保留 35 列单行宽表以获得强类型、`CHECK` 约束和零 JOIN 读取；`stats_rows` 冗余保存 `name` 快照，确保笔记或书籍被删除后，历史阅读热力图与排行榜仍具备完整可读性。

---

## 八、交付物与验收清单对照

| 交付物路径 | 用途 | 状态 |
|---|---|---|
| [schema.sql](file:///d:/DocBox/desktop-backend/src/main/resources/db/schema.sql) | 14 张核心表 + `schema_version` v1/v2（后端启动自动执行） | 已完成并实测 |
| [advanced.sql](file:///d:/DocBox/desktop-backend/scripts/sql/advanced.sql) | 3 辅助过程 + 11 项新增 CHECK + 2 复合索引 + 4 视图 + 4 触发器 + 3 过程 + 1 函数 | 已完成并实测 |
| [queries_demo.sql](file:///d:/DocBox/desktop-backend/scripts/sql/queries_demo.sql) | 8 条覆盖全部课程 SQL 知识点的综合查询 | 已完成并实测 |
| [users_grants.sql](file:///d:/DocBox/desktop-backend/scripts/sql/users_grants.sql) | 最小权限账号创建、授权、回收与越权拒绝脚本 | 已完成并实测 |
| [seed.sql](file:///d:/DocBox/desktop-backend/scripts/sql/seed.sql) | `docbox_demo` 幂等中文演示数据 | 已完成并实测 |
| [verify.sql](file:///d:/DocBox/desktop-backend/scripts/sql/verify.sql) | 实库自动断言校验脚本 | 已完成并实测 |
| [init-db.ps1](file:///d:/DocBox/desktop-backend/scripts/init-db.ps1) | 一键建库 / 增量升级 / 演示数据 / 自动校验脚本（UTF-8 with BOM） | 已完成并实测 |
| [SqlStatementsTest.kt](file:///d:/DocBox/desktop-backend/src/test/kotlin/com/yuzlyn/docbox/desktop/db/SqlStatementsTest.kt) | SQL 分句器单测（全套 131 / 131 通过） | 已完成并实测 |
| [01-概念设计.md](file:///d:/DocBox/docs/database/01-概念设计.md) ~ [05-测试验证.md](file:///d:/DocBox/docs/database/05-测试验证.md) & 本报告 | 分阶段设计文档与汇总定稿报告 | 已完成 |
| Workbench 正式 EER 图 & 前端联调截图 | 人工导出 EER 图；待前端代表提交后联调补充 UI 截图 | 待人工/前端配合收尾 |
