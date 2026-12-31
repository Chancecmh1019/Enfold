package com.enfold.studio

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MigrationTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun migrationPreservesVersionOneCaptureAndIndex() = runBlocking {
        val schema = File(System.getProperty("enfold.schemas"), "com.enfold.studio.CaptureDatabase/1.json")
        val entities = JSONObject(schema.readText()).getJSONObject("database").getJSONArray("entities")
        val file = folder.newFile("enfold.db")
        BundledSQLiteDriver().open(file.path).use { connection ->
            connection.execSQL("PRAGMA foreign_keys = ON")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                connection.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.getJSONArray("indices")
                for (j in 0 until indices.length()) {
                    connection.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            connection.execSQL("PRAGMA user_version = 1")
            connection.execSQL("INSERT INTO Capture(id,kind,source,created,title,note,text,trashed) VALUES ('test','text','entry',1,'old','note','original',0)")
            connection.execSQL("INSERT INTO SearchGram(captureId, gram) VALUES ('test', 'ol')")
            connection.execSQL("BEGIN")
            MIGRATION_1_2.migrate(connection)
            connection.execSQL("PRAGMA user_version = 2")
            connection.execSQL("COMMIT")
        }
        BundledSQLiteDriver().open(file.path).use { connection ->
            connection.prepare("SELECT title, note, text, ocrText, ocrCorrection, ocrState, ocrTicket FROM Capture WHERE id='test'").use {
                assertTrue(it.step())
                assertEquals("old", it.getText(0))
                assertEquals("note", it.getText(1))
                assertEquals("original", it.getText(2))
                assertTrue(it.isNull(3))
                assertTrue(it.isNull(4))
                assertEquals("idle", it.getText(5))
                assertTrue(it.isNull(6))
            }
            connection.prepare("SELECT gram FROM SearchGram WHERE captureId='test'").use {
                assertTrue(it.step())
                assertEquals("ol", it.getText(0))
            }
        }
    }
}
