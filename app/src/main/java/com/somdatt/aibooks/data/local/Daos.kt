package com.somdatt.aibooks.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Insert
    suspend fun insert(book: BookEntity): Long

    @Update
    suspend fun update(book: BookEntity)

    @Delete
    suspend fun delete(book: BookEntity)

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun byId(id: Long): BookEntity?

    @Query("SELECT * FROM books WHERE id = :id")
    fun observe(id: Long): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE source = :source ORDER BY updatedAt DESC")
    fun observeBySource(source: String): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE inLibrary = 1 ORDER BY updatedAt DESC")
    fun observeLibrary(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<BookEntity>>
}

@Dao
interface ChapterDao {
    @Insert
    suspend fun insert(chapter: ChapterEntity): Long

    @Update
    suspend fun update(chapter: ChapterEntity)

    @Delete
    suspend fun delete(chapter: ChapterEntity)

    @Query("SELECT * FROM chapters WHERE id = :id")
    suspend fun byId(id: Long): ChapterEntity?

    @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY position ASC")
    fun observeByBook(bookId: Long): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY position ASC")
    suspend fun byBook(bookId: Long): List<ChapterEntity>

    @Query("SELECT COUNT(*) FROM chapters WHERE bookId = :bookId")
    suspend fun countForBook(bookId: Long): Int

    /** Highest chapter position in a book, or null when it has no chapters. */
    @Query("SELECT MAX(position) FROM chapters WHERE bookId = :bookId")
    suspend fun maxPosition(bookId: Long): Int?

    /** Moves one chapter to a new position (used when renumbering). */
    @Query("UPDATE chapters SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("DELETE FROM chapters WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)
}

@Dao
interface ChatDao {
    @Insert
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("SELECT * FROM chat_messages WHERE bookId = :bookId ORDER BY createdAt ASC, id ASC")
    fun observeByBook(bookId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE bookId = :bookId ORDER BY createdAt ASC, id ASC")
    suspend fun byBook(bookId: Long): List<ChatMessageEntity>

    @Query(
        "SELECT * FROM chat_messages WHERE bookId = :bookId AND role = 'assistant' " +
            "ORDER BY createdAt DESC, id DESC LIMIT 1",
    )
    suspend fun lastAssistant(bookId: Long): ChatMessageEntity?

    @Query("UPDATE chat_messages SET text = :text, failed = 0 WHERE id = :id")
    suspend fun updateText(id: Long, text: String)

    @Query("UPDATE chat_messages SET saved = 1 WHERE id = :id")
    suspend fun markSaved(id: Long)

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM chat_messages WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)
}

@Dao
interface ChatDraftDao {
    @Query("SELECT text FROM chat_drafts WHERE bookId = :bookId")
    suspend fun draft(bookId: Long): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(draft: ChatDraftEntity)

    @Query("DELETE FROM chat_drafts WHERE bookId = :bookId")
    suspend fun clear(bookId: Long)
}

@Dao
interface PresetDao {
    @Insert
    suspend fun insert(preset: PresetEntity): Long

    @Update
    suspend fun update(preset: PresetEntity)

    @Delete
    suspend fun delete(preset: PresetEntity)

    @Query("SELECT * FROM presets ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<PresetEntity>>

    @Query("SELECT * FROM presets WHERE id = :id")
    suspend fun byId(id: Long): PresetEntity?
}
