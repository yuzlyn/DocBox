-- DocBox 桌面版后端 · MySQL 8.0 结构
-- 与手机版的 Room 表（mdeditor_notes / mdeditor_note_drafts）以及
-- SharedPreferences / DataStore 里的数据一一对应，字段语义保持不变。

CREATE TABLE IF NOT EXISTS schema_version (
    version    INT  NOT NULL PRIMARY KEY,
    applied_at BIGINT NOT NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

INSERT IGNORE INTO schema_version (version, applied_at) VALUES (1, UNIX_TIMESTAMP() * 1000);

-- 笔记元数据（对应 Room: mdeditor_notes）
-- id 在手机版是 SAF document uri，桌面版是相对笔记根目录的路径。
CREATE TABLE IF NOT EXISTS notes (
    id                VARCHAR(191)  NOT NULL,
    title             VARCHAR(512)  NOT NULL,
    uri_string        VARCHAR(1024) NOT NULL,
    content           LONGTEXT      NOT NULL,
    notebook_tag      VARCHAR(255)  NOT NULL,
    last_modified     BIGINT        NOT NULL,
    created_at        BIGINT        NOT NULL,
    vertical_layout   TINYINT       NULL,
    writing_guide     VARCHAR(32)   NULL,
    background_preset VARCHAR(32)   NULL,
    background_ink    VARCHAR(32)   NULL,
    note_font         VARCHAR(255)  NULL,
    source_format     VARCHAR(32)   NOT NULL DEFAULT '',
    source_uri        VARCHAR(2048) NOT NULL DEFAULT '',
    PRIMARY KEY (id),
    KEY idx_notes_last_modified (last_modified),
    KEY idx_notes_created_at (created_at),
    KEY idx_notes_tag (notebook_tag)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 未落盘草稿（对应 Room: mdeditor_note_drafts）
CREATE TABLE IF NOT EXISTS note_drafts (
    note_id    VARCHAR(191) NOT NULL,
    title      VARCHAR(512) NOT NULL,
    content    LONGTEXT     NOT NULL,
    updated_at BIGINT       NOT NULL,
    PRIMARY KEY (note_id),
    KEY idx_drafts_updated_at (updated_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 应用设置（对应 DataStore: app_settings，单行）
CREATE TABLE IF NOT EXISTS app_settings (
    id                      TINYINT      NOT NULL DEFAULT 1,
    language                VARCHAR(16)  NOT NULL DEFAULT 'system',
    theme_mode              VARCHAR(32)  NOT NULL DEFAULT 'CUSTOM_SEED',
    seed_color              VARCHAR(32)  NOT NULL DEFAULT 'LOTUS',
    launcher_glyph          VARCHAR(32)  NOT NULL DEFAULT 'xia',
    dark_mode               VARCHAR(32)  NOT NULL DEFAULT 'FOLLOW_SYSTEM',
    note_layout             VARCHAR(32)  NOT NULL DEFAULT 'MASONRY',
    note_sort               VARCHAR(32)  NOT NULL DEFAULT 'CUSTOM',
    card_shape              VARCHAR(32)  NOT NULL DEFAULT 'DEFAULT',
    note_font               VARCHAR(255) NOT NULL DEFAULT 'system',
    reader_font             VARCHAR(255) NOT NULL DEFAULT 'system',
    note_background         VARCHAR(1024) NOT NULL DEFAULT '',
    note_background_preset  VARCHAR(32)  NOT NULL DEFAULT 'default',
    note_background_ink     VARCHAR(32)  NOT NULL DEFAULT 'auto',
    vertical_layout         TINYINT(1)   NOT NULL DEFAULT 0,
    show_line_numbers       TINYINT(1)   NOT NULL DEFAULT 1,
    caret_shape             VARCHAR(16)  NOT NULL DEFAULT 'BAR',
    caret_blink             TINYINT(1)   NOT NULL DEFAULT 1,
    caret_duration          INT          NOT NULL DEFAULT 90,
    writing_guide           VARCHAR(32)  NOT NULL DEFAULT 'none',
    reader_theme            VARCHAR(32)  NOT NULL DEFAULT 'default',
    reader_vertical         TINYINT(1)   NOT NULL DEFAULT 0,
    reader_text_scale       INT          NOT NULL DEFAULT 100,
    reader_mode             VARCHAR(32)  NOT NULL DEFAULT 'paged',
    reader_line_height      INT          NOT NULL DEFAULT 17,
    pdf_mode                VARCHAR(16) NOT NULL DEFAULT 'paged',
    pdf_margin              INT NOT NULL DEFAULT 20,
    pdf_right_to_left       TINYINT(1) NOT NULL DEFAULT 0,
    cover_style             VARCHAR(16) NOT NULL DEFAULT 'fit',
    reader_margin           INT          NOT NULL DEFAULT 20,
    reader_corner_quotes    TINYINT(1)   NOT NULL DEFAULT 1,
    home_target             VARCHAR(32)  NOT NULL DEFAULT 'notes',
    stats_enabled           TINYINT(1)   NOT NULL DEFAULT 1,
    stats_track_reading     TINYINT(1)   NOT NULL DEFAULT 1,
    stats_track_documents   TINYINT(1)   NOT NULL DEFAULT 1,
    stats_show_heatmap      TINYINT(1)   NOT NULL DEFAULT 1,
    stats_show_ranking      TINYINT(1)   NOT NULL DEFAULT 1,
    card_enabled            TINYINT(1)   NOT NULL DEFAULT 1,
    card_position           VARCHAR(32)  NOT NULL DEFAULT 'after',
    card_show_avatar        TINYINT(1)   NOT NULL DEFAULT 1,
    card_show_nickname      TINYINT(1)   NOT NULL DEFAULT 1,
    card_show_email         TINYINT(1)   NOT NULL DEFAULT 1,
    card_show_github        TINYINT(1)   NOT NULL DEFAULT 1,
    PRIMARY KEY (id),
    CONSTRAINT chk_app_settings_single_row CHECK (id = 1)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

INSERT IGNORE INTO app_settings (id) VALUES (1);

-- 个人名片（对应 DataStore: profile，单行）
CREATE TABLE IF NOT EXISTS profile (
    id          TINYINT      NOT NULL DEFAULT 1,
    nickname    VARCHAR(255) NOT NULL DEFAULT '',
    email       VARCHAR(255) NOT NULL DEFAULT '',
    github      VARCHAR(255) NOT NULL DEFAULT '',
    avatar_path VARCHAR(1024) NOT NULL DEFAULT '',
    PRIMARY KEY (id),
    CONSTRAINT chk_profile_single_row CHECK (id = 1)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

INSERT IGNORE INTO profile (id) VALUES (1);

-- 书库来源目录（对应 SharedPreferences: book_library/folders）
CREATE TABLE IF NOT EXISTS book_folders (
    id           VARCHAR(64)   NOT NULL,
    path         VARCHAR(2048) NOT NULL,
    name         VARCHAR(255)  NOT NULL,
    added_at     BIGINT        NOT NULL,
    last_scan_at BIGINT        NOT NULL,
    PRIMARY KEY (id),
    KEY idx_book_folders_path (path(191))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 书架元数据（对应 SharedPreferences: book_library/books）
CREATE TABLE IF NOT EXISTS books (
    id             VARCHAR(64)   NOT NULL,
    file_name      VARCHAR(512)  NOT NULL,
    display_name   VARCHAR(512)  NOT NULL,
    added_at       BIGINT        NOT NULL,
    last_opened_at BIGINT        NOT NULL,
    folder_id      VARCHAR(64)   NULL,
    PRIMARY KEY (id),
    KEY idx_books_folder (folder_id),
    KEY idx_books_last_opened (last_opened_at),
    CONSTRAINT fk_books_folder FOREIGN KEY (folder_id) REFERENCES book_folders (id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 用户从书架删掉、不希望被文件夹扫描重新收进来的书（对应 book_library/ignored）
CREATE TABLE IF NOT EXISTS book_ignored (
    file_name VARCHAR(512) NOT NULL,
    PRIMARY KEY (file_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 阅读进度（对应 SharedPreferences: reading_progress）
-- book_key = sha1("title|author|chapterCount") 前 20 位，与手机版一致。
CREATE TABLE IF NOT EXISTS reading_progress (
    book_key   VARCHAR(64)   NOT NULL,
    chapter    INT           NOT NULL,
    anchor     VARCHAR(512)  NOT NULL DEFAULT '',
    fraction   DOUBLE        NOT NULL DEFAULT 0,
    updated_at BIGINT        NOT NULL,
    PRIMARY KEY (book_key),
    KEY idx_progress_updated (updated_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 阅读 / 编辑统计（对应文件 reading_stats.log 的「一天一格」）
CREATE TABLE IF NOT EXISTS stats_rows (
    day        DATE          NOT NULL,
    kind       CHAR(1)       NOT NULL,
    object_key VARCHAR(255)  NOT NULL,
    name       VARCHAR(512)  NOT NULL,
    value      BIGINT        NOT NULL,
    PRIMARY KEY (day, kind, object_key),
    KEY idx_stats_kind (kind)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 词典包元数据；词条本体仍在 DXDC01 文件里（与手机版格式一致，38MB 级词库不入库）
CREATE TABLE IF NOT EXISTS dictionary_packs (
    id          VARCHAR(64)  NOT NULL,
    kind        VARCHAR(16)  NOT NULL,
    name        VARCHAR(255) NOT NULL,
    builtin     TINYINT(1)   NOT NULL DEFAULT 0,
    entry_count INT          NOT NULL DEFAULT 0,
    byte_size   BIGINT       NOT NULL DEFAULT 0,
    file_name   VARCHAR(255) NOT NULL,
    created_at  BIGINT       NOT NULL,
    PRIMARY KEY (id),
    KEY idx_dictionary_kind (kind)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 导入字体（对应 filesDir/fonts 目录）
CREATE TABLE IF NOT EXISTS fonts (
    file_name    VARCHAR(255) NOT NULL,
    display_name VARCHAR(255) NOT NULL,
    byte_size    BIGINT       NOT NULL,
    added_at     BIGINT       NOT NULL,
    PRIMARY KEY (file_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 笔记背景图（对应 filesDir/note_backgrounds 目录）
CREATE TABLE IF NOT EXISTS note_backgrounds (
    file_name VARCHAR(255)  NOT NULL,
    path      VARCHAR(1024) NOT NULL,
    byte_size BIGINT        NOT NULL,
    added_at  BIGINT        NOT NULL,
    PRIMARY KEY (file_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- v2：新增 db_audit_log（由触发器 / 存储过程写入的关键变更审计表）
CREATE TABLE IF NOT EXISTS db_audit_log (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    table_name  VARCHAR(64)   NOT NULL,
    action_type VARCHAR(16)   NOT NULL,
    record_key  VARCHAR(255)  NOT NULL,
    detail      VARCHAR(1024) NOT NULL DEFAULT '',
    created_at  BIGINT        NOT NULL,
    PRIMARY KEY (id),
    KEY idx_audit_table_time (table_name, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

INSERT IGNORE INTO schema_version (version, applied_at) VALUES (2, UNIX_TIMESTAMP() * 1000);
