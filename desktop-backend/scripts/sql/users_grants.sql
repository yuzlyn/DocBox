-- DocBox 桌面端数据库 · 权限管理与最小权限演示脚本（阶段三）
-- 执行方式：由管理员（root）手动执行，不纳入 init-db.ps1 默认初始化流程。
-- 安全说明：脚本中不硬编码真实密码，执行前请将占位符替换为强密码
--          （或通过命令行/变量替换后执行）。

-- ============================================================================
-- 1. 创建应用账号与只读账号（幂等）
-- ============================================================================
CREATE USER IF NOT EXISTS 'docbox_app'@'localhost'
    IDENTIFIED BY 'REPLACE_WITH_APP_PASSWORD';

CREATE USER IF NOT EXISTS 'docbox_readonly'@'localhost'
    IDENTIFIED BY 'REPLACE_WITH_READONLY_PASSWORD';

-- ============================================================================
-- 2. 授予最小必要权限
-- ============================================================================
-- 2.1 后端应用账号 docbox_app：
--     除日常 DML 与存储过程执行外，后端启动会调用 Database.migrate() 执行 schema.sql，
--     因此需要具备 CREATE / ALTER / INDEX / REFERENCES 权限，但不授予 DROP / GRANT OPTION。
GRANT SELECT, INSERT, UPDATE, DELETE, EXECUTE, CREATE, ALTER, INDEX, REFERENCES
    ON docbox.* TO 'docbox_app'@'localhost';

-- 2.2 只读分析账号 docbox_readonly：仅授予 SELECT 权限（可进一步收缩为仅授视图）
GRANT SELECT ON docbox.* TO 'docbox_readonly'@'localhost';

-- 可选更细粒度示例（仅授予 4 张汇总视图的只读权限）：
-- REVOKE SELECT ON docbox.* FROM 'docbox_readonly'@'localhost';
-- GRANT SELECT ON docbox.v_book_shelf          TO 'docbox_readonly'@'localhost';
-- GRANT SELECT ON docbox.v_note_draft_overview TO 'docbox_readonly'@'localhost';
-- GRANT SELECT ON docbox.v_stats_daily_summary TO 'docbox_readonly'@'localhost';
-- GRANT SELECT ON docbox.v_notebook_tag_stats  TO 'docbox_readonly'@'localhost';

FLUSH PRIVILEGES;

-- ============================================================================
-- 3. 查看授权结果（SHOW GRANTS）
-- ============================================================================
SHOW GRANTS FOR 'docbox_app'@'localhost';
SHOW GRANTS FOR 'docbox_readonly'@'localhost';

-- ============================================================================
-- 4. 权限回收演示（REVOKE）
--    演示从 docbox_app 临时回收 REFERENCES 后再恢复（或按需调整权限）
-- ============================================================================
-- REVOKE REFERENCES ON docbox.* FROM 'docbox_app'@'localhost';
-- SHOW GRANTS FOR 'docbox_app'@'localhost';
-- GRANT REFERENCES ON docbox.* TO 'docbox_app'@'localhost';

-- ============================================================================
-- 5. 只读账号越权拒绝验证（使用 docbox_readonly 登录后执行，预期报 ERROR 1142）
-- ============================================================================
-- mysql -u docbox_readonly -p docbox -e "DELETE FROM notes WHERE id = '__deny_test__';"
-- 预期报错：ERROR 1142 (42000): DELETE command denied to user 'docbox_readonly'@'localhost' for table 'notes'
