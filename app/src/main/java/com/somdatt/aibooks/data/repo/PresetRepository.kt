package com.somdatt.aibooks.data.repo

import com.somdatt.aibooks.data.local.AppDatabase
import com.somdatt.aibooks.data.local.PresetEntity
import com.somdatt.aibooks.data.model.Preset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Named bundles of API key, model, system prompt, language and region.
 * A preset only stores those fields; applying it copies them into the
 * active settings.
 */
class PresetRepository(db: AppDatabase) {

    private val dao = db.presetDao()

    val presets: Flow<List<Preset>> = dao.observeAll().map { list -> list.map(PresetEntity::toModel) }

    suspend fun save(
        title: String,
        apiKey: String,
        textModel: String,
        systemPrompt: String,
        contentLanguage: String,
        region: String,
    ): Long = dao.insert(
        PresetEntity(
            title = title.ifBlank { "Preset" },
            apiKey = apiKey,
            textModel = textModel,
            systemPrompt = systemPrompt,
            contentLanguage = contentLanguage,
            region = region,
            createdAt = System.currentTimeMillis(),
        ),
    )

    suspend fun rename(id: Long, title: String) {
        val preset = dao.byId(id) ?: return
        dao.update(preset.copy(title = title))
    }

    suspend fun overwrite(
        id: Long,
        apiKey: String,
        textModel: String,
        systemPrompt: String,
        contentLanguage: String,
        region: String,
    ) {
        val preset = dao.byId(id) ?: return
        dao.update(
            preset.copy(
                apiKey = apiKey,
                textModel = textModel,
                systemPrompt = systemPrompt,
                contentLanguage = contentLanguage,
                region = region,
            ),
        )
    }

    suspend fun delete(id: Long) {
        dao.byId(id)?.let { dao.delete(it) }
    }
}

private fun PresetEntity.toModel() = Preset(
    id = id,
    title = title,
    apiKey = apiKey,
    textModel = textModel,
    systemPrompt = systemPrompt,
    contentLanguage = contentLanguage,
    region = region,
)
