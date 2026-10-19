package com.somdatt.aibooks.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookEntity::class,
        ChapterEntity::class,
        ChatMessageEntity::class,
        ChatDraftEntity::class,
        PresetEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun chapterDao(): ChapterDao
    abstract fun chatDao(): ChatDao
    abstract fun chatDraftDao(): ChatDraftDao
    abstract fun presetDao(): PresetDao

    companion object {

        /**
         * Adds the preset and draft tables, and gives every chat message the
         * "failed" / "saved" flags. chat_messages is rebuilt rather than
         * altered so the resulting table matches Room's expected schema
         * exactly, and the existing history is carried across.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chat_drafts` " +
                        "(`bookId` INTEGER NOT NULL, `text` TEXT NOT NULL, PRIMARY KEY(`bookId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `presets` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `apiKey` TEXT NOT NULL, " +
                        "`textModel` TEXT NOT NULL, `systemPrompt` TEXT NOT NULL, " +
                        "`contentLanguage` TEXT NOT NULL, `region` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chat_messages_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`bookId` INTEGER NOT NULL, `role` TEXT NOT NULL, " +
                        "`text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`failed` INTEGER NOT NULL, `saved` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "INSERT INTO `chat_messages_new` " +
                        "(`id`, `bookId`, `role`, `text`, `createdAt`, `failed`, `saved`) " +
                        "SELECT `id`, `bookId`, `role`, `text`, `createdAt`, 0, 0 " +
                        "FROM `chat_messages`",
                )
                db.execSQL("DROP TABLE `chat_messages`")
                db.execSQL("ALTER TABLE `chat_messages_new` RENAME TO `chat_messages`")
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "aibooks.db",
            )
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration()
                .build()
    }
}
