-- ============================================================================
-- DocBox 演示前一键清空业务数据脚本
-- 说明：
--   1. 仅清空业务数据，保留 14 张表结构、索引、CHECK 约束、4 个视图、4 个触发器、
--      6 个存储过程、1 个自定义函数以及 schema_version 版本记录。
--   2. app_settings 与 profile 为单行配置表（后端要求 id = 1 必须存在），
--      清空后会立即重建默认单行，避免后端报错。
--   3. 先删 books 再删 book_folders（满足外键约束），最后清空 db_audit_log 并重置自增 ID，
--      消除删 book_folders 时触发 trg_book_folders_after_delete 产生的清理审计行。
-- ============================================================================

SET SESSION SQL_SAFE_UPDATES = 0;

-- 1. 清空笔记、草稿、统计、阅读进度与资源元数据
DELETE FROM note_drafts;
DELETE FROM notes;
DELETE FROM stats_rows;
DELETE FROM reading_progress;
DELETE FROM book_ignored;
DELETE FROM dictionary_packs;
DELETE FROM fonts;
DELETE FROM note_backgrounds;

-- 2. 先删子表 books，再删父表 book_folders
DELETE FROM books;
DELETE FROM book_folders;

-- 3. 清空审计日志（放在删除 book_folders 之后，连同触发器产生的清理记录一并归零）
TRUNCATE TABLE db_audit_log;

-- 4. 重置单行表 app_settings 与 profile 为初始默认值（确保 id = 1 存在）
DELETE FROM app_settings;
INSERT INTO app_settings (id) VALUES (1);

DELETE FROM profile;
INSERT INTO profile (id) VALUES (1);

-- 5. 输出清空后的 14 张表行数核对摘要
SELECT 'notes' AS table_name, COUNT(*) AS row_count FROM notes
UNION ALL SELECT 'note_drafts', COUNT(*) FROM note_drafts
UNION ALL SELECT 'book_folders', COUNT(*) FROM book_folders
UNION ALL SELECT 'books', COUNT(*) FROM books
UNION ALL SELECT 'book_ignored', COUNT(*) FROM book_ignored
UNION ALL SELECT 'reading_progress', COUNT(*) FROM reading_progress
UNION ALL SELECT 'stats_rows', COUNT(*) FROM stats_rows
UNION ALL SELECT 'dictionary_packs', COUNT(*) FROM dictionary_packs
UNION ALL SELECT 'fonts', COUNT(*) FROM fonts
UNION ALL SELECT 'note_backgrounds', COUNT(*) FROM note_backgrounds
UNION ALL SELECT 'db_audit_log', COUNT(*) FROM db_audit_log
UNION ALL SELECT 'app_settings (默认单行)', COUNT(*) FROM app_settings
UNION ALL SELECT 'profile (默认单行)', COUNT(*) FROM profile
UNION ALL SELECT 'schema_version (保留版本)', COUNT(*) FROM schema_version;
