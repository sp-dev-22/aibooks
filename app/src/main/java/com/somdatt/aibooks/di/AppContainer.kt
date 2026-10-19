package com.somdatt.aibooks.di

import android.content.Context
import com.somdatt.aibooks.data.local.AppDatabase
import com.somdatt.aibooks.data.repo.BookRepository
import com.somdatt.aibooks.data.repo.PresetRepository
import com.somdatt.aibooks.data.repo.SettingsRepository

class AppContainer(context: Context) {
    val database: AppDatabase = AppDatabase.build(context)
    val settings: SettingsRepository = SettingsRepository(context)
    val books: BookRepository = BookRepository(database)
    val presets: PresetRepository = PresetRepository(database)
}
