package com.enfold.studio

import android.content.Context
import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.withWriteTransaction
import androidx.room3.migration.Migration
import androidx.sqlite.execSQL
import androidx.room3.Transaction
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.enfold.studio.shared.SearchText
import kotlinx.coroutines.Dispatchers

@Entity(indices = [Index("asset"), Index("trashed", "created")])
data class Capture(
    @PrimaryKey val id: String,
    val kind: String, val source: String, val created: Long,
    val title: String, val note: String, val text: String?, val name: String?,
    val mime: String?, val asset: String?, val trashed: Boolean = false,
    val ocrText: String? = null, val ocrCorrection: String? = null,
    @ColumnInfo(defaultValue = "'idle'") val ocrState: String = "idle",
    val ocrTicket: String? = null,
    @ColumnInfo(defaultValue = "0") val ocrAttempts: Int = 0,
    @ColumnInfo(defaultValue = "0") val ocrPartial: Boolean = false,
) {
    fun isTextAttachment() = kind == "file" && mime == "text/plain" && name == "captured-text.txt"
    fun canRecognize() = kind == "image" || kind == "pdf"
    fun searchableOcr() = ocrCorrection ?: ocrText
    fun fields() = listOfNotNull(title, note, text, name, searchableOcr())
}

@Entity(primaryKeys = ["captureId", "gram"], indices = [Index("gram")],
    foreignKeys = [ForeignKey(entity = Capture::class, parentColumns = ["id"],
        childColumns = ["captureId"], onDelete = ForeignKey.CASCADE)])
data class SearchGram(val captureId: String, val gram: String)

interface Records : CaptureQueries {
    suspend fun <T> atomically(work: suspend () -> T): T
}

internal class RoomRecords(private val database: CaptureDatabase, private val dao: CaptureDao = database.records()) :
    Records, CaptureQueries by dao {
    override suspend fun <T> atomically(work: suspend () -> T): T = database.withWriteTransaction { work() }
}

interface CaptureQueries {
    suspend fun list(trashed: Boolean): List<Capture>
    suspend fun match(trashed: Boolean, gram: String): List<Capture>
    suspend fun textAttachments(trashed: Boolean): List<Capture> = list(trashed).filter { it.isTextAttachment() }
    suspend fun find(id: String): Capture? = list(false).firstOrNull { it.id == id }
        ?: list(true).firstOrNull { it.id == id }
    suspend fun nextOcr(): Capture? = list(false).lastOrNull { it.ocrState == "queued" }
    suspend fun queueUnprocessedOcr(ticket: String): Int {
        val pending = list(false).filter { it.canRecognize() && it.ocrState == "idle" }
        pending.forEach { updateOcr(it.copy(ocrState = "queued", ocrTicket = ticket, ocrAttempts = 0)) }
        return pending.size
    }
    suspend fun updateOcr(row: Capture)
    suspend fun count(): Long
    suspend fun pageAfter(id: String): List<Capture>
    suspend fun assetHashes(): List<String>
    suspend fun exists(id: String): Boolean
    suspend fun insert(rows: List<Capture>)
    suspend fun edit(id: String, title: String, note: String)
    suspend fun trash(id: String, trashed: Boolean)
    suspend fun delete(id: String)
}

@Dao
abstract class CaptureDao : CaptureQueries {
    @Query("SELECT * FROM Capture WHERE trashed = :trashed ORDER BY created DESC, id DESC")
    abstract override suspend fun list(trashed: Boolean): List<Capture>

    @Query("SELECT Capture.* FROM Capture JOIN SearchGram ON id = captureId WHERE trashed = :trashed AND gram = :gram ORDER BY created DESC, id DESC")
    abstract override suspend fun match(trashed: Boolean, gram: String): List<Capture>

    @Query("SELECT * FROM Capture WHERE trashed = :trashed AND kind = 'file' AND mime = 'text/plain' AND name = 'captured-text.txt'")
    abstract override suspend fun textAttachments(trashed: Boolean): List<Capture>

    @Query("SELECT COUNT(*) FROM Capture")
    abstract override suspend fun count(): Long

    @Query("SELECT * FROM Capture WHERE id > :id ORDER BY id LIMIT 32")
    abstract override suspend fun pageAfter(id: String): List<Capture>

    @Query("SELECT DISTINCT asset FROM Capture WHERE asset IS NOT NULL")
    abstract override suspend fun assetHashes(): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM Capture WHERE id = :id)")
    abstract override suspend fun exists(id: String): Boolean

    @Insert protected abstract suspend fun insertRows(rows: List<Capture>)
    @Insert protected abstract suspend fun insertGrams(rows: List<SearchGram>)
    @Query("DELETE FROM SearchGram WHERE captureId = :id")
    protected abstract suspend fun removeGrams(id: String)
    @Query("UPDATE Capture SET title = :title, note = :note WHERE id = :id")
    protected abstract suspend fun updateText(id: String, title: String, note: String)
    @Query("SELECT * FROM Capture WHERE id = :id")
    abstract override suspend fun find(id: String): Capture?

    @Query("SELECT * FROM Capture WHERE ocrState = 'queued' AND trashed = 0 ORDER BY created, id LIMIT 1")
    abstract override suspend fun nextOcr(): Capture?

    @Query("UPDATE Capture SET ocrState = 'queued', ocrTicket = :ticket, ocrAttempts = 0 WHERE trashed = 0 AND ocrState = 'idle' AND kind IN ('image', 'pdf')")
    abstract override suspend fun queueUnprocessedOcr(ticket: String): Int

    @Query("UPDATE Capture SET ocrText = :text, ocrCorrection = :correction, ocrState = :state, ocrTicket = :ticket, ocrAttempts = :attempts, ocrPartial = :partial WHERE id = :id")
    protected abstract suspend fun writeOcr(id: String, text: String?, correction: String?, state: String, ticket: String?,
        attempts: Int, partial: Boolean)

    @Transaction
    override suspend fun updateOcr(row: Capture) {
        val previous = find(row.id)
        writeOcr(row.id, row.ocrText, row.ocrCorrection, row.ocrState, row.ocrTicket,
            row.ocrAttempts, row.ocrPartial)
        if (previous?.searchableOcr() != row.searchableOcr()) {
            removeGrams(row.id)
            insertGrams(row.grams())
        }
    }

    @Transaction
    override suspend fun insert(rows: List<Capture>) {
        insertRows(rows)
        rows.forEach { insertGrams(it.grams()) }
    }

    @Transaction
    override suspend fun edit(id: String, title: String, note: String) {
        updateText(id, title, note)
        val row = requireNotNull(find(id))
        removeGrams(id)
        insertGrams(row.grams())
    }

    @Query("UPDATE Capture SET trashed = :trashed WHERE id = :id")
    abstract override suspend fun trash(id: String, trashed: Boolean)

    @Query("DELETE FROM Capture WHERE id = :id AND trashed = 1")
    abstract override suspend fun delete(id: String)
}

internal fun Capture.grams() =
    fields().flatMap(SearchText::grams).distinct().map { SearchGram(id, it) }

internal val MIGRATION_1_2 = Migration(1, 2) { connection ->
    connection.execSQL("ALTER TABLE Capture ADD COLUMN ocrText TEXT")
    connection.execSQL("ALTER TABLE Capture ADD COLUMN ocrCorrection TEXT")
    connection.execSQL("ALTER TABLE Capture ADD COLUMN ocrState TEXT NOT NULL DEFAULT 'idle'")
    connection.execSQL("ALTER TABLE Capture ADD COLUMN ocrTicket TEXT")
}

internal val MIGRATION_2_3 = Migration(2, 3) { connection ->
    connection.execSQL("ALTER TABLE Capture ADD COLUMN ocrAttempts INTEGER NOT NULL DEFAULT 0")
    connection.execSQL("ALTER TABLE Capture ADD COLUMN ocrPartial INTEGER NOT NULL DEFAULT 0")
}

@Database(entities = [Capture::class, SearchGram::class], version = 3, exportSchema = true)
abstract class CaptureDatabase : RoomDatabase() {
    abstract fun records(): CaptureDao

    companion object {
        fun open(context: Context): CaptureDatabase =
            Room.databaseBuilder<CaptureDatabase>(context, context.getDatabasePath("enfold.db").absolutePath)
                .setDriver(BundledSQLiteDriver())
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }
}
