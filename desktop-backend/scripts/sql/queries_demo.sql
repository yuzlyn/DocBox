-- DocBox 桌面端数据库 · 综合查询演示脚本（阶段三）
-- 说明：覆盖多表内/外连接、GROUP BY + HAVING、EXISTS / NOT EXISTS、
--       UNION 跨表检索、窗口函数 RANK()、日期函数、CASE WHEN 与 ORDER BY ... LIMIT。
-- 注意：reading_progress.book_key 为内容摘要，与 books.id 无连接键，本脚本严格不连接这两张表。

-- ============================================================================
-- 查询 1：多表左外连接（LEFT JOIN）+ CASE WHEN + ORDER BY
-- 课程知识点：外连接保留主表孤立行、CASE WHEN 条件分支、时间戳排序
-- 业务含义：查询书架全部书籍及其来源目录信息，并标记“已读过 / 未打开”状态
-- ============================================================================
SELECT
    b.id AS book_id,
    b.display_name,
    COALESCE(f.name, '手动导入(无目录)') AS source_folder,
    CASE
        WHEN b.last_opened_at > 0 THEN '已打开'
        ELSE '未打开'
    END AS open_status,
    b.added_at,
    b.last_opened_at
FROM books AS b
LEFT JOIN book_folders AS f ON b.folder_id = f.id
ORDER BY b.last_opened_at DESC, b.added_at DESC;

-- ============================================================================
-- 查询 2：多表内连接（INNER JOIN）+ 数值比较
-- 课程知识点：等值内连接、列间运算
-- 业务含义：找出当前存在未落盘草稿且草稿比磁盘版本更新的笔记，提示用户恢复或保存
-- ============================================================================
SELECT
    n.id AS note_id,
    n.title AS saved_title,
    d.title AS draft_title,
    n.notebook_tag,
    (d.updated_at - n.last_modified) AS lead_ms
FROM notes AS n
INNER JOIN note_drafts AS d ON n.id = d.note_id
WHERE d.updated_at > n.last_modified
ORDER BY lead_ms DESC;

-- ============================================================================
-- 查询 3：分组聚合（GROUP BY）+ HAVING + 聚合函数
-- 课程知识点：COUNT / SUM / AVG / MAX 聚合、HAVING 分组过滤
-- 业务含义：统计笔记篇数不少于 2 篇的活跃笔记本，输出篇数、总字数与平均字数
-- ============================================================================
SELECT
    notebook_tag,
    COUNT(*) AS note_count,
    SUM(CHAR_LENGTH(content)) AS total_chars,
    ROUND(AVG(CHAR_LENGTH(content)), 1) AS avg_chars,
    MAX(last_modified) AS latest_modified_at
FROM notes
GROUP BY notebook_tag
HAVING COUNT(*) >= 2
ORDER BY note_count DESC, total_chars DESC;

-- ============================================================================
-- 查询 4：NOT EXISTS 相关子查询
-- 课程知识点：NOT EXISTS 存在性检测、跨表逻辑对照
-- 业务含义：筛选“从未打开过且无任何阅读/打开统计记录”的闲置书籍
-- ============================================================================
SELECT
    b.id AS book_id,
    b.display_name,
    b.file_name,
    b.added_at
FROM books AS b
WHERE b.last_opened_at = 0
  AND NOT EXISTS (
      SELECT 1
      FROM stats_rows AS s
      WHERE s.kind IN ('r', 'o')
        AND (s.object_key = b.id OR s.name = b.display_name)
  )
ORDER BY b.added_at ASC;

-- ============================================================================
-- 查询 5：UNION ALL 跨表统一检索 + ORDER BY ... LIMIT
-- 课程知识点：集合并运算（UNION ALL）、常量列标注来源、分页/Top-N 限制
-- 业务含义：按关键词跨“笔记”与“书籍”两张业务表统一检索，返回最近活跃的前 10 条结果
-- ============================================================================
SELECT item_type, item_id, item_name, sort_ts
FROM (
    SELECT
        'note' AS item_type,
        id AS item_id,
        title AS item_name,
        last_modified AS sort_ts
    FROM notes
    WHERE title LIKE '%数据库%' OR content LIKE '%数据库%'
    UNION ALL
    SELECT
        'book' AS item_type,
        id AS item_id,
        display_name AS item_name,
        GREATEST(added_at, last_opened_at) AS sort_ts
    FROM books
    WHERE display_name LIKE '%数据库%' OR file_name LIKE '%数据库%'
) AS merged
ORDER BY sort_ts DESC
LIMIT 10;

-- ============================================================================
-- 查询 6：窗口函数 RANK() + 日期函数 + ORDER BY ... LIMIT
-- 课程知识点：CTE（WITH）、窗口函数 RANK() OVER (...)、CURDATE()/DATE_SUB()
-- 业务含义：统计近 30 天阅读时长（kind = 'r'）排行榜 Top-5
-- ============================================================================
WITH recent_reading AS (
    SELECT
        object_key,
        MAX(name) AS object_name,
        SUM(value) AS total_seconds,
        COUNT(DISTINCT day) AS active_days
    FROM stats_rows
    WHERE kind = 'r'
      AND day BETWEEN DATE_SUB(CURDATE(), INTERVAL 30 DAY) AND CURDATE()
    GROUP BY object_key
)
SELECT
    RANK() OVER (ORDER BY total_seconds DESC) AS read_rank,
    object_key,
    object_name,
    total_seconds,
    ROUND(total_seconds / 60.0, 1) AS total_minutes,
    active_days
FROM recent_reading
ORDER BY read_rank ASC, object_key ASC
LIMIT 5;

-- ============================================================================
-- 查询 7：日期函数 + CASE WHEN 条件聚合（行转列透视）
-- 课程知识点：DATE_SUB()、SUM(CASE WHEN ... THEN ... ELSE 0 END) 条件聚合
-- 业务含义：按天汇总近 30 天的阅读秒数、打开次数与编辑次数，直接支撑统计面板
-- ============================================================================
SELECT
    day,
    SUM(CASE WHEN kind = 'r' THEN value ELSE 0 END) AS reading_seconds,
    SUM(CASE WHEN kind = 'o' THEN value ELSE 0 END) AS open_count,
    SUM(CASE WHEN kind = 'e' THEN value ELSE 0 END) AS edit_count
FROM stats_rows
WHERE day BETWEEN DATE_SUB(CURDATE(), INTERVAL 30 DAY) AND CURDATE()
GROUP BY day
ORDER BY day DESC;

-- ============================================================================
-- 查询 8：自定义标量函数 + 视图联合验证
-- 课程知识点：标量函数调用（fn_note_tag_count）、视图查询（v_notebook_tag_stats）
-- 业务含义：核对各笔记本标签的视图统计篇数与自定义函数返回值是否一致
-- ============================================================================
SELECT
    notebook_tag,
    note_count AS view_note_count,
    fn_note_tag_count(notebook_tag) AS fn_note_count,
    total_chars
FROM v_notebook_tag_stats
ORDER BY note_count DESC;
