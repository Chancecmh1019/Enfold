package com.enfold.studio

import android.content.Context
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
) {
    fun fields() = listOfNotNull(title, note, text, name)
}

@Entity(primaryKeys = ["captureId", "gram"], indices = [Index("gram")],
    foreignKeys = [ForeignKey(entity = Capture::class, parentColumns = ["id"],
        childColumns = ["captureId"], onDelete = ForeignKey.CASCADE)])
data class SearchGram(val captureId: String, val gram: String)

interface Records {
    suspend fun list(trashed: Boolean): List<Capture>
    suspend fun match(trashed: Boolean, gram: String): List<Capture>
    suspend fun all(): List<Capture>
    suspend fun insert(rows: List<Capture>)
    suspend fun edit(id: String, title: String, note: String)
    suspend fun trash(id: String, trashed: Boolean)
    suspend fun delete(id: String)
}

@Dao
abstract class CaptureDao : Records {
    @Query("SELECT * FROM Capture WHERE trashed = :trashed ORDER BY created DESC, id DESC")
    abstract override suspend fun list(trashed: Boolean): List<Capture>

    @Query("SELECT Capture.* FROM Capture JOIN SearchGram ON id = captureId WHERE trashed = :trashed AND gram = :gram ORDER BY created DESC, id DESC")
    abstract override suspend fun match(trashed: Boolean, gram: String): List<Capture>

    @Query("SELECT * FROM Capture ORDER BY created, id")
    abstract override suspend fun all(): List<Capture>

    @Insert protected abstract suspend fun insertRows(rows: List<Capture>)
    @Insert protected abstract suspend fun insertGrams(rows: List<SearchGram>)
    @Query("DELETE FROM SearchGram WHERE captureId = :id")
    protected abstract suspend fun removeGrams(id: String)
    @Query("UPDATE Capture SET title = :title, note = :note WHERE id = :id")
    protected abstract suspend fun updateText(id: String, title: String, note: String)
    @Query("SELECT * FROM Capture WHERE id = :id")
    protected abstract suspend fun find(id: String): Capture?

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

@Database(entities = [Capture::class, SearchGram::class], version = 1, exportSchema = false)
abstract class CaptureDatabase : RoomDatabase() {
    abstract fun records(): CaptureDao

    companion object {
        fun open(context: Context): CaptureDatabase =
            Room.databaseBuilder<CaptureDatabase>(context, context.getDatabasePath("enfold.db").absolutePath)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }
}
