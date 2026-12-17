-- DocBox 桌面端数据库 · 演示数据脚本（阶段四）
-- 定位：用于 docbox_demo 的 SQL 演示、综合查询验证与报告截图（默认不导入真实业务库 docbox）。
-- 说明：无对应磁盘 .md 文件的笔记记录在后端启动扫描时会被合并逻辑清理；
--       本脚本严格幂等（单行表使用 UPDATE，其余表使用 INSERT IGNORE），可重复执行。

-- 1. 全局单例表：个人名片与部分设置（UPDATE）
UPDATE profile
SET nickname    = 'DocBox 演示作者',
    email       = 'demo@docbox.local',
    github      = 'https://github.com/yuzlyn/DocBox',
    avatar_path = 'avatars/demo_avatar.png'
WHERE id = 1;

UPDATE app_settings
SET language            = 'zh-CN',
    reader_text_scale   = 110,
    reader_line_height  = 17,
    reader_margin       = 20,
    stats_enabled       = 1
WHERE id = 1;

-- 2. 书库来源目录（book_folders）
INSERT IGNORE INTO book_folders (id, path, name, added_at, last_scan_at) VALUES
('demo_folder_cs',   'D:\\DemoBooks\\ComputerScience', '计算机专业书库', 1796500000000, 1797400000000),
('demo_folder_lit',  'D:\\DemoBooks\\Literature',      '文学经典书库',   1796600000000, 1797400000000),
('demo_folder_hist', 'D:\\DemoBooks\\History',         '历史社科书库',   1796700000000, 1797400000000);

-- 3. 书架书籍（books：覆盖目录导入、手动导入、已打开与未打开）
INSERT IGNORE INTO books (id, file_name, display_name, added_at, last_opened_at, folder_id) VALUES
('demo_book_01', 'database_system_concepts.epub', '数据库系统概论（第6版）', 1796501000000, 1797460000000, 'demo_folder_cs'),
('demo_book_02', 'ddia.epub',                     '数据密集型应用系统设计',   1796502000000, 1797450000000, 'demo_folder_cs'),
('demo_book_03', 'ostep.epub',                    '操作系统导论',             1796503000000, 0,             'demo_folder_cs'),
('demo_book_04', 'red_chamber.epub',              '红楼梦（竖排校注版）',     1796601000000, 1797440000000, 'demo_folder_lit'),
('demo_book_05', 'wanli_fifteen.mobi',            '万历十五年',               1796701000000, 0,             'demo_folder_hist'),
('demo_book_06', 'kotlin_in_action.fb2',          'Kotlin 实战指南',          1796801000000, 1797430000000, NULL);

-- 4. 忽略书名名单（book_ignored）
INSERT IGNORE INTO book_ignored (file_name) VALUES
('sample_broken_archive.epub'),
('old_duplicate_copy.mobi');

-- 5. 笔记（notes：跨 4 个笔记本标签，覆盖多格式导入来源与排版覆盖）
INSERT IGNORE INTO notes (
    id, title, uri_string, content, notebook_tag, last_modified, created_at,
    vertical_layout, writing_guide, background_preset, background_ink, note_font,
    source_format, source_uri
) VALUES
('study/db_er_design.md', '数据库概念设计与ER图整理', 'file:///demo/study/db_er_design.md',
 '# 数据库概念设计\n梳理 DocBox 14 个实体与三类关联（物理外键、逻辑关联、派生关联）。',
 '学习笔记', 1797460000000, 1796900000000, 0, 'none', 'default', 'auto', 'system', '', ''),

('study/db_index_explain.md', 'MySQL 8.0 索引与 EXPLAIN 调优笔记', 'file:///demo/study/db_index_explain.md',
 '# 索引优化\n通过复合索引 idx_notes_tag_modified 消除 Using filesort，利用 Backward index scan。',
 '学习笔记', 1797450000000, 1796910000000, 0, 'grid', 'paper', 'dark', 'system', '', ''),

('study/db_tx_trigger.md', '触发器、存储过程与事务回滚实验', 'file:///demo/study/db_tx_trigger.md',
 '# 事务与触发器\n总结 InnoDB 外键级联不触发子表触发器、binlog 函数声明 READS SQL DATA 等要点。',
 '学习笔记', 1797440000000, 1796920000000, NULL, NULL, NULL, NULL, NULL, 'docx', 'D:\\Imports\\db_lab.docx'),

('default/welcome.md', 'DocBox 桌面端使用清单', 'file:///demo/default/welcome.md',
 '# 欢迎使用 DocBox\n- [x] 初始化 MySQL 8.0\n- [x] 导入电子书与词典\n- [ ] 完成课程实验报告',
 '默認筆記本', 1797430000000, 1796800000000, NULL, NULL, NULL, NULL, NULL, '', ''),

('default/shortcuts.md', 'Markdown 编辑器常用排版规范', 'file:///demo/default/shortcuts.md',
 '# 排版规范\n支持竖排阅读、稿纸格线、直角引号自动转换与导出 DOCX。',
 '默認筆記本', 1797420000000, 1796810000000, NULL, NULL, NULL, NULL, NULL, 'markdown', 'D:\\Imports\\guide.md'),

('reading/ddia_ch3.md', 'DDIA 第3章：存储引擎与索引摘录', 'file:///demo/reading/ddia_ch3.md',
 '# 存储与检索\n比较 LSM-Tree 与 B-Tree 在读写放大与范围查询上的权衡，联系数据库物理设计。',
 '读书摘录', 1797410000000, 1796950000000, NULL, NULL, 'warm', 'auto', NULL, '', ''),

('reading/red_chamber_notes.md', '红楼梦人物关系随记', 'file:///demo/reading/red_chamber_notes.md',
 '# 读书随记\n金陵十二钗判词与前八十回伏笔对照。',
 '读书摘录', 1797400000000, 1796960000000, 1, 'vertical_line', 'parchment', 'ink', 'NotoSerifSC-Regular.otf', '', ''),

('project/desktop_port_log.md', 'DocBox 桌面端移植架构记录', 'file:///demo/project/desktop_port_log.md',
 '# 移植记录\n后端 Kotlin/JVM 21 + HikariCP + MySQL 8.0，共 42 个 REST 端点。',
 '项目记录', 1797390000000, 1796970000000, NULL, NULL, NULL, NULL, NULL, '', '');

-- 6. 未落盘草稿（note_drafts：部分草稿领先磁盘版本，便于 v_note_draft_overview 与内连接演示）
INSERT IGNORE INTO note_drafts (note_id, title, content, updated_at) VALUES
('study/db_er_design.md', '数据库概念设计与ER图整理（补充 Workbench 步骤）',
 '# 数据库概念设计\n新增 MySQL Workbench 反向工程导出 EER 图流程说明。', 1797468000000),
('reading/ddia_ch3.md', 'DDIA 第3章：存储引擎与索引摘录（未保存修改）',
 '# 存储与检索\n补充 InnoDB 聚簇索引回表代价分析。', 1797419000000),
('default/welcome.md', 'DocBox 桌面端使用清单',
 '# 欢迎使用 DocBox\n草稿时间早于落盘时间示例。', 1797425000000);

-- 7. 阅读进度（reading_progress：book_key 为内容摘要，与 books.id 独立）
INSERT IGNORE INTO reading_progress (book_key, chapter, anchor, fraction, updated_at) VALUES
('a1b2c3d4e5f60718293a', 6,  'sec-6.2', 0.65, 1797460000000),
('b2c3d4e5f60718293a4b', 3,  'sec-3.4', 0.42, 1797450000000),
('c3d4e5f60718293a4b5c', 18, 'ch18-p4', 0.88, 1797440000000),
('d4e5f60718293a4b5c6d', 2,  'sec-2.1', 0.15, 1797430000000);

-- 8. 近 30 天阅读与编辑统计（stats_rows：相对 CURDATE() 动态生成，永不过期）
INSERT IGNORE INTO stats_rows (day, kind, object_key, name, value) VALUES
(CURDATE(),                          'r', 'demo_book_01', '数据库系统概论（第6版）', 2400),
(CURDATE(),                          'r', 'demo_book_02', '数据密集型应用系统设计',   1800),
(CURDATE(),                          'o', 'demo_book_01', '数据库系统概论（第6版）', 2),
(CURDATE(),                          'e', 'study/db_er_design.md', '数据库概念设计与ER图整理', 6),
(DATE_SUB(CURDATE(), INTERVAL 1 DAY), 'r', 'demo_book_01', '数据库系统概论（第6版）', 3000),
(DATE_SUB(CURDATE(), INTERVAL 1 DAY), 'r', 'demo_book_04', '红楼梦（竖排校注版）',     1500),
(DATE_SUB(CURDATE(), INTERVAL 1 DAY), 'e', 'study/db_index_explain.md', 'MySQL 8.0 索引与 EXPLAIN 调优笔记', 4),
(DATE_SUB(CURDATE(), INTERVAL 2 DAY), 'r', 'demo_book_02', '数据密集型应用系统设计',   2700),
(DATE_SUB(CURDATE(), INTERVAL 2 DAY), 'o', 'demo_book_02', '数据密集型应用系统设计',   3),
(DATE_SUB(CURDATE(), INTERVAL 3 DAY), 'r', 'demo_book_06', 'Kotlin 实战指南',          2100),
(DATE_SUB(CURDATE(), INTERVAL 4 DAY), 'r', 'demo_book_04', '红楼梦（竖排校注版）',     1900),
(DATE_SUB(CURDATE(), INTERVAL 5 DAY), 'e', 'study/db_tx_trigger.md', '触发器、存储过程与事务回滚实验', 5),
(DATE_SUB(CURDATE(), INTERVAL 7 DAY), 'r', 'demo_book_01', '数据库系统概论（第6版）', 3600),
(DATE_SUB(CURDATE(), INTERVAL 10 DAY), 'r', 'demo_book_02', '数据密集型应用系统设计',  2200),
(DATE_SUB(CURDATE(), INTERVAL 12 DAY), 'o', 'demo_book_06', 'Kotlin 实战指南',         1),
(DATE_SUB(CURDATE(), INTERVAL 15 DAY), 'r', 'demo_book_04', '红楼梦（竖排校注版）',    2600),
(DATE_SUB(CURDATE(), INTERVAL 20 DAY), 'e', 'project/desktop_port_log.md', 'DocBox 桌面端移植架构记录', 3),
(DATE_SUB(CURDATE(), INTERVAL 25 DAY), 'r', 'demo_book_01', '数据库系统概论（第6版）', 1800);

-- 9. 词典包元数据（dictionary_packs）
INSERT IGNORE INTO dictionary_packs (id, kind, name, builtin, entry_count, byte_size, file_name, created_at) VALUES
('dict_en_zh_builtin', 'en-zh', 'ECDICT 英汉内置词典', 1, 770611, 39845888, 'en-zh-ecdict.bin', 1796500000000),
('dict_ja_zh_builtin', 'ja-zh', 'JMdict 日汉内置词典', 1, 205400, 18420112, 'ja-zh-jmdict.bin', 1796500000000),
('dict_zh_en_custom',  'zh-en', 'CC-CEDICT 汉英词典',  0, 121850,  9651200, 'zh-en-cedict.bin', 1796600000000);

-- 10. 字体与背景图元数据（fonts / note_backgrounds）
INSERT IGNORE INTO fonts (file_name, display_name, byte_size, added_at) VALUES
('NotoSerifSC-Regular.otf', '思源宋体 Regular', 24612800, 1796500000000),
('LXGWWenKai-Regular.ttf',  '霞鹜文楷 Regular', 16420352, 1796501000000);

INSERT IGNORE INTO note_backgrounds (file_name, path, byte_size, added_at) VALUES
('rice_paper.png',   'note_backgrounds/rice_paper.png',   482190, 1796500000000),
('warm_linen.jpg',   'note_backgrounds/warm_linen.jpg',   356410, 1796501000000);
