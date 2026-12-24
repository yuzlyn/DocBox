# DocBox 桌面端答辩演示文案与数据库问答指南

这份文档对应当前最新分支 `desktop-port` 的 `0.1.14` 版本，供课程大作业现场演示和老师问答使用。内容包括 VSCode 演示前分屏准备、开场介绍口播稿、六组带 F5 断点与 MySQL 实时对照的操作剧本，以及十二个高频提问的回应方式和数据库知识点。

---

## 一、演示前的准备与屏幕布局

上台前花两分钟把环境摆好，后面按 F5 就能一路顺着演下去。

### 1. 连接 VSCode MySQL 插件

1. 用 VSCode 打开仓库根目录 `d:\DocBox`。
2. 点击左侧活动栏的 Database 图标，点右上角加号新建连接。
3. 类型选 MySQL，主机填 `127.0.0.1`，端口填 `3306`，用户名填 `root`，密码填 `123456`，默认数据库填 `docbox`，点 Connect。如果还要演示综合查询和大样本排行榜，再把 `docbox_demo` 也加上。
4. 在 `docbox` 库下展开 Tables、Views、Triggers、Procedures，确认能看到 14 张表、4 个视图、4 个触发器和 6 个存储过程。启动新版后端后，`Database.migrate()` 会自动把 `schema_version` 升到版本 4，并给 `app_settings` 补齐光标与 PDF 阅读相关的 7 个新字段。

### 2. 打开三块观察区并分屏

建议把 VSCode 窗口放在屏幕左半边或主屏，DocBox 桌面应用窗口放在右半边：

- VSCode 左侧编辑区放后端源码，务必从 `desktop-backend/src/main/kotlin/` 下打开 `ApiServer.kt`、`NoteStore.kt`、`NoteAutoSaver.kt`、`LibraryStore.kt`、`ProgressStore.kt`、`StatsRepository.kt`、`SettingsStore.kt`。配置里已经隐藏了 `desktop-backend/bin`，避免误把断点打到编译副本上。
- VSCode 右侧编辑区打开 `desktop-backend/scripts/sql/live_watch.sql`，在顶部连接栏选好 `docbox`。文件里每条 SQL 上方都有 Run 按钮，点一下就能弹出最新表数据。也可以在左侧 Database 树直接点开 `notes`、`note_drafts`、`books`、`stats_rows`、`app_settings` 的表格页签，每次单步过后点表头刷新图标查看变化。
- VSCode 底部终端按 `Ctrl+Shift+P`，执行「任务: 运行任务」，选 `[5] 实时监控 MySQL 表项变动 (1.5s 刷新)`。终端每 1.5 秒轮询一次核心表行数和最新记录，增行亮绿字标 `+1`，减行亮黄字标 `-1`，老师一眼就能看到数据库在实时响应。

### 3. 提前打好六个演示断点

演示前按最新 `0.1.14` 源码在以下位置点上红点，避免现场临时翻找：

| 序号 | 文件与行号 | 对应操作 | 观察重点 |
| --- | --- | --- | --- |
| 1 | `ApiServer.kt` 第 195 行 | 新建笔记 | `.md` 文件已建好，即将调用 `noteRepository.insert(created)` 写入 `notes` 表 |
| 2 | `NoteStore.kt` 第 193 行 | 编辑笔记自动保存 | 停手 650 毫秒后先执行 `upsertDraft` 写入 `note_drafts` 草稿表 |
| 3 | `NoteAutoSaver.kt` 第 297 行和第 316 行 | 笔记落盘与清草稿 | 先更新 `notes` 表，再写 `.md` 磁盘文件，最后删除 `note_drafts` |
| 4 | `NoteStore.kt` 第 126 行 | 删除笔记 | 同一事务内第 126 行删 `notes`，第 131 行删 `note_drafts` |
| 5 | `LibraryStore.kt` 第 140 行 | 删除书库来源目录 | 执行 `DELETE FROM book_folders`，触发 `trg_book_folders_after_delete` 写审计表 |
| 6 | `ProgressStore.kt` 第 43 行和 `StatsRepository.kt` 第 37 行 | 阅读翻页与统计上报 | 进度写入经触发器钳制并清理旧记录；统计按复合主键原子累加 |

如果需要额外演示单篇笔记排版设置或全局设置修改，可以顺手在 `ApiServer.kt` 第 200 行和 `SettingsStore.kt` 第 160 行补上断点。

### 4. 一键启动 F5 调试

按 `Ctrl+Shift+D` 打开运行和调试面板，顶部下拉框选 `★ F5 一键全栈演示调试 (Kotlin 后端断点 + Electron 前端)`，按 F5。后台脚本会自动拉起本机 MySQL 8.0、增量打包并以 JDWP 5005 端口启动 Kotlin 后端，等 `http://127.0.0.1:8765/api/health` 返回正常后再附加断点并启动 Electron 窗口。看到应用左下角显示绿色的「已连接」，就可以开讲了。如果 `fwcd.kotlin` 在某台电脑上出现断点发灰，直接在下拉框切到 `F5 全栈演示调试 (JVM 备选调试器 + Electron 前端)` 再按 F5 即可。

---

## 二、开场介绍口播稿

老师好，我们组做的是 DocBox 桌面端个人知识管理系统，目前迭代到 0.1.14 版本，把 Markdown 笔记编辑、文档导入导出、电子书和 PDF 漫画阅读、离线词典查词以及阅读统计整合在一个桌面应用里。

系统分三层。界面层基于 Electron、React 和 TypeScript，未打包的本地开发和调试模式下，前端通过 `127.0.0.1:8765` 的本地 HTTP JSON 接口与后端通信。后端用 Kotlin 跑在 JDK 21 上，直接使用 JDK 内置的 HttpServer 处理请求，通过 HikariCP 连接池访问本机 MySQL 8.0。打包发行的独立安装包还兼容内置 H2 数据库，方便普通用户零配置运行；我们今天课程演示全程连的是本机真实的 MySQL 8.0 数据库。

数据存储采用本地文件系统和 MySQL 混合方案。用户可以自由打开编辑的 `.md` 笔记原文件、大体积电子书、PDF、几十兆的二进制词库、字体和背景图留在本地目录，结构化的笔记元数据、未落盘草稿、单篇排版配置、书架与来源目录关系、阅读进度、按日统计、42 项全局设置、个人名片和变更审计全部存入 MySQL 的 14 张表里。

接下来我一边操作右边的桌面软件，一边用左边 VSCode 的 F5 断点停在后端执行 SQL 之前，单步走过之后，马上在右侧 MySQL 插件和底部监控终端里看对应数据库表项的变化。

---

## 三、分场景演示剧本

### 场景一：新建笔记、编辑自动保存、草稿防丢与单篇排版

**功能目的**：让用户在本地 `.md` 文件随时可读的前提下，拥有快速检索、崩溃可恢复草稿、单篇独立排版，并自动记录编辑统计。

**桌面端操作**：

1. 在笔记页点击右上角「新建笔记」，标题输入「数据库答辩测试」，笔记本填「课程作业」，点击创建。
2. 进入编辑器后输入两行 Markdown，比如 `# 实验记录` 和 `- 验证草稿表与主表联动`，停手等待一秒触发自动保存。
3. 可选加演：点击编辑器顶部排版菜单，切换这篇笔记的「稿纸/网格线」或「竖排」，观察只改数据库不改原 `.md` 文件。

**断点与代码讲解**：

点击创建后，前端 `main.tsx` 第 921 行发送 `POST /api/notes/create`，后端停在 `ApiServer.kt` 第 195 行的 `app.noteRepository.insert(created)`。可以指着前面第 192 行向老师说明：后端先在文档目录建好真实的 `.md` 文件，再把相对路径 `id`、标题、标签和时间戳交给 `NoteStore.insert`，底层执行 `NoteStore.kt` 第 222 行的 `INSERT INTO notes ... ON DUPLICATE KEY UPDATE`。按 F5 放行。

编辑正文停手 650 毫秒后，前端 `Editor.tsx` 第 275 行和第 277 行会依次发出 `PUT /api/notes/draft` 和 `PUT /api/notes/item`。断点先停在 `NoteStore.kt` 第 193 行 `upsertDraft` 的 `ps.executeUpdate()`。按 F10 走过这行，立刻点右侧 `live_watch.sql` 查询 `note_drafts`，老师能看到草稿表多出 1 行未落盘记录，而此时 `notes` 表正文还没变。

继续放行，断点停在 `NoteAutoSaver.kt` 第 297 行。说明这里的防丢顺序：先调用 `repository.update` 把最新正文写入 `notes` 表，再调用 `files.writeContent` 原子写回 `.md` 文件，只有磁盘写成功，才会在第 316 行调用 `repository.deleteDraft` 清掉草稿。就算写磁盘中途断电，重启时 `DocBoxApp.bootstrap` 里的 `recoverPendingDrafts` 也能把草稿救回来。保存成功后，`Editor.tsx` 第 289 行还会上报一次 `POST /api/stats/record`。

如果顺带演示了单篇排版切换，前端 `Editor.tsx` 第 264 行会调用 `PATCH /api/notes/layout`，后端 `ApiServer.kt` 第 200 行只更新 `notes` 表的 `vertical_layout`、`writing_guide`、`background_preset`、`background_ink`、`note_font` 五个可空列，完全不改动磁盘里的 Markdown 原文。

**实时数据库变动**：

- `notes` 表新增 1 行，随后 `content`、`last_modified` 与可选单篇排版列实时更新；`trg_notes_before_update` 保护 `created_at` 不被误改小或清零。
- `note_drafts` 表在断点暂停期间出现 1 行，落盘完成后归零；查询 `v_note_draft_overview` 视图可见 `has_draft` 从 `1` 变回 `0`。
- `stats_rows` 表当天 `kind = 'e'` 的记录新增 1 行，再次保存同一行 `value` 自动加 1。

**口播示例**：

「我现在新建一篇笔记。点创建后 VSCode 停在 `ApiServer.kt` 第 195 行，磁盘上的 `.md` 文件已经建好，数据库还没写。放行以后看下面监控终端，`notes` 表立刻多了 1 条。现在我往正文打两行字，停手半秒触发自动保存。第一个断点停在 `NoteStore.upsertDraft`，单步走过之后刷新 `note_drafts`，能看到草稿已经先落库了。接着再走 `NoteAutoSaver`，按先改主表、再写磁盘、最后删草稿的顺序执行。放行后刷新，`notes` 正文和修改时间更新了，`note_drafts` 临时记录清掉了，`stats_rows` 今天这篇笔记的编辑次数也加了 1。」

---

### 场景二：删除笔记与双表事务清理

**功能目的**：删除不需要的笔记，同时清理磁盘文件和可能残留的草稿，避免出现孤儿草稿。

**桌面端操作**：

1. 返回笔记列表，点刚才那篇「数据库答辩测试」卡片上的删除按钮，在弹窗确认删除。

**断点与代码讲解**：

前端 `main.tsx` 第 972 行发送 `DELETE /api/notes/item`，后端 `ApiServer.kt` 第 238 行先调用 `app.autoSaver.discard` 取消内存里的延迟写任务，防止已删笔记被后台协程写回来，接着删掉磁盘文件并调用 `NoteStore.delete`。断点停在 `NoteStore.kt` 第 126 行。

指着第 125 行的 `database.transaction` 说明：它通过 `Database.kt` 第 37 行把 `autoCommit` 设为 `false`，在同一事务里先在第 126 行执行 `DELETE FROM notes WHERE id = ?`，再在第 131 行执行 `DELETE FROM note_drafts WHERE note_id = ?`，两句都成功才提交，任一步报错就整体回滚。

**实时数据库变动**：

- `notes` 表减少 1 行。
- 若该笔记存在未落盘草稿，`note_drafts` 对应行在同一事务内被同步清除。
- `stats_rows` 中的历史统计行和 `name` 快照保留不动，历史热力图和排行榜不会丢标题。

---

### 场景三：书库目录扫描、删除单书进忽略名单与目录删除审计

**功能目的**：自动扫描本地目录导入电子书和 PDF，记住用户主动删掉的书以免重复收进书架，移除来源目录时保留已导入书籍并记审计日志。

**桌面端操作**：

1. 切换到左侧「书库」页，导入或添加一个放有 `desktop-backend/src/test/resources/books` 样本电子书的来源目录，里面有 `sample.epub`、`sample.mobi` 等样本文件。
2. 从书架删掉其中一本书，观察 `books` 和 `book_ignored` 变化。
3. 移除刚才添加的来源目录。

**断点与代码讲解**：

添加来源目录走 `ApiServer.kt` 第 364 行 `POST /api/books/folder`，进入 `BookLibrary.addFolder` 先把目录登记到 `book_folders`，再扫描目录下的电子书和 PDF 复制到应用数据目录，把元数据写入 `books` 并关联外键 `folder_id`，扫完更新 `last_scan_at`。

删掉来自该目录的单本书时，前端 `Pages.tsx` 第 474 行发 `DELETE /api/books/item`，后端 `BookLibrary.remove` 删掉 `books` 记录后判断 `book.folderId != null`，随即调用 `LibraryStore.addIgnored` 执行 `INSERT IGNORE INTO book_ignored`。下次再扫描同一目录时就会跳过这本书，避免刚删完又自动扫回来。

移除来源目录时，前端 `Pages.tsx` 第 440 行或 `Preferences.tsx` 第 650 行发 `DELETE /api/books/folder`，断点停在 `LibraryStore.kt` 第 140 行的 `ps.executeUpdate()`，即将执行 `DELETE FROM book_folders WHERE id = ?`。放行前说明两点：第一，`books.folder_id` 上建了物理外键 `fk_books_folder` 并声明 `ON DELETE SET NULL`，后端在保留书籍模式下也会置空 `folder_id`，确保书还在书架上；第二，挂在父表 `book_folders` 上的触发器 `trg_book_folders_after_delete` 会自动把这次删除写进 `db_audit_log`。

**实时数据库变动**：

- 添加目录后，`book_folders` 加 1 行，`books` 增加对应书籍行；查询 `v_book_shelf` 视图可以看到左连接带出的 `folder_name` 和 `folder_path`。
- 删除单本目录来源书后，`books` 减 1 行，`book_ignored` 加 1 行。
- 删除来源目录后，`book_folders` 减 1 行，保留书籍的 `folder_id` 变为 `NULL`，`db_audit_log` 自动新增 1 条 `table_name = 'book_folders'`、`action_type = 'DELETE'` 的审计记录。

---

### 场景四：打开电子书、翻页滚动与阅读进度保存

**功能目的**：记录用户的章节与页内位置，并保证同一本书即使换目录或删后重导也能续读。

**桌面端操作**：

1. 在书架点击打开 `sample.epub`。如果打开的是 PDF，前端 `Pages.tsx` 第 776 行会请求 `GET /api/books/pdf`，后端第 426 行同步调用 `app.bookLibrary.touch(shelf)` 更新 `books.last_opened_at`。
2. 切到下一章，或向下滚动后停顿一秒，再返回书架。

**断点与代码讲解**：

切章或滚动防抖结束后，前端 `Pages.tsx` 第 980 行发出 `PUT /api/books/progress`，后端进入 `ApiServer.kt` 第 463 行，先对「书名、作者、总章数」做 SHA-1 并取前 20 位算出 `book_key`，再进入 `ProgressStore.save`。

断点停在 `ProgressStore.kt` 第 43 行。这个方法在显式事务里执行两步：先用 `INSERT INTO reading_progress ... ON DUPLICATE KEY UPDATE` 写入进度，再在第 46 到 54 行执行带派生表子查询的 `DELETE`，只保留最近更新的前 `maxEntries` 条。表上的 `trg_reading_progress_before_insert` 和 `trg_reading_progress_before_update` 触发器会在写库前把越界 `chapter` 和 `fraction` 钳制到合法范围，再由 `CHECK` 约束兜底。

在阅读页停留满 30 秒或退出阅读时，`Pages.tsx` 第 1184 行会发 `POST /api/stats/record`，以 `kind = 'r'` 记录阅读秒数。

**实时数据库变动**：

- `reading_progress` 表新增或更新 1 行，`chapter`、`fraction`、`updated_at` 随之更新。
- 退出阅读页时，`stats_rows` 中当天 `kind = 'r'` 的记录新增或累加。

---

### 场景五：阅读统计看板与「一天一格」聚合

**功能目的**：把阅读秒数、打开次数和编辑次数按天聚合存储，直接支撑统计页的热力图和排行榜。

**桌面端操作**：

1. 切到左侧「统计」页，切换近 7 天、近 30 天、近 90 天查看统计结果。
2. 回到笔记页打开一篇笔记再编辑保存一次，切回统计页核对数字增长。

**断点与代码讲解**：

统计上报进入 `ApiServer.kt` 第 536 行，最终停在 `StatsRepository.kt` 第 37 行。表 `stats_rows` 以 `(day, kind, object_key)` 为复合主键，同一天、同一事件类型、同一对象只占一行。重复操作时通过 `INSERT ... ON DUPLICATE KEY UPDATE value = value + VALUES(value), name = VALUES(name)` 在数据库侧原子累加。`chk_stats_kind` 限定 `kind` 只能是 `r`、`o`、`e`，`chk_stats_value` 限定 `value > 0`。

**实时数据库变动**：

- 打开笔记时 `main.tsx` 第 424 行上报 `kind = 'o'`，保存笔记时 `Editor.tsx` 第 289 行上报 `kind = 'e'`，`stats_rows` 当天对应行的 `value` 实时累加。
- 运行 `live_watch.sql` 中的 `v_stats_daily_summary` 视图，可见按日期和类型汇总后的总量与对象数。

---

### 场景六：修改应用偏好与个人名片

**功能目的**：持久化 42 项全局外观、光标样式、PDF 与电子书阅读参数及导出名片资料，重启软件后自动恢复。

**桌面端操作**：

1. 进入左侧「设置」页，切换外观主题、界面语言，或者调整光标形状、PDF 翻页模式、封面样式等 `0.1.14` 新增设置。
2. 点击左下角个人资料入口，修改昵称、邮箱或 GitHub，点保存。

**断点与代码讲解**：

改设置时前端 `main.tsx` 第 385 行发 `PATCH /api/settings`，后端 `ApiServer.kt` 第 145 行调用 `SettingsStore.update`，在 `SettingsStore.kt` 第 105 到 163 行的事务内读取 `id = 1` 的当前设置、合并修改并对数值字段做范围钳制，再更新 `app_settings` 的全部 42 个配置列。

改名片时前端 `main.tsx` 第 395 行发 `PATCH /api/profile`，后端 `ApiServer.kt` 第 151 行调用 `ProfileStore.update`，在 `ProfileStore.kt` 第 39 行更新 `profile` 表 `id = 1` 的那一行。新版还修正了空白字段提交逻辑，允许把已填字段清空。两张单行表均通过 `CHECK (id = 1)` 锁死全表最多一行。

**实时数据库变动**：

- `app_settings` 表 `id = 1` 这一行的 `dark_mode`、`language`、`caret_shape`、`pdf_mode`、`cover_style` 等列实时刷新，行数恒为 1。
- `profile` 表 `id = 1` 这一行的 `nickname`、`email`、`github` 实时刷新，行数恒为 1。

---

### 附：一分钟加演课程高级 SQL 特性

老师如果接着追问索引优化、存储过程、函数和权限管理，直接在右侧 `live_watch.sql` 和 `queries_demo.sql` 点 Run 展示：

1. 在 `live_watch.sql` 运行第 6.1 节的 `EXPLAIN`，展示 `key = idx_notes_tag_modified` 与 `Extra = Backward index scan`，证明复合索引消除了 `Using filesort`。
2. 运行 `SELECT fn_note_tag_count('默認筆記本')` 和 `CALL sp_search_notes('笔记', NULL)`，展示标量函数与检索存储过程。
3. 切到 `docbox_demo` 连接，运行 `queries_demo.sql` 第 6 条查询，展示 CTE 加窗口函数 `RANK() OVER (...)` 的近 30 天阅读排行。
4. 打开 `users_grants.sql`，说明 `docbox_app` 与只读账号 `docbox_readonly` 的最小权限划分。

---

## 四、老师可能提出的问题、操作流程与知识点

### Q1：为什么 `note_drafts` 不建指向 `notes` 的 `ON DELETE CASCADE` 外键，也不建删笔记清草稿的触发器？

**回应方法**：这是结合启动扫描机制做的工程取舍。笔记原文是磁盘上的 `.md` 文件，后端每次启动或用户点重新扫描时，都会走 `NoteStore.replaceAll()`，在事务里先清空 `notes` 再整批重插合并后的结果。如果在 `note_drafts` 上建级联删除外键，或者在 `notes` 上挂 `AFTER DELETE` 清草稿触发器，每次打开软件都会把还没落盘的草稿一并删光。因此两张表保持逻辑关联，只在单篇删除的 `NoteStore.delete()` 里用同一事务同时删 `notes` 和 `note_drafts`，既防止孤儿草稿，又保住启动扫描时的草稿安全。

**现场操作流程**：在 VSCode 打开 `NoteStore.kt`，分别展示第 34 行的 `replaceAll()` 和第 124 行的 `delete()`；也可以在编辑器改字留草稿后，点菜单里的「重新扫描」，刷新 `note_drafts` 验证草稿完好保留。

**相关数据库知识点**：参照完整性、`ON DELETE CASCADE` 级联副作用、应用事务替代级联外键的取舍。

---

### Q2：笔记同时存在本地 `.md` 文件和 MySQL 的 `notes` 表里，两份数据不一致怎么办？

**回应方法**：磁盘 `.md` 保证用户资产脱离软件也能打开，MySQL 里的 `notes` 和 `note_drafts` 负责检索、标签统计、单篇排版覆盖和崩溃恢复。防冲突靠两道机制：第一，`NoteAutoSaver` 保存时按「先写草稿 → 再更新 `notes` → 再原子写 `.md` → 最后清草稿」的顺序推进，写磁盘用临时文件加原子重命名。第二，启动或扫描时，`NoteMerge.merge()` 会比对磁盘、主表和草稿的时间戳，保留最新版本，且笔记目录不可读时放弃覆盖数据库。

**现场操作流程**：打开 `NoteAutoSaver.kt` 第 148 行 `recoverPendingDrafts()`、第 297 行 `flushInternal()`，以及 `App.kt` 第 80 行 `scanNotes()` 展示保护逻辑。

**相关数据库知识点**：异构存储一致性、预写日志思路、基于时间戳的冲突合并、原子落盘。

---

### Q3：删除书库来源目录时，`books` 上已有 `ON DELETE SET NULL` 外键，为什么审计触发器挂在 `book_folders` 上而不是 `books` 上？

**回应方法**：在 MySQL 8.0 的 InnoDB 引擎里，由外键级联动作引发的子表行修改不会触发子表上的 `BEFORE UPDATE` 或 `AFTER UPDATE` 触发器。如果把审计触发器挂在 `books` 上，直接删除 `book_folders` 记录时触发器根本不会跑。把 `trg_book_folders_after_delete` 挂在被直接删除的父表 `book_folders` 上，才能稳定记录每次目录移除。

**现场操作流程**：打开 `advanced.sql` 第 181 行看触发器定义，再配合场景三删除目录后刷新 `db_audit_log` 验证审计行生成。

**相关数据库知识点**：InnoDB 外键级联行为、MySQL 触发器激活限制、`OLD` 行变量引用。

---

### Q4：怎么证明事务出错时真的会回滚，而不是只写了事务语句？

**回应方法**：后端 `Database.kt` 第 37 行封装了 `transaction()`，关闭 `autoCommit`，一旦捕获异常就调用 `connection.rollback()` 并在 `finally` 还原设置。数据库层我们在 `advanced.sql` 编写了演示过程 `sp_delete_note_with_audit`，内部用 `START TRANSACTION`、`SELECT ... FOR UPDATE` 行锁和 `DECLARE EXIT HANDLER FOR SQLEXCEPTION` 保证删草稿、删笔记、写审计三步同成同败。传入不存在的 `note_id` 时会通过 `SIGNAL SQLSTATE '45000'` 主动抛错并回滚。

**现场操作流程**：在 VSCode MySQL 插件新建 SQL 窗口执行：

```sql
CALL sp_delete_note_with_audit('__not_exists__');
SELECT * FROM db_audit_log ORDER BY id DESC LIMIT 5;
```

第一句报出 `note not found for deletion`，第二句可以看到 `db_audit_log` 没有多出脏记录。

**相关数据库知识点**：事务原子性、`START TRANSACTION / COMMIT / ROLLBACK`、`SELECT ... FOR UPDATE` 排他行锁、`EXIT HANDLER` 与 `SIGNAL / RESIGNAL`。

---

### Q5：`reading_progress` 和 `books` 为什么不建外键，也不用 `books.id` 做主键？

**回应方法**：`books.id` 按书库文件名哈希生成，绑定的是书架里的文件条目；`reading_progress.book_key` 沿用移动端规则，取「书名、作者、总章数」的 SHA-1 前 20 位。两者取值空间不同，不能建物理外键，视图和综合查询也不直接连接这两张表。这样做的好处是，同一本书从书架删掉以后换目录重新导入，算出的 `book_key` 相同，打开后自动回到之前的阅读位置。

**现场操作流程**：删掉刚才读过第二章的 `sample.epub`，刷新 `books` 和 `reading_progress` 展示进度记录仍在，再重新导入并打开该书，验证自动恢复阅读位置。

**相关数据库知识点**：自然键与代理键、内容寻址主键、弱关联与实体生命周期解耦。

---

### Q6：`reading_progress` 既有 `BEFORE INSERT / UPDATE` 触发器又有 `CHECK` 约束，传入 `fraction = 1.5` 会报错还是会被修正？

**回应方法**：会被修正为 `1` 并正常入库。在 MySQL 8.0 里，`BEFORE` 触发器的执行早于 `CHECK` 约束校验。`ProgressStore.save()` 写库前没有对 `fraction` 做范围截断，而且使用 `INSERT ... ON DUPLICATE KEY UPDATE`。先上线 `BEFORE INSERT` 和 `BEFORE UPDATE` 两个钳制触发器，再通过 `_docbox_add_check` 加上 `CHECK (chapter >= 0)` 和 `CHECK (fraction BETWEEN 0 AND 1)`，就能在容忍前端浮点误差的同时，防止越界脏值落盘。

**现场操作流程**：打开 `advanced.sql` 第 197 至 242 行，并在 SQL 窗口执行验证后立即清理：

```sql
INSERT INTO reading_progress (book_key, chapter, anchor, fraction, updated_at)
VALUES ('__clamp_demo__', -2, '', 1.5, UNIX_TIMESTAMP()*1000);
SELECT * FROM reading_progress WHERE book_key = '__clamp_demo__';
DELETE FROM reading_progress WHERE book_key = '__clamp_demo__';
```

查询结果中 `chapter` 变为 `0`，`fraction` 变为 `1`。

**相关数据库知识点**：MySQL 8.0 `CHECK` 约束机制、`BEFORE` 触发器与约束执行顺序、`ON DUPLICATE KEY UPDATE` 触发双路径。

---

### Q7：索引是怎么设计的？怎么证明索引确实起了作用？

**回应方法**：我们是对着高频查询做 `EXPLAIN` 实测以后再决定增删的。主要有三处：第一，给 `notes` 新增复合索引 `idx_notes_tag_modified (notebook_tag, last_modified)`，解决按笔记本筛选并按修改时间倒序时的 `Using filesort`。第二，给 `stats_rows` 新增 `idx_stats_kind_day (kind, day)`，同时删掉左前缀冗余的单列索引 `idx_stats_kind`，减少写放大。第三，不给 `stats_rows(day)` 单独建索引，因为主键 `(day, kind, object_key)` 首列已是 `day`；也不给 `notes.title` 建普通 B-Tree 索引去应付 `LIKE '%关键词%'`，因为前导通配符无法走 B-Tree。

**现场操作流程**：在 `live_watch.sql` 点击运行第 6.1 节的 `EXPLAIN`，展示 `type = ref`、`key = idx_notes_tag_modified`、`Extra = Backward index scan`。

**相关数据库知识点**：B+Tree 索引、最左前缀原则、复合索引消除 `Using filesort`、倒序索引扫描、冗余索引清理、前导通配符失效。

---

### Q8：14 张表满足第几范式？有没有反范式设计？

**回应方法**：除 `stats_rows` 外，其余 13 张表均满足第三范式和 BCNF，无多值列、无部分依赖、无传递依赖。比如 `books` 只保留外键 `folder_id`，不冗余存目录名和路径，需要展示目录信息时由 `v_book_shelf` 视图左连接取出。唯一一处有意识的反范式在 `stats_rows.name`：该表主键为 `(day, kind, object_key)`，`name` 只依赖 `object_key`，属于部分函数依赖。保留这个名称快照，是为了让已删除笔记或书籍的历史热力图和排行榜仍然可读。

**现场操作流程**：打开 `schema.sql` 对照 `books` 与 `stats_rows` 建表定义，或展示 `docs/database/DocBox数据库设计与实现报告.md` 第三节。

**相关数据库知识点**：1NF 到 BCNF 判定、部分函数依赖与传递依赖、统计事实表的受控反范式快照。

---

### Q9：`app_settings` 有 42 个字段，为什么不拆成 `key-value` 表？版本升级时新增字段怎么平滑迁移？

**回应方法**：桌面端是单用户固定配置，拆成 EAV 键值表后所有值都只能存字符串，数据库层的整型校验和区间 `CHECK` 约束都会失效，每次读取还得扫描几十行拼装。采用单行宽表后，一条 `SELECT * FROM app_settings WHERE id = 1` 就能主键点查取出全部 42 项配置，还能直接加 `CHECK (id = 1)` 和阅读器参数范围约束。到了 `0.1.14` 版本新增 7 个光标与 PDF 字段时，`Database.migrate()` 会先查 `schema_version` 是否已达到版本 4，未达到就查 `app_settings` 现有列清单，按需执行 `ALTER TABLE app_settings ADD COLUMN ...`，再写入 `schema_version = 4`，老库数据零丢失。

**现场操作流程**：打开 `Database.kt` 第 68 至 110 行展示 `schema_version = 4` 的增量加列逻辑；并在 SQL 窗口执行 `INSERT INTO app_settings (id) VALUES (2);`，展示 MySQL 报错 `Check constraint 'chk_app_settings_single_row' is violated`。

**相关数据库知识点**：宽表与 EAV 模式权衡、`CHECK` 约束配合主键锁单行、数据库版本化增量迁移 `ALTER TABLE`。

---

### Q10：程序怎么防 SQL 注入？连接池是怎么配置的？

**回应方法**：所有带用户输入的 SQL 都通过 JDBC 的 `PreparedStatement` 占位符传参，SQL 结构与参数值分离，杜绝 SQL 注入。连接管理使用 HikariCP 连接池，在 `Database.kt` 第 20 行设置最大连接数 8、最小空闲连接 1，并在 MySQL 模式下启用 `cachePrepStmts` 缓存预编译语句。

**现场操作流程**：打开 `Database.kt` 第 20 至 34 行看 HikariCP 配置，再打开 `NoteStore.kt` 第 48 至 64 行展示 `?` 参数绑定。若老师注意到 `NoteStore.kt` 第 264 行的 `$column`，直接说明那是 `private` 内部方法，列名由代码里的五个固定常量传入，外部请求无法传入自定义列名。

**相关数据库知识点**：SQL 注入与预编译参数化查询、连接池复用与连接上限控制。

---

### Q11：数据库权限管理怎么做的？怎么演示只读账号不能删数据？

**回应方法**：我们在 `users_grants.sql` 按最小权限原则建了两个账号。应用账号 `docbox_app` 只授予 `docbox` 库的日常增删改查、存储过程执行以及启动迁移所需的建表、改表、索引和外键权限，不授予 `DROP` 和 `GRANT OPTION`。只读分析账号 `docbox_readonly` 只授予 `SELECT` 权限，还可进一步收缩为只读 4 张汇总视图。

**现场操作流程**：打开 `desktop-backend/scripts/sql/users_grants.sql` 展示 `GRANT` 与 `REVOKE` 语句；如已提前导入该脚本，可在 VSCode 终端运行：

```powershell
mysql -u docbox_readonly -p docbox -e "DELETE FROM notes WHERE id = '__deny_test__';"
```

MySQL 会返回 `ERROR 1142 (42000): DELETE command denied to user 'docbox_readonly'@'localhost' for table 'notes'`。

**相关数据库知识点**：自主存取控制、最小权限原则、`CREATE USER / GRANT / REVOKE / SHOW GRANTS`、视图隔离授权。

---

### Q12：为什么把 `schema.sql` 和 `advanced.sql` 分开？另外项目里为什么同时出现了 MySQL 和 H2？

**回应方法**：拆成两个脚本是因为 MySQL 8.0 默认开启 `log_bin = 1` 且 `log_bin_trust_function_creators = 0`，创建存储函数和触发器有额外权限要求，而且 MySQL 8.0 不支持 `ADD CONSTRAINT IF NOT EXISTS` 与 `CREATE INDEX IF NOT EXISTS`。把基础建表和 `ALTER TABLE` 迁移留在后端启动自动跑的 `schema.sql` 与 `Database.migrate()` 里，把幂等辅助过程、视图、触发器、存储过程和函数放在由 `init-db.ps1` 加载的 `advanced.sql` 里，能兼顾课程高级对象与运行期稳定。

至于同时支持 MySQL 和 H2，是 `0.1.14` 面向最终用户的工程兼容：打包后的 Windows 安装版由 Electron 传入 `DOCBOX_DESKTOP_TOKEN`，默认起内置 H2（开启 `MODE=MySQL` 兼容语法）实现零安装开箱即用；独立运行的开发服务和我们今天的 VSCode F5 演示不设该环境变量，直接连接本机 MySQL 8.0。

**现场操作流程**：打开 `AppConfig.kt` 第 140 至 165 行展示 `managed && url == null` 的分支，再打开 `init-db.ps1` 第 105 至 132 行展示分层加载顺序。

**相关数据库知识点**：DDL 幂等性、`information_schema` 元数据字典、动态 SQL、binlog 安全限制、JDBC 数据库抽象与方言兼容。

---

## 五、现场演示应急处理

1. **桌面应用左下角显示「离线示例」**：说明后端还没就绪或 8765 端口被旧进程占了。停掉 F5 重新按一次，`start-backend-debug.ps1` 会自动清理残留的 DocBox 后端进程，然后点左下角「离线示例 → 重新连接」。
2. **Kotlin 断点变空心灰圈不命中**：先检查打开的是不是 `desktop-backend/src/main/kotlin/` 下的源码，再确认修改代码后没有跳过 `installDist`；如果 `fwcd.kotlin` 在当前环境解析不到行号，把 F5 下拉框切到 `F5 全栈演示调试 (JVM 备选调试器 + Electron 前端)`，用 `vscjava.vscode-java-debug` 附加 5005 端口。
3. **MySQL 插件表格数据没自动刷新**：`cweijan.vscode-mysql-client2` 的表格页签默认不自动轮询，在 F5 放行后点表头刷新按钮，或者直接看底部跑着的 `[5] 实时监控 MySQL 表项变动` 终端。
4. **想演示大样本排行榜和 8 条综合查询**：在 MySQL 插件切到 `docbox_demo` 库，直接运行 `queries_demo.sql`，效果更饱满且不污染 `docbox` 库。
5. **演示库数据改乱了想还原**：在 VSCode 终端执行 `.\desktop-backend\scripts\init-db.ps1 -User root -Password 123456 -Database docbox_demo -WithSeed -Verify`，几秒就能幂等重置并通过自动校验。
