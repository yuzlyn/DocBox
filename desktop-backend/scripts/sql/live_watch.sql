-- ============================================================================
-- DocBox 现场答辩实时观察 SQL 面板（配合 VSCode MySQL 插件 CodeLens 一键 Run）
-- 使用方式：
--   1. 在 VSCode 左侧 Database 面板连接 127.0.0.1:3306 / docbox（或 docbox_demo）
--   2. 在本文件上方选择已连接的 docbox 库，点击每条 SQL 上方的 Run 按钮即可实时查看表项变动
-- ============================================================================

USE docbox;

-- 【总览】一键查看 14 张核心表当前行数
SELECT 'notes' AS table_name, COUNT(*) AS row_count FROM notes
UNION ALL SELECT 'note_drafts', COUNT(*) FROM note_drafts
UNION ALL SELECT 'book_folders', COUNT(*) FROM book_folders
UNION ALL SELECT 'books', COUNT(*) FROM books
UNION ALL SELECT 'book_ignored', COUNT(*) FROM book_ignored
UNION ALL SELECT 'reading_progress', COUNT(*) FROM reading_progress
UNION ALL SELECT 'stats_rows', COUNT(*) FROM stats_rows
UNION ALL SELECT 'app_settings', COUNT(*) FROM app_settings
UNION ALL SELECT 'profile', COUNT(*) FROM profile
UNION ALL SELECT 'dictionary_packs', COUNT(*) FROM dictionary_packs
UNION ALL SELECT 'fonts', COUNT(*) FROM fonts
UNION ALL SELECT 'note_backgrounds', COUNT(*) FROM note_backgrounds
UNION ALL SELECT 'db_audit_log', COUNT(*) FROM db_audit_log
UNION ALL SELECT 'schema_version', COUNT(*) FROM schema_version;

-- ============================================================================
-- 场景 1：笔记新建 / 编辑自动保存 / 草稿 / 删除（notes + note_drafts + 视图）
-- ============================================================================

-- 1.1 查看最新笔记记录（重点观察 id、title、notebook_tag、content、单篇排版覆盖字段与时间戳）
SELECT id, title, notebook_tag, LEFT(content, 50) AS content_preview,
       vertical_layout, writing_guide, background_preset, note_font,
       FROM_UNIXTIME(created_at / 1000) AS created_time,
       FROM_UNIXTIME(last_modified / 1000) AS modified_time,
       source_format
FROM notes
ORDER BY last_modified DESC
LIMIT 10;

-- 1.2 查看未落盘草稿表（在编辑器输入后、落盘前断点处刷新可见记录；落盘成功后自动清理）
SELECT note_id, title, LEFT(content, 60) AS draft_preview,
       FROM_UNIXTIME(updated_at / 1000) AS updated_time
FROM note_drafts
ORDER BY updated_at DESC;

-- 1.3 视图演示：笔记与草稿对照视图 & 笔记本标签聚合视图
SELECT * FROM v_note_draft_overview ORDER BY last_modified DESC LIMIT 10;
SELECT * FROM v_notebook_tag_stats ORDER BY note_count DESC;

-- ============================================================================
-- 场景 2：书库目录 / 电子书导入 / 删除忽略名单 / 外键与触发器审计
-- ============================================================================

-- 2.1 书架总览视图（LEFT JOIN 关联 book_folders，观察 folder_id 置空与保留书籍）
SELECT * FROM v_book_shelf ORDER BY added_at DESC;

-- 2.2 来源目录与忽略名单（删除来自目录的书后，book_ignored 新增记录防止下次扫描重收）
SELECT * FROM book_folders ORDER BY added_at DESC;
SELECT * FROM book_ignored;

-- 2.3 删除来源目录触发的审计日志（trg_book_folders_after_delete 写入 db_audit_log）
SELECT id, table_name, action_type, record_key, detail,
       FROM_UNIXTIME(created_at / 1000) AS audit_time
FROM db_audit_log
ORDER BY id DESC
LIMIT 10;

-- ============================================================================
-- 场景 3：电子书阅读进度与 BEFORE INSERT/UPDATE 钳制触发器
-- ============================================================================

-- 3.1 查看阅读进度（book_key 为内容 SHA-1 前 20 位，重导书籍仍可续读）
SELECT book_key, chapter, anchor, fraction,
       FROM_UNIXTIME(updated_at / 1000) AS updated_time
FROM reading_progress
ORDER BY updated_at DESC;

-- ============================================================================
-- 场景 4：阅读与编辑统计（一天一格复合主键 + ON DUPLICATE KEY UPDATE 累加）
-- ============================================================================

-- 4.1 查看统计明细（kind: r=阅读秒数, o=打开次数, e=编辑保存次数）
SELECT day, kind, object_key, name, value
FROM stats_rows
ORDER BY day DESC, kind, value DESC
LIMIT 20;

-- 4.2 每日统计汇总视图（支撑前端热力图）
SELECT * FROM v_stats_daily_summary ORDER BY day DESC LIMIT 14;

-- ============================================================================
-- 场景 5：全局设置与个人名片（CHECK (id = 1) 单行表）
-- ============================================================================

-- 5.1 观察前端切换深色模式、语言、布局、排序、字号及 v0.1.14 光标/PDF/封面设置时的实时变更
SELECT id, language, dark_mode, note_layout, note_sort,
       reader_text_scale, reader_line_height, reader_margin,
       caret_shape, caret_blink, caret_duration,
       pdf_mode, pdf_margin, pdf_right_to_left, cover_style,
       stats_enabled, card_enabled
FROM app_settings;

-- 5.2 观察个人名片修改
SELECT * FROM profile;

-- ============================================================================
-- 场景 6：课程高级数据库对象现场演示（索引 EXPLAIN / 函数 / 存储过程 / 事务）
-- ============================================================================

-- 6.1 EXPLAIN 验证复合索引 idx_notes_tag_modified 消除 Using filesort
EXPLAIN SELECT id, title, last_modified
FROM notes
WHERE notebook_tag = '默認筆記本'
ORDER BY last_modified DESC
LIMIT 20;

-- 6.2 调用自定义标量函数与检索存储过程
SELECT fn_note_tag_count('默認筆記本') AS default_notebook_count;
CALL sp_search_notes('笔记', NULL);
