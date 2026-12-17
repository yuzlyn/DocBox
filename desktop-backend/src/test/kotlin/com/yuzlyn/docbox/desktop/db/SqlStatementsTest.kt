package com.yuzlyn.docbox.desktop.db

import org.junit.Assert.assertEquals
import org.junit.Test

class SqlStatementsTest {

    @Test
    fun splitsBasicStatementsAndSkipsComments() {
        val sql = """
            -- 建表
            CREATE TABLE a (id INT PRIMARY KEY); -- 行尾注释
            # 井号注释
            /* 块注释；里面的分号也不算 */
            INSERT INTO a (id) VALUES (1);
        """.trimIndent()

        val statements = sqlStatements(sql)
        assertEquals(2, statements.size)
        assertEquals("CREATE TABLE a (id INT PRIMARY KEY)", statements[0])
        assertEquals("INSERT INTO a (id) VALUES (1)", statements[1])
    }

    @Test
    fun keepsSemicolonAndCommentMarkersInsideQuotes() {
        val sql = """
            INSERT INTO notes (id, content) VALUES ('n1', 'a;b -- not comment');
            INSERT INTO notes (id, content) VALUES ("n2", 'it''s; ok');
            INSERT INTO notes (id, content) VALUES ('n3', 'line\'quoted;');
        """.trimIndent()

        val statements = sqlStatements(sql)
        assertEquals(3, statements.size)
        assertEquals("INSERT INTO notes (id, content) VALUES ('n1', 'a;b -- not comment')", statements[0])
        assertEquals("""INSERT INTO notes (id, content) VALUES ("n2", 'it''s; ok')""", statements[1])
        assertEquals("INSERT INTO notes (id, content) VALUES ('n3', 'line\\'quoted;')", statements[2])
    }

    @Test
    fun handlesDelimiterBlocksForProceduresAndTriggers() {
        val sql = """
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
        """.trimIndent()

        val statements = sqlStatements(sql)
        assertEquals(3, statements.size)
        assertEquals("CREATE OR REPLACE VIEW v_notes AS SELECT id, title FROM notes", statements[0])
        assertEquals(
            "CREATE PROCEDURE sp_demo()\nBEGIN\n  SELECT 1;\n  SELECT 2;\nEND",
            statements[1]
        )
        assertEquals(
            "CREATE TRIGGER trg_demo AFTER DELETE ON notes FOR EACH ROW\nBEGIN\n  DELETE FROM note_drafts WHERE note_id = OLD.id;\nEND",
            statements[2]
        )
    }

    @Test
    fun handlesBeginEndWithoutDelimiterDirective() {
        val sql = """
            CREATE TRIGGER trg_sync AFTER INSERT ON notes FOR EACH ROW
            BEGIN
              IF NEW.title = '' THEN
                SET NEW.title = '未命名';
              END IF;
            END;
            SELECT 1;
        """.trimIndent()

        val statements = sqlStatements(sql)
        assertEquals(2, statements.size)
        assertEquals(true, statements[0].startsWith("CREATE TRIGGER trg_sync"))
        assertEquals(true, statements[0].endsWith("END"))
        assertEquals("SELECT 1", statements[1])
    }

    @Test
    fun handlesCaseInsideProcedureBody() {
        val sql = """
            CREATE PROCEDURE sp_case(IN k CHAR(1))
            BEGIN
              CASE k
                WHEN 'r' THEN SELECT 'read';
                ELSE SELECT 'other';
              END CASE;
            END;
            SELECT 2;
        """.trimIndent()

        val statements = sqlStatements(sql)
        assertEquals(2, statements.size)
        assertEquals(true, statements[0].contains("END CASE;"))
        assertEquals("SELECT 2", statements[1])
    }
}
