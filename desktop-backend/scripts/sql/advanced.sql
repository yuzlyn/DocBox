-- DocBox 桌面端数据库 · 高级对象与物理优化脚本
-- 执行方式：由 scripts/init-db.ps1 在 schema.sql 之后加载，或手动导入目标库。
-- 幂等要求：可对同一库连续多次执行而不报错，适用于新库初始化与老库增量升级。

-- ============================================================================
-- 第 1 节：幂等辅助过程、CHECK 约束与索引优化（阶段二）
-- ============================================================================

DELIMITER $$

-- 1.1 幂等添加 CHECK 约束（MySQL 8.0 不支持 ADD CONSTRAINT IF NOT EXISTS）
DROP PROCEDURE IF EXISTS _docbox_add_check$$
CREATE PROCEDURE _docbox_add_check(
    IN p_table VARCHAR(64),
    IN p_name  VARCHAR(64),
    IN p_expr  VARCHAR(512)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.table_constraints
        WHERE table_schema = DATABASE()
          AND table_name = p_table
          AND constraint_name = p_name
          AND constraint_type = 'CHECK'
    ) THEN
        SET @ddl = CONCAT(
            'ALTER TABLE `', p_table,
            '` ADD CONSTRAINT `', p_name,
            '` CHECK (', p_expr, ')'
        );
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$

-- 1.2 幂等添加普通索引（MySQL 8.0 不支持 CREATE INDEX IF NOT EXISTS）
DROP PROCEDURE IF EXISTS _docbox_add_index$$
CREATE PROCEDURE _docbox_add_index(
    IN p_table VARCHAR(64),
    IN p_name  VARCHAR(64),
    IN p_cols  VARCHAR(255)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.statistics
        WHERE table_schema = DATABASE()
          AND table_name = p_table
          AND index_name = p_name
    ) THEN
        SET @ddl = CONCAT(
            'ALTER TABLE `', p_table,
            '` ADD INDEX `', p_name, '` ', p_cols
        );
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$

-- 1.3 幂等删除冗余索引
DROP PROCEDURE IF EXISTS _docbox_drop_index$$
CREATE PROCEDURE _docbox_drop_index(
    IN p_table VARCHAR(64),
    IN p_name  VARCHAR(64)
)
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.statistics
        WHERE table_schema = DATABASE()
          AND table_name = p_table
          AND index_name = p_name
    ) THEN
        SET @ddl = CONCAT(
            'ALTER TABLE `', p_table,
            '` DROP INDEX `', p_name, '`'
        );
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$

DELIMITER ;

-- 1.4 业务 CHECK 约束（均已核实与后端写入语义完全一致）
-- stats_rows：事件类型仅限 r/o/e，累计值严格为正
CALL _docbox_add_check('stats_rows', 'chk_stats_kind', "kind IN ('r', 'o', 'e')");
CALL _docbox_add_check('stats_rows', 'chk_stats_value', 'value > 0');

-- dictionary_packs / fonts / note_backgrounds：计数与字节大小非负
CALL _docbox_add_check('dictionary_packs', 'chk_dict_entry_count', 'entry_count >= 0');
CALL _docbox_add_check('dictionary_packs', 'chk_dict_byte_size', 'byte_size >= 0');
CALL _docbox_add_check('fonts', 'chk_fonts_byte_size', 'byte_size >= 0');
CALL _docbox_add_check('note_backgrounds', 'chk_backgrounds_byte_size', 'byte_size >= 0');

-- app_settings：阅读器三项数值范围与 SettingsStore 读写钳制常量严格一致
CALL _docbox_add_check('app_settings', 'chk_settings_reader_text_scale', 'reader_text_scale BETWEEN 70 AND 200');
CALL _docbox_add_check('app_settings', 'chk_settings_reader_line_height', 'reader_line_height BETWEEN 13 AND 21');
CALL _docbox_add_check('app_settings', 'chk_settings_reader_margin', 'reader_margin BETWEEN 12 AND 40');

-- 注：reading_progress 的 CHECK (chapter >= 0, fraction BETWEEN 0 AND 1)
-- 将在阶段三创建 BEFORE INSERT / BEFORE UPDATE 钳制触发器之后添加，
-- 以避免后端 ProgressStore.save() 写入未钳制浮点值时报错。

-- 1.5 基于 EXPLAIN 实测结果的索引优化
-- 覆盖「按笔记本标签筛选 + 按最后修改时间排序」，消除 Using filesort
CALL _docbox_add_index('notes', 'idx_notes_tag_modified', '(notebook_tag, last_modified)');

-- 覆盖「按事件类型 + 日期区间聚合」，并替代左前缀冗余的单列索引 idx_stats_kind
CALL _docbox_add_index('stats_rows', 'idx_stats_kind_day', '(kind, day)');
CALL _docbox_drop_index('stats_rows', 'idx_stats_kind');

-- ============================================================================
-- 第 2 节：视图（阶段三）
-- ============================================================================

-- 2.1 书架总览视图：左连接来源目录，保留手动导入（folder_id IS NULL）的书籍
CREATE OR REPLACE VIEW v_book_shelf AS
SELECT
    b.id,
    b.file_name,
    b.display_name,
    b.added_at,
    b.last_opened_at,
    b.folder_id,
    f.name AS folder_name,
    f.path AS folder_path,
    CASE WHEN b.last_opened_at > 0 THEN 1 ELSE 0 END AS has_opened
FROM books AS b
LEFT JOIN book_folders AS f ON b.folder_id = f.id;

-- 2.2 笔记与草稿对照视图：展示是否有未落盘草稿及草稿领先时长（毫秒）
CREATE OR REPLACE VIEW v_note_draft_overview AS
SELECT
    n.id AS note_id,
    n.title,
    n.notebook_tag,
    n.last_modified,
    CASE WHEN d.note_id IS NOT NULL THEN 1 ELSE 0 END AS has_draft,
    d.title AS draft_title,
    d.updated_at AS draft_updated_at,
    CASE
        WHEN d.note_id IS NOT NULL THEN d.updated_at - n.last_modified
        ELSE NULL
    END AS draft_lead_ms
FROM notes AS n
LEFT JOIN note_drafts AS d ON n.id = d.note_id;

-- 2.3 每日统计汇总视图：按日期与事件类型聚合总量和涉及对象数，支撑热力图
CREATE OR REPLACE VIEW v_stats_daily_summary AS
SELECT
    day,
    kind,
    SUM(value) AS total_value,
    COUNT(*) AS object_count
FROM stats_rows
GROUP BY day, kind;

-- 2.4 笔记本标签统计视图：按标签聚合笔记篇数、正文总字符数与最近修改时间
CREATE OR REPLACE VIEW v_notebook_tag_stats AS
SELECT
    notebook_tag,
    COUNT(*) AS note_count,
    COALESCE(SUM(CHAR_LENGTH(content)), 0) AS total_chars,
    MAX(last_modified) AS latest_modified_at
FROM notes
GROUP BY notebook_tag;

-- ============================================================================
-- 第 3 节：触发器与 reading_progress 约束（阶段三）
-- ============================================================================

DELIMITER $$

-- 3.1 删除书库来源目录时写审计日志
-- 说明：InnoDB 外键 ON DELETE SET NULL 不会触发 books 上的触发器，审计需挂在 book_folders 上
DROP TRIGGER IF EXISTS trg_book_folders_after_delete$$
CREATE TRIGGER trg_book_folders_after_delete
AFTER DELETE ON book_folders
FOR EACH ROW
BEGIN
    INSERT INTO db_audit_log (table_name, action_type, record_key, detail, created_at)
    VALUES (
        'book_folders',
        'DELETE',
        OLD.id,
        CONCAT('folder=', OLD.name, '; path=', LEFT(OLD.path, 500)),
        UNIX_TIMESTAMP() * 1000
    );
END$$

-- 3.2 阅读进度写入前钳制（ProgressStore.save 使用 INSERT ... ON DUPLICATE KEY UPDATE，INSERT/UPDATE 均需覆盖）
DROP TRIGGER IF EXISTS trg_reading_progress_before_insert$$
CREATE TRIGGER trg_reading_progress_before_insert
BEFORE INSERT ON reading_progress
FOR EACH ROW
BEGIN
    IF NEW.chapter < 0 THEN
        SET NEW.chapter = 0;
    END IF;
    IF NEW.fraction < 0 THEN
        SET NEW.fraction = 0;
    ELSEIF NEW.fraction > 1 THEN
        SET NEW.fraction = 1;
    END IF;
END$$

DROP TRIGGER IF EXISTS trg_reading_progress_before_update$$
CREATE TRIGGER trg_reading_progress_before_update
BEFORE UPDATE ON reading_progress
FOR EACH ROW
BEGIN
    IF NEW.chapter < 0 THEN
        SET NEW.chapter = 0;
    END IF;
    IF NEW.fraction < 0 THEN
        SET NEW.fraction = 0;
    ELSEIF NEW.fraction > 1 THEN
        SET NEW.fraction = 1;
    END IF;
END$$

-- 3.3 保护 notes.created_at 不被更新为 0 或更小值（不干预 last_modified，允许合法旧文件覆盖）
DROP TRIGGER IF EXISTS trg_notes_before_update$$
CREATE TRIGGER trg_notes_before_update
BEFORE UPDATE ON notes
FOR EACH ROW
BEGIN
    IF OLD.created_at > 0 AND (NEW.created_at <= 0 OR NEW.created_at < OLD.created_at) THEN
        SET NEW.created_at = OLD.created_at;
    END IF;
END$$

DELIMITER ;

-- 3.4 在阅读进度钳制触发器上线后再添加 CHECK 约束，确保未钳制写入先被规范化而不报错
CALL _docbox_add_check('reading_progress', 'chk_progress_chapter', 'chapter >= 0');
CALL _docbox_add_check('reading_progress', 'chk_progress_fraction', 'fraction BETWEEN 0 AND 1');

-- ============================================================================
-- 第 4 节：存储过程与自定义函数（阶段三）
-- ============================================================================

DELIMITER $$

-- 4.1 记录统计事件：与 StatsRepository.record() 语义一致，非法参数抛出 SQLSTATE 45000
DROP PROCEDURE IF EXISTS sp_record_stat$$
CREATE PROCEDURE sp_record_stat(
    IN p_day   DATE,
    IN p_kind  CHAR(1),
    IN p_key   VARCHAR(255),
    IN p_name  VARCHAR(512),
    IN p_value BIGINT
)
BEGIN
    IF p_day IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'p_day cannot be NULL';
    END IF;
    IF p_kind IS NULL OR p_kind NOT IN ('r', 'o', 'e') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'p_kind must be one of r, o, e';
    END IF;
    IF p_key IS NULL OR TRIM(p_key) = '' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'p_key cannot be empty';
    END IF;
    IF p_value IS NULL OR p_value <= 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'p_value must be greater than 0';
    END IF;

    INSERT INTO stats_rows (day, kind, object_key, name, value)
    VALUES (p_day, p_kind, p_key, COALESCE(p_name, ''), p_value)
    ON DUPLICATE KEY UPDATE
        value = value + VALUES(value),
        name  = VALUES(name);
END$$

-- 4.2 关键词与可选标签检索笔记（p_tag 为 NULL 或空串时不过滤标签）
DROP PROCEDURE IF EXISTS sp_search_notes$$
CREATE PROCEDURE sp_search_notes(
    IN p_keyword VARCHAR(255),
    IN p_tag     VARCHAR(255)
)
BEGIN
    SELECT
        id,
        title,
        notebook_tag,
        last_modified,
        created_at,
        CHAR_LENGTH(content) AS content_length
    FROM notes
    WHERE (p_tag IS NULL OR p_tag = '' OR notebook_tag = p_tag)
      AND (
          p_keyword IS NULL
          OR p_keyword = ''
          OR title LIKE CONCAT('%', p_keyword, '%')
          OR content LIKE CONCAT('%', p_keyword, '%')
      )
    ORDER BY last_modified DESC;
END$$

-- 4.3 事务演示过程：原子删除笔记、关联草稿并写入审计日志
-- 注意：仅为数据库事务与异常处理演示，不删磁盘 .md 文件、不接入后端 API、前端不得调用
DROP PROCEDURE IF EXISTS sp_delete_note_with_audit$$
CREATE PROCEDURE sp_delete_note_with_audit(
    IN p_note_id VARCHAR(191)
)
BEGIN
    DECLARE v_title VARCHAR(512) DEFAULT NULL;
    DECLARE v_draft_cnt INT DEFAULT 0;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;

    SELECT title INTO v_title
    FROM notes
    WHERE id = p_note_id
    FOR UPDATE;

    IF v_title IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'note not found for deletion';
    END IF;

    DELETE FROM note_drafts WHERE note_id = p_note_id;
    SET v_draft_cnt = ROW_COUNT();

    DELETE FROM notes WHERE id = p_note_id;

    INSERT INTO db_audit_log (table_name, action_type, record_key, detail, created_at)
    VALUES (
        'notes',
        'DELETE',
        p_note_id,
        CONCAT('title=', LEFT(v_title, 400), '; drafts_deleted=', v_draft_cnt),
        UNIX_TIMESTAMP() * 1000
    );

    COMMIT;
END$$

-- 4.4 自定义标量函数：统计指定笔记本标签下的笔记篇数
-- 说明：MySQL 8.0 默认开启 binlog 且 log_bin_trust_function_creators=0，必须显式声明 READS SQL DATA
DROP FUNCTION IF EXISTS fn_note_tag_count$$
CREATE FUNCTION fn_note_tag_count(p_tag VARCHAR(255))
RETURNS INT
READS SQL DATA
BEGIN
    DECLARE v_count INT DEFAULT 0;
    SELECT COUNT(*) INTO v_count
    FROM notes
    WHERE notebook_tag = p_tag;
    RETURN v_count;
END$$

DELIMITER ;
