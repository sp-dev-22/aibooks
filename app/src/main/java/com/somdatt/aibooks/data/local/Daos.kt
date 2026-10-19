package com.somdatt.aibooks.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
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

    @Query("DELETE FROM chapters WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)
}

@Dao
interface ChatDao {
    @Insert
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("SELECT * FROM chat_messages WHERE bookId = :bookId ORDER BY createdAt ASC")
    fun observeByBook(bookId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE bookId = :bookId ORDER BY createdAt ASC")
    suspend fun byBook(bookId: Long): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE bookId = :bookId AND role = 'assistant' ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastAssistant(bookId: Long): ChatMessageEntity?

    @Query("UPDATE chat_messages SET text = :text WHERE id = :id")
    suspend fun updateText(id: Long, text: String)

    @Query("DELETE FROM chat_messages WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)
}
