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
