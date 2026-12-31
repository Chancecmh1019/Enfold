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
        val file = folder.newFile("enfold.db")
        BundledSQLiteDriver().open(file.path).use { connection ->
            connection.execSQL("PRAGMA foreign_keys = ON")
            installSchema(connection, 1)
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

    @Test fun migrationFromVersionTwoKeepsOcrAndInitializesRecoveryFields() = runBlocking {
        val file = folder.newFile("enfold-v2.db")
        BundledSQLiteDriver().open(file.path).use { connection ->
            installSchema(connection, 2)
            connection.execSQL("PRAGMA user_version = 2")
            connection.execSQL("INSERT INTO Capture(id,kind,source,created,title,note,trashed,ocrText,ocrCorrection,ocrState,ocrTicket) VALUES ('pdf','pdf','file',1,'PDF','',0,'machine','corrected','queued','prior-ticket')")
            connection.execSQL("BEGIN")
            MIGRATION_2_3.migrate(connection)
            connection.execSQL("PRAGMA user_version = 3")
            connection.execSQL("COMMIT")
        }
        BundledSQLiteDriver().open(file.path).use { connection ->
            connection.prepare("SELECT ocrText, ocrCorrection, ocrState, ocrTicket, ocrAttempts, ocrPartial FROM Capture WHERE id='pdf'").use {
                assertTrue(it.step())
                assertEquals("machine", it.getText(0))
                assertEquals("corrected", it.getText(1))
                assertEquals("queued", it.getText(2))
                assertEquals("prior-ticket", it.getText(3))
                assertEquals(0L, it.getLong(4))
                assertEquals(0L, it.getLong(5))
            }
        }
    }

    @Test fun migrationFromVersionThreeKeepsCapturesAndCascadesOnlyMembership() = runBlocking {
        val file = folder.newFile("enfold-v3.db")
        BundledSQLiteDriver().open(file.path).use { connection ->
            connection.execSQL("PRAGMA foreign_keys = ON")
            installSchema(connection, 3)
            connection.execSQL("PRAGMA user_version = 3")
            connection.execSQL("INSERT INTO Capture(id,kind,source,created,title,note,text,trashed) VALUES ('note','text','entry',1,'Original','','text',0)")
            connection.execSQL("INSERT INTO SearchGram(captureId,gram) VALUES ('note','or')")
            connection.execSQL("BEGIN")
            MIGRATION_3_4.migrate(connection)
            connection.execSQL("PRAGMA user_version = 4")
            connection.execSQL("COMMIT")

            connection.execSQL("INSERT INTO ManualCollection(id,name) VALUES ('folder','Research')")
            connection.execSQL("INSERT INTO CollectionItem(collectionId,captureId) VALUES ('folder','note')")
            connection.execSQL("DELETE FROM ManualCollection WHERE id = 'folder'")
            connection.prepare("SELECT count(*) FROM CollectionItem").use {
                assertTrue(it.step())
                assertEquals(0L, it.getLong(0))
            }
            connection.prepare("SELECT title FROM Capture JOIN SearchGram ON Capture.id = SearchGram.captureId WHERE id='note'").use {
                assertTrue(it.step())
                assertEquals("Original", it.getText(0))
            }
            connection.execSQL("INSERT INTO ManualCollection(id,name) VALUES ('folder','Research')")
            connection.execSQL("INSERT INTO CollectionItem(collectionId,captureId) VALUES ('folder','note')")
            connection.execSQL("DELETE FROM Capture WHERE id = 'note'")
            connection.prepare("SELECT count(*) FROM CollectionItem").use {
                assertTrue(it.step())
                assertEquals(0L, it.getLong(0))
            }
        }
    }

    @Test fun upgradeKeepsOcrAndDefaultsWithoutFabricatingReviews() = runBlocking {
        BundledSQLiteDriver().open(":memory:").use { db ->
            installSchema(db, 4)
            db.execSQL("INSERT INTO Capture(id,kind,source,created,title,note,trashed,ocrText) VALUES ('old','image','photo',1,'T','N',0,'raw')")
            MIGRATION_4_5.migrate(db)
            db.prepare("SELECT ocrText, review, excluded FROM Capture").use {
                assertTrue(it.step())
                assertEquals("raw", it.getText(0))
                assertEquals("{}", it.getText(1))
                assertEquals(0L, it.getLong(2))
            }
        }
    }

    @Test fun migrateFiveToSixKeepsWholeHistoryPrivacyAndOriginals() = runBlocking {
        BundledSQLiteDriver().open(":memory:").use { db ->
            db.execSQL("PRAGMA foreign_keys = ON")
            installSchema(db, 5)
            val versions = org.json.JSONArray()
            val audit = org.json.JSONArray()
            repeat(40) { n ->
                versions.put(JSONObject().put("text", "Previous OCR $n").put("manual", n % 2 == 0)
                    .put("time", "2026-12-31T09:00:00Z"))
                audit.put(JSONObject().put("decision", "confirmed").put("run", n))
            }
            val metadata = JSONObject().put("zone", "private").put("versions", versions).put("audit", audit)
            db.prepare("INSERT INTO Capture(id,kind,source,created,title,note,asset,trashed,ocrText,ocrCorrection,review,excluded) VALUES ('saved','image','photo',1,'T','N','original',0,'raw','edited',?,1)").use {
                it.bindText(1, metadata.toString())
                it.step()
            }
            MIGRATION_5_6.migrate(db)
            db.prepare("SELECT review, excluded, asset, ocrText, ocrCorrection FROM Capture").use {
                assertTrue(it.step())
                assertEquals("""{"zone":"private"}""", it.getText(0))
                assertEquals(1L, it.getLong(1))
                assertEquals("original", it.getText(2))
                assertEquals("raw", it.getText(3))
                assertEquals("edited", it.getText(4))
            }
            db.prepare("SELECT text FROM OcrVersion ORDER BY position").use {
                val rows = buildList { while (it.step()) add(it.getText(0)) }
                assertEquals((0..39).map { n -> "Previous OCR $n" }, rows)
            }
            db.prepare("SELECT payload FROM ReviewAudit ORDER BY position").use {
                val rows = buildList { while (it.step()) add(JSONObject(it.getText(0)).getInt("run")) }
                assertEquals((0..39).toList(), rows)
            }
            db.execSQL("DELETE FROM Capture WHERE id = 'saved'")
            db.prepare("SELECT (SELECT count(*) FROM OcrVersion), (SELECT count(*) FROM ReviewAudit)").use {
                assertTrue(it.step())
                assertEquals(0L, it.getLong(0))
                assertEquals(0L, it.getLong(1))
            }
        }
    }

    private fun installSchema(connection: androidx.sqlite.SQLiteConnection, version: Int) {
        val schema = File(System.getProperty("enfold.schemas"), "com.enfold.studio.CaptureDatabase/$version.json")
        val entities = JSONObject(schema.readText()).getJSONObject("database").getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            connection.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) {
                connection.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
    }
    @Test fun migration6To7PreservesExistingCaptures() = runBlocking {
        BundledSQLiteDriver().open(":memory:").use { db ->
            installSchema(db, 6)
            db.execSQL("INSERT INTO Capture(id,kind,source,created,title,note,asset,trashed) VALUES ('saved','image','photo',1,'T','N','original',0)")
            MIGRATION_6_7.migrate(db)
            db.prepare("SELECT note, asset, voiceAsset FROM Capture WHERE id = 'saved'").use {
                assertTrue(it.step())
                assertEquals("N", it.getText(0))
                assertEquals("original", it.getText(1))
                assertTrue(it.isNull(2))
            }
        }
    }

}
