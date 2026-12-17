-- DocBox 桌面端数据库 · 实库自动校验脚本（阶段四）
-- 用途：验证表/视图/触发器/存储过程/函数存在性、触发器钳制与审计行为、
--       存储过程与函数执行结果、以及 CHECK 约束对违规写入的拦截能力。
-- 特点：所有测试数据均使用 __verify_* 前缀并在结束前清理，可安全重复执行。

DELIMITER $$

DROP PROCEDURE IF EXISTS _docbox_run_verify$$
CREATE PROCEDURE _docbox_run_verify()
BEGIN
    DECLARE v_cnt INT DEFAULT 0;
    DECLARE v_chapter INT DEFAULT -1;
    DECLARE v_fraction DOUBLE DEFAULT -1;
    DECLARE v_created BIGINT DEFAULT 0;
    DECLARE v_stat_val BIGINT DEFAULT 0;
    DECLARE v_folder_id VARCHAR(64) DEFAULT 'non_null';
    DECLARE v_rejected INT DEFAULT 0;

    -- ------------------------------------------------------------------------
    -- 1. 对象存在性断言（14 表、4 视图、4 触发器、至少 6 过程、1 函数、v2 版本）
    -- ------------------------------------------------------------------------
    SELECT COUNT(*) INTO v_cnt
    FROM information_schema.tables
    WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE';
    IF v_cnt < 14 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: expected at least 14 base tables';
    END IF;

    SELECT COUNT(*) INTO v_cnt
    FROM information_schema.tables
    WHERE table_schema = DATABASE() AND table_type = 'VIEW';
    IF v_cnt < 4 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: expected at least 4 views';
    END IF;

    SELECT COUNT(*) INTO v_cnt
    FROM information_schema.triggers
    WHERE trigger_schema = DATABASE();
    IF v_cnt < 4 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: expected at least 4 triggers';
    END IF;

    SELECT COUNT(*) INTO v_cnt
    FROM information_schema.routines
    WHERE routine_schema = DATABASE() AND routine_type = 'PROCEDURE';
    IF v_cnt < 6 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: expected at least 6 procedures';
    END IF;

    SELECT COUNT(*) INTO v_cnt
    FROM information_schema.routines
    WHERE routine_schema = DATABASE() AND routine_type = 'FUNCTION';
    IF v_cnt < 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: expected at least 1 function';
    END IF;

    SELECT COUNT(*) INTO v_cnt
    FROM schema_version
    WHERE version IN (1, 2);
    IF v_cnt <> 2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: schema_version missing 1 or 2';
    END IF;

    -- ------------------------------------------------------------------------
    -- 2. 触发器行为断言：reading_progress 写入与更新钳制
    -- ------------------------------------------------------------------------
    DELETE FROM reading_progress WHERE book_key = '__verify_prog__';

    INSERT INTO reading_progress (book_key, chapter, anchor, fraction, updated_at)
    VALUES ('__verify_prog__', -5, 'a', 1.5, 1797400000000);

    SELECT chapter, fraction INTO v_chapter, v_fraction
    FROM reading_progress WHERE book_key = '__verify_prog__';
    IF v_chapter <> 0 OR v_fraction <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: BEFORE INSERT clamp trigger failed';
    END IF;

    INSERT INTO reading_progress (book_key, chapter, anchor, fraction, updated_at)
    VALUES ('__verify_prog__', -2, 'b', -0.4, 1797400100000)
    ON DUPLICATE KEY UPDATE
        chapter = VALUES(chapter),
        fraction = VALUES(fraction),
        updated_at = VALUES(updated_at);

    SELECT chapter, fraction INTO v_chapter, v_fraction
    FROM reading_progress WHERE book_key = '__verify_prog__';
    IF v_chapter <> 0 OR v_fraction <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: BEFORE UPDATE clamp trigger failed';
    END IF;
    DELETE FROM reading_progress WHERE book_key = '__verify_prog__';

    -- ------------------------------------------------------------------------
    -- 3. 触发器行为断言：book_folders 删除置空外键 + 写审计日志
    -- ------------------------------------------------------------------------
    DELETE FROM books WHERE id = '__verify_book__';
    DELETE FROM book_folders WHERE id = '__verify_folder__';
    DELETE FROM db_audit_log WHERE record_key = '__verify_folder__';

    INSERT INTO book_folders (id, path, name, added_at, last_scan_at)
    VALUES ('__verify_folder__', 'D:\\Verify\\Tmp', '校验临时目录', 1797400000000, 1797400000000);
    INSERT INTO books (id, file_name, display_name, added_at, last_opened_at, folder_id)
    VALUES ('__verify_book__', '__verify__.epub', '校验临时书籍', 1797400000000, 0, '__verify_folder__');

    DELETE FROM book_folders WHERE id = '__verify_folder__';

    SELECT folder_id INTO v_folder_id FROM books WHERE id = '__verify_book__';
    IF v_folder_id IS NOT NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: FK ON DELETE SET NULL did not clear folder_id';
    END IF;

    SELECT COUNT(*) INTO v_cnt
    FROM db_audit_log
    WHERE table_name = 'book_folders' AND action_type = 'DELETE' AND record_key = '__verify_folder__';
    IF v_cnt < 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: trg_book_folders_after_delete did not log audit';
    END IF;

    DELETE FROM books WHERE id = '__verify_book__';
    DELETE FROM db_audit_log WHERE record_key = '__verify_folder__';

    -- ------------------------------------------------------------------------
    -- 4. 触发器 + 存储过程 + 函数断言：notes created_at 保护、sp_record_stat、
    --    fn_note_tag_count、sp_delete_note_with_audit
    -- ------------------------------------------------------------------------
    DELETE FROM note_drafts WHERE note_id = '__verify_note__.md';
    DELETE FROM notes WHERE id = '__verify_note__.md';
    DELETE FROM db_audit_log WHERE record_key = '__verify_note__.md';

    INSERT INTO notes (id, title, uri_string, content, notebook_tag, last_modified, created_at)
    VALUES ('__verify_note__.md', '校验笔记', 'file:///verify', '正文', '__verify_tag__', 1797400000000, 1797100000000);
    INSERT INTO note_drafts (note_id, title, content, updated_at)
    VALUES ('__verify_note__.md', '校验草稿', '草稿', 1797405000000);

    UPDATE notes SET created_at = 0 WHERE id = '__verify_note__.md';
    SELECT created_at INTO v_created FROM notes WHERE id = '__verify_note__.md';
    IF v_created <> 1797100000000 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: trg_notes_before_update did not protect created_at';
    END IF;

    IF fn_note_tag_count('__verify_tag__') <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: fn_note_tag_count returned unexpected count';
    END IF;

    CALL sp_delete_note_with_audit('__verify_note__.md');
    SELECT COUNT(*) INTO v_cnt FROM notes WHERE id = '__verify_note__.md';
    IF v_cnt <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: sp_delete_note_with_audit did not delete note';
    END IF;
    SELECT COUNT(*) INTO v_cnt FROM note_drafts WHERE note_id = '__verify_note__.md';
    IF v_cnt <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: sp_delete_note_with_audit did not delete draft';
    END IF;
    SELECT COUNT(*) INTO v_cnt
    FROM db_audit_log
    WHERE table_name = 'notes' AND action_type = 'DELETE' AND record_key = '__verify_note__.md';
    IF v_cnt < 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: sp_delete_note_with_audit did not log audit';
    END IF;
    DELETE FROM db_audit_log WHERE record_key = '__verify_note__.md';

    DELETE FROM stats_rows WHERE object_key = '__verify_stat__';
    CALL sp_record_stat(CURDATE(), 'r', '__verify_stat__', '校验对象', 120);
    CALL sp_record_stat(CURDATE(), 'r', '__verify_stat__', '校验对象', 80);
    SELECT value INTO v_stat_val
    FROM stats_rows
    WHERE day = CURDATE() AND kind = 'r' AND object_key = '__verify_stat__';
    IF v_stat_val <> 200 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: sp_record_stat did not accumulate to 200';
    END IF;
    DELETE FROM stats_rows WHERE object_key = '__verify_stat__';

    -- ------------------------------------------------------------------------
    -- 5. CHECK 约束拒绝违规写入反例断言
    -- ------------------------------------------------------------------------
    BEGIN
        DECLARE CONTINUE HANDLER FOR SQLEXCEPTION SET v_rejected = 1;
        SET v_rejected = 0;
        INSERT INTO stats_rows (day, kind, object_key, name, value)
        VALUES (CURDATE(), 'r', '__verify_bad__', '违规统计', 0);
    END;
    IF v_rejected <> 1 THEN
        DELETE FROM stats_rows WHERE object_key = '__verify_bad__';
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: chk_stats_value did not reject value=0';
    END IF;

    BEGIN
        DECLARE CONTINUE HANDLER FOR SQLEXCEPTION SET v_rejected = 1;
        SET v_rejected = 0;
        UPDATE app_settings SET reader_text_scale = 999 WHERE id = 1;
    END;
    IF v_rejected <> 1 THEN
        UPDATE app_settings SET reader_text_scale = 100 WHERE id = 1;
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'VERIFY FAILED: chk_settings_reader_text_scale did not reject 999';
    END IF;

    SELECT
        'PASS' AS verify_status,
        'objects + triggers + procedures + function + CHECK rejections all verified' AS detail;
END$$

DELIMITER ;

CALL _docbox_run_verify();
DROP PROCEDURE IF EXISTS _docbox_run_verify;
