package com.yuzlyn.docbox.desktop.db

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SqlStatementsTest {

    @Test
    fun splitsBasicStatementsAndSkipsComments() {
        val sql =
            """
                -- 建表
                CREATE TABLE a (id INT PRIMARY KEY); -- 行尾注释
                # 井号注释
                /* 块注释；里面的分号也不算 */
                INSERT INTO a (id) VALUES (1);
            """
                .trimIndent()

        val statements = sqlStatements(sql)
        assertEquals(2, statements.size)
        assertEquals("CREATE TABLE a (id INT PRIMARY KEY)", statements[0])
        assertEquals("INSERT INTO a (id) VALUES (1)", statements[1])
    }

    @Test
    fun keepsSemicolonAndCommentMarkersInsideQuotes() {
        val sql =
            """
                INSERT INTO notes (id, content) VALUES ('n1', 'a;b -- not comment');
                INSERT INTO notes (id, content) VALUES ("n2", 'it''s; ok');
                INSERT INTO notes (id, content) VALUES ('n3', 'line\'quoted;');
            """
                .trimIndent()

        val statements = sqlStatements(sql)
        assertEquals(3, statements.size)
        assertEquals(
            "INSERT INTO notes (id, content) VALUES ('n1', 'a;b -- not comment')",
            statements[0],
        )
        assertEquals(
            """INSERT INTO notes (id, content) VALUES ("n2", 'it''s; ok')""",
            statements[1],
        )
        assertEquals(
            "INSERT INTO notes (id, content) VALUES ('n3', 'line\\'quoted;')",
            statements[2],
        )
    }

    @Test
    fun handlesDelimiterBlocksForProceduresAndTriggers() {
        val sql =
            """
                CREATE OR REPLACE VIEW v_notes AS SELECT id, title FROM notes;
                DELIMITER $$
                CREATE PROCEDURE sp_demo()
                BEGIN
                  SELECT 1;
                  SELECT 2;
                END$$
                DELIMITER ;
                CREATE TRIGGER trg_demo AFTER DELETE ON notes FOR EACH ROW
                BEGIN
                  DELETE FROM note_drafts WHERE note_id = OLD.id;
                END;
            """
                .trimIndent()

        val statements = sqlStatements(sql)
        assertEquals(3, statements.size)
        assertEquals("CREATE OR REPLACE VIEW v_notes AS SELECT id, title FROM notes", statements[0])
        assertEquals(
            "CREATE PROCEDURE sp_demo()\nBEGIN\n  SELECT 1;\n  SELECT 2;\nEND",
            statements[1],
        )
        assertEquals(
            "CREATE TRIGGER trg_demo AFTER DELETE ON notes FOR EACH ROW\nBEGIN\n  DELETE FROM note_drafts WHERE note_id = OLD.id;\nEND",
            statements[2],
        )
    }

    @Test
    fun handlesBeginEndWithoutDelimiterDirective() {
        val sql =
            """
                CREATE TRIGGER trg_sync AFTER INSERT ON notes FOR EACH ROW
                BEGIN
                  IF NEW.title = '' THEN
                    SET NEW.title = '未命名';
                  END IF;
                END;
                SELECT 1;
            """
                .trimIndent()

        val statements = sqlStatements(sql)
        assertEquals(2, statements.size)
        assertEquals(true, statements[0].startsWith("CREATE TRIGGER trg_sync"))
        assertEquals(true, statements[0].endsWith("END"))
        assertEquals("SELECT 1", statements[1])
    }

    @Test
    fun handlesCaseInsideProcedureBody() {
        val sql =
            """
                CREATE PROCEDURE sp_case(IN k CHAR(1))
                BEGIN
                  CASE k
                    WHEN 'r' THEN SELECT 'read';
                    ELSE SELECT 'other';
                  END CASE;
                END;
                SELECT 2;
            """
                .trimIndent()

        val statements = sqlStatements(sql)
        assertEquals(2, statements.size)
        assertEquals(true, statements[0].contains("END CASE;"))
        assertEquals("SELECT 2", statements[1])
    }

    @Test
    fun parsesActualSchemaSqlWithAuditTableAndVersion2() {
        val sql =
            javaClass.classLoader
                .getResourceAsStream("db/schema.sql")
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() } ?: error("classpath 中缺少 db/schema.sql")

        val statements = sqlStatements(sql)
        assertTrue(statements.any { it.contains("CREATE TABLE IF NOT EXISTS db_audit_log") })
        assertTrue(
            statements.any {
                it.contains("INSERT IGNORE INTO schema_version") && it.contains("(2,")
            }
        )
    }

    @Test
    fun parsesActualAdvancedSqlWithoutSplittingRoutineBodies() {
        val file = File("scripts/sql/advanced.sql")
        assertTrue("缺少 scripts/sql/advanced.sql", file.exists())

        val statements = sqlStatements(file.readText(Charsets.UTF_8))
        assertTrue(statements.none { it.startsWith("DELIMITER", ignoreCase = true) })

        val expectedObjects =
            listOf(
                "CREATE PROCEDURE _docbox_add_check",
                "CREATE PROCEDURE _docbox_add_index",
                "CREATE PROCEDURE _docbox_drop_index",
                "CREATE OR REPLACE VIEW v_book_shelf",
                "CREATE OR REPLACE VIEW v_note_draft_overview",
                "CREATE OR REPLACE VIEW v_stats_daily_summary",
                "CREATE OR REPLACE VIEW v_notebook_tag_stats",
                "CREATE TRIGGER trg_book_folders_after_delete",
                "CREATE TRIGGER trg_reading_progress_before_insert",
                "CREATE TRIGGER trg_reading_progress_before_update",
                "CREATE TRIGGER trg_notes_before_update",
                "CREATE PROCEDURE sp_record_stat",
                "CREATE PROCEDURE sp_search_notes",
                "CREATE PROCEDURE sp_delete_note_with_audit",
                "CREATE FUNCTION fn_note_tag_count",
            )
        expectedObjects.forEach { marker ->
            assertTrue("未找到完整语句：$marker", statements.any { it.contains(marker) })
        }

        val routineStatements =
            statements.filter {
                it.startsWith("CREATE PROCEDURE") ||
                    it.startsWith("CREATE TRIGGER") ||
                    it.startsWith("CREATE FUNCTION")
            }
        assertEquals(11, routineStatements.size)
        routineStatements.forEach { stmt ->
            assertTrue("存储程序/触发器被提前截断：$stmt", stmt.endsWith("END"))
        }
    }
}
