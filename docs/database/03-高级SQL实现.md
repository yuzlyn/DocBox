# 03 高级 SQL 对象实现与实测记录

> **阶段**：阶段三（高级 SQL 对象）  
> **对应代码**：[advanced.sql](file:///d:/DocBox/desktop-backend/scripts/sql/advanced.sql)（第 2–4 节）、[queries_demo.sql](file:///d:/DocBox/desktop-backend/scripts/sql/queries_demo.sql)、[users_grants.sql](file:///d:/DocBox/desktop-backend/scripts/sql/users_grants.sql)、[SqlStatementsTest.kt](file:///d:/DocBox/desktop-backend/src/test/kotlin/com/yuzlyn/docbox/desktop/db/SqlStatementsTest.kt)  
> **测试环境**：MySQL `8.0.28`（`docbox_demo`），`@@log_bin = 1`、`@@log_bin_trust_function_creators = 0`。

---

## 1. 视图（Views，4 个）

全部采用 `CREATE OR REPLACE VIEW`，支持重复执行。

| 视图名 | 底层表 | 业务作用 | 关键设计要点 |
|---|---|---|---|
| `v_book_shelf` | `books LEFT JOIN book_folders` | 书架总览，展示书籍所属目录及是否打开过 | 必须使用 `LEFT JOIN`（而非内连接），防止手动导入（`folder_id IS NULL`）的书籍丢失；用 `CASE WHEN last_opened_at > 0 THEN 1 ELSE 0 END` 派生 `has_opened` |
| `v_note_draft_overview` | `notes LEFT JOIN note_drafts` | 笔记与未落盘草稿对照 | 展示 `has_draft` 及草稿领先时长 `draft_lead_ms = d.updated_at - n.last_modified` |
| `v_stats_daily_summary` | `stats_rows` | 每日统计汇总，支撑热力图 | 按 `(day, kind)` 聚合 `SUM(value)` 与 `COUNT(*)` |
| `v_notebook_tag_stats` | `notes` | 笔记本标签维度统计 | 按 `notebook_tag` 统计篇数、正文总字符数 `CHAR_LENGTH(content)` 与最近修改时间 |

**实测输出示例（`docbox_demo`）**：
```text
-- v_book_shelf
id   display_name      folder_name  has_opened
b1   数据库系统概论      计算机书库    1
b2   操作系统导论        临时目录      0
b3   独立导入书目        NULL         1

-- v_note_draft_overview
note_id  title            has_draft  draft_lead_ms
n1.md    数据库实验一笔记   1          5000000
n2.md    数据库索引优化     0          NULL
n3.md    待删事务测试笔记   1          5000000

-- v_stats_daily_summary
day         kind  total_value  object_count
2026-12-17  e     5            1
2026-12-17  r     2400         1
2026-12-16  o     2            1
```

---

## 2. 触发器与 `reading_progress` 约束（4 个触发器 + 2 项 CHECK）

| 触发器名 | 时机与表 | 核心逻辑 | 工程红线说明 |
|---|---|---|---|
| `trg_book_folders_after_delete` | `AFTER DELETE ON book_folders` | 向 `db_audit_log` 写入删除目录的审计记录 | **InnoDB 外键 `ON DELETE SET NULL` 级联动作不会触发 `books` 上的触发器**，因此审计必须挂在被直接删除的 `book_folders` 上 |
| `trg_reading_progress_before_insert` | `BEFORE INSERT ON reading_progress` | 将 `chapter < 0` 钳制为 `0`，`fraction` 钳制到 `[0, 1]` | `ProgressStore.save()` 写入时未钳制且使用 `INSERT ... ON DUPLICATE KEY UPDATE`，必须 `INSERT`/`UPDATE` 两个触发器同时上线 |
| `trg_reading_progress_before_update` | `BEFORE UPDATE ON reading_progress` | 同上 | 覆盖 upsert 更新路径；两触发器上线后再通过 `_docbox_add_check` 补加 `chk_progress_chapter` 与 `chk_progress_fraction` |
| `trg_notes_before_update` | `BEFORE UPDATE ON notes` | 若 `OLD.created_at > 0` 且新值 `<= 0` 或小于旧值，则保留 `OLD.created_at` | **刻意不干预 `last_modified`**，避免静默改写后端写入或破坏旧文件覆盖时的合法时间回退；且不在 `notes` 上建 `AFTER DELETE/INSERT` 审计触发器（避免启动全量扫描刷屏审计表） |

**实测输出**：
- 删除目录 `f2` 后：`books.id = 'b2'` 的 `folder_id` 自动置为 `NULL`，且 `db_audit_log` 新增记录 `book_folders | DELETE | f2 | folder=临时目录; path=D:\\Books\\Temp`。
- 向 `reading_progress` 插入 `(-3, 1.5)` → 读回 `(chapter=0, fraction=1)`；随后用 `ON DUPLICATE KEY UPDATE` 写入 `(-1, -0.4)` → 读回 `(chapter=0, fraction=0)`。
- 对 `notes` 执行 `UPDATE notes SET created_at = 0, last_modified = 1797390000000 WHERE id = 'n1.md'` → `created_at` 保持原值 `1797100000000`，而 `last_modified` 正常更新为 `1797390000000`。

---

## 3. 存储过程、事务与自定义函数（3 个过程 + 1 个函数）

### 3.1 `sp_record_stat(p_day, p_kind, p_key, p_name, p_value)`
- **功能**：校验参数合法性（`p_kind ∈ {'r','o','e'}`、`p_key` 非空、`p_value > 0`），非法时通过 `SIGNAL SQLSTATE '45000'` 抛出明确错误；合法时执行 `INSERT ... ON DUPLICATE KEY UPDATE value = value + VALUES(value), name = VALUES(name)`，与 `StatsRepository.record()` 语义完全一致。
- **实测**：
  - 连续两次调用 `CALL sp_record_stat(CURDATE(), 'r', 'b1', '数据库系统概论', 1800)` 与 `600` → 当日 `value` 累加为 `2400`；
  - 反例调用 `CALL sp_record_stat(CURDATE(), 'r', 'b1', 'bad', 0)` → 抛出 `ERROR 1644 (45000): p_value must be greater than 0`。

### 3.2 `sp_search_notes(p_keyword, p_tag)`
- **功能**：按标题或正文 `LIKE` 模糊检索笔记，并支持可选笔记本标签过滤（`p_tag IS NULL` 或空串时不过滤），按 `last_modified DESC` 排序。
- **实测**：`CALL sp_search_notes('数据库', '学习笔记')` 准确返回 `n2.md`、`n1.md` 两篇笔记。

### 3.3 `sp_delete_note_with_audit(p_note_id)`（显式事务演示）
- **功能**：`START TRANSACTION` → `SELECT ... FOR UPDATE` 锁定并校验笔记存在（不存在则 `SIGNAL SQLSTATE '45000'`）→ 删除 `note_drafts` 对应草稿 → 删除 `notes` 主记录 → 写入 `db_audit_log` → `COMMIT`；任意 SQL 异常由 `DECLARE EXIT HANDLER FOR SQLEXCEPTION` 执行 `ROLLBACK` + `RESIGNAL`。
- **边界声明**：**仅为课程事务与异常处理演示，不删除磁盘 `.md` 文件、不接入后端 HTTP API、前端不得调用。**
- **实测**：
  - 正例 `CALL sp_delete_note_with_audit('n3.md')`：`notes` 与 `note_drafts` 均清零，且 `db_audit_log` 写入 `notes | DELETE | n3.md | title=待删事务测试笔记; drafts_deleted=1`；
  - 反例 `CALL sp_delete_note_with_audit('not_exists.md')`：触发异常处理器回滚并抛出 `ERROR 1644 (45000): note not found for deletion`。

### 3.4 `fn_note_tag_count(p_tag)`
- **功能**：返回指定笔记本标签下的笔记篇数。因本机 MySQL 8.0.28 开启 binlog 且 `log_bin_trust_function_creators = 0`，显式声明 `READS SQL DATA` 避免 1418 报错。
- **实测**：`SELECT fn_note_tag_count('学习笔记'), fn_note_tag_count('不存在标签')` 返回 `2` 与 `0`。

---

## 4. 综合查询演示（`queries_demo.sql`）

[queries_demo.sql](file:///d:/DocBox/desktop-backend/scripts/sql/queries_demo.sql) 共包含 8 条带课程知识点注释的查询，全部已在 `docbox_demo` 实测通过：

| 查询编号 | 覆盖课程知识点 | 业务含义 |
|---|---|---|
| 查询 1 | `LEFT JOIN`、`COALESCE`、`CASE WHEN`、`ORDER BY` | 书架全部书籍、来源目录及“已打开/未打开”状态 |
| 查询 2 | `INNER JOIN`、列间差值计算 | 查找草稿更新于落盘之后的待恢复笔记 |
| 查询 3 | `GROUP BY`、`HAVING`、`COUNT/SUM/AVG/MAX` | 筛选笔记数 ≥ 2 的活跃笔记本标签统计 |
| 查询 4 | `NOT EXISTS` 相关子查询 | 找出从未打开且无阅读/打开统计记录的闲置书籍 |
| 查询 5 | `UNION ALL`、`ORDER BY ... LIMIT` | 按关键词跨 `notes` 与 `books` 联合检索 Top-10 |
| 查询 6 | CTE（`WITH`）、窗口函数 `RANK() OVER (...)`、`DATE_SUB/CURDATE` | 近 30 天阅读时长排行榜 Top-5 |
| 查询 7 | 日期函数 + `SUM(CASE WHEN ...)` 条件聚合 | 近 30 天每日阅读秒数/打开次数/编辑次数横向透视 |
| 查询 8 | 自定义函数 `fn_note_tag_count` + 视图 `v_notebook_tag_stats` | 核对函数与视图统计口径一致性 |

---

## 5. 权限管理与最小权限验证（`users_grants.sql`）

[users_grants.sql](file:///d:/DocBox/desktop-backend/scripts/sql/users_grants.sql) 为手动执行脚本（不纳入 `init-db.ps1` 默认流程，不硬编码真实密码），实测输出如下：

```text
-- 1) SHOW GRANTS FOR 'docbox_app'@'localhost'（后端账号：DML + EXECUTE + 启动 migrate 所需 DDL）
GRANT USAGE ON *.* TO `docbox_app`@`localhost`
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, REFERENCES, INDEX, ALTER, EXECUTE ON `docbox`.* TO `docbox_app`@`localhost`

-- 2) SHOW GRANTS FOR 'docbox_readonly'@'localhost'（只读分析账号）
GRANT USAGE ON *.* TO `docbox_readonly`@`localhost`
GRANT SELECT ON `docbox`.* TO `docbox_readonly`@`localhost`

-- 3) REVOKE REFERENCES ON docbox.* FROM 'docbox_app'@'localhost' 后查看
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, INDEX, ALTER, EXECUTE ON `docbox`.* TO `docbox_app`@`localhost`

-- 4) 只读账号越权删除反例（docbox_readonly 执行 DELETE FROM notes）
ERROR 1142 (42000) at line 1: DELETE command denied to user 'docbox_readonly'@'localhost' for table 'notes'
```

---

## 6. 阶段三验收记录

| 验收项 | 结果 |
|---|---|
| `advanced.sql` 在 `docbox_demo` 连续执行两次 | 0 报错（严格幂等） |
| 4 视图 + 4 触发器 + 2 项 `reading_progress` CHECK + 3 过程 + 1 函数逐项实测 | 正例与反例均符合预期 |
| `queries_demo.sql` 全量实测 | 8 条综合查询全部执行通过并输出正确结果 |
| `users_grants.sql` 权限与越权拒绝实测 | `SHOW GRANTS` / `REVOKE` / `ERROR 1142` 均实测通过 |
| `SqlStatementsTest.kt` 新增 `schema.sql` 与 `advanced.sql` 分句器单测 + `.\gradlew.bat test` | **131 / 131 全部通过** |
