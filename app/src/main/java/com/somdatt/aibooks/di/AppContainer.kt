package com.somdatt.aibooks.di

import android.content.Context
import com.somdatt.aibooks.data.local.AppDatabase
import com.somdatt.aibooks.data.repo.BackupRepository
import com.somdatt.aibooks.data.repo.BookRepository
import com.somdatt.aibooks.data.repo.PresetRepository
import com.somdatt.aibooks.data.repo.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    val database: AppDatabase = AppDatabase.build(context)
    val settings: SettingsRepository = SettingsRepository(context)
    val books: BookRepository = BookRepository(database)
    val presets: PresetRepository = PresetRepository(database)
    val backup: BackupRepository = BackupRepository(database, settings, context.filesDir)

    /**
     * Lives as long as the process. Work started here — deleting a book from
     * a bottom sheet, for instance — is not cancelled when the sheet closes.
     */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
}
