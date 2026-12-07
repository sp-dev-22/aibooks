package com.somdatt.aibooks.ui.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.somdatt.aibooks.BuildConfig
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.Preset
import com.somdatt.aibooks.data.repo.RestoreMode
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.ui.WhatsNewDialog
import com.somdatt.aibooks.ui.common.ScreenHeader
import com.somdatt.aibooks.ui.lock.AppLock
import com.somdatt.aibooks.util.Documents
import com.somdatt.aibooks.util.Locales
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val RELEASES_URL = "https://github.com/sp-dev-22/aibooks/releases"

@Composable
fun SettingsScreen(container: AppContainer) {
    val vm: SettingsViewModel = viewModel {
        SettingsViewModel(container.settings, container.presets)
    }
    val form by vm.form.collectAsState()
    val presets by vm.presets.collectAsState()
    val toast by vm.toast.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showSavePreset by remember { mutableStateOf(false) }
    var showWhatsNew by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<Preset?>(null) }
    var deleteTarget by remember { mutableStateOf<Preset?>(null) }
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var hasSnapshot by remember { mutableStateOf(container.backup.hasSnapshot()) }

    LaunchedEffect(toast) {
        val id = toast ?: return@LaunchedEffect
        val text = when (id) {
            SettingsViewModel.TOAST_PRESET_SAVED -> R.string.settings_preset_saved
            else -> R.string.settings_saved
        }
        Toast.makeText(context, context.getString(text), Toast.LENGTH_SHORT).show()
        vm.consumeToast()
    }

    fun runRestore(json: String, mode: RestoreMode) {
        scope.launch {
            runCatching { container.backup.restore(json, mode) }.fold(
                onSuccess = { summary ->
                    vm.reload()
                    hasSnapshot = container.backup.hasSnapshot()
                    Toast.makeText(
                        context,
                        context.getString(
                            R.string.restore_done,
                            summary.books,
                            summary.chapters,
                            summary.messages,
                        ),
                        Toast.LENGTH_LONG,
                    ).show()
                },
                onFailure = {
                    Toast.makeText(
                        context,
                        context.getString(R.string.restore_failed),
                        Toast.LENGTH_LONG,
                    ).show()
                },
            )
        }
    }

    val backupSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = container.backup.exportEverything()
                val saved = Documents.writeText(context, uri, json)
                Toast.makeText(
                    context,
                    context.getString(if (saved) R.string.backup_done else R.string.backup_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val backupOpener = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = Documents.readText(context, uri)
                if (text.isNullOrBlank()) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.restore_failed),
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    // The mode is chosen before anything is touched.
                    pendingRestore = text
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.tab_settings))

        val current = form
        if (current == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel(stringResource(R.string.settings_presets))

            if (presets.isEmpty()) {
                Text(
                    stringResource(R.string.settings_preset_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                presets.forEach { preset ->
                    PresetRow(
                        preset = preset,
                        onEdit = { editTarget = preset },
                        onDelete = { deleteTarget = preset },
                    )
                }
            }

            OutlinedButton(
                onClick = { showSavePreset = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.settings_preset_new),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            SectionLabel(stringResource(R.string.settings_ai_blocks))
            Text(
                stringResource(R.string.settings_ai_blocks_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = current.apiKey,
                onValueChange = { value -> vm.edit { it.copy(apiKey = value) } },
                label = { Text(stringResource(R.string.settings_api_key)) },
                placeholder = { Text(stringResource(R.string.settings_api_key_hint)) },
                supportingText = { Text(stringResource(R.string.settings_api_key_help)) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = current.textModel,
                onValueChange = { value -> vm.edit { it.copy(textModel = value) } },
                label = { Text(stringResource(R.string.settings_text_model)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionLabel(stringResource(R.string.settings_content_section))

            OutlinedTextField(
                value = current.systemPrompt,
                onValueChange = { value -> vm.edit { it.copy(systemPrompt = value) } },
                label = { Text(stringResource(R.string.settings_system_prompt)) },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = current.contentLanguage,
                    onValueChange = { value -> vm.edit { it.copy(contentLanguage = value) } },
                    label = { Text(stringResource(R.string.settings_language)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = current.region,
                    onValueChange = { value -> vm.edit { it.copy(region = value) } },
                    label = { Text(stringResource(R.string.settings_region)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            SectionLabel(stringResource(R.string.settings_app_section))

            Text(
                stringResource(R.string.settings_ui_language),
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = current.uiLanguage == "en",
                    onClick = {
                        vm.chooseUiLanguage("en")
                        Locales.apply("en")
                    },
                    label = { Text(stringResource(R.string.settings_ui_english)) },
                )
                FilterChip(
                    selected = current.uiLanguage == "hi",
                    onClick = {
                        vm.chooseUiLanguage("hi")
                        Locales.apply("hi")
                    },
                    label = { Text(stringResource(R.string.settings_ui_hindi)) },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_app_lock),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        stringResource(R.string.settings_app_lock_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = current.appLock,
                    onCheckedChange = { vm.setAppLock(it) },
                )
            }

            SectionLabel(stringResource(R.string.settings_backup_section))

            Text(
                stringResource(R.string.settings_backup_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = {
                    AppLock.skipNextLock()
                    backupSaver.launch("AiBooks-backup.json")
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.settings_backup_all),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            OutlinedButton(
                onClick = {
                    AppLock.skipNextLock()
                    backupOpener.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.settings_restore),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            if (hasSnapshot) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val summary = runCatching { container.backup.undoLastRestore() }.getOrNull()
                            vm.reload()
                            hasSnapshot = container.backup.hasSnapshot()
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (summary != null) R.string.restore_undone else R.string.restore_no_snapshot,
                                ),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        stringResource(R.string.restore_undo),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }

            SectionLabel(stringResource(R.string.settings_reader_section))

            Text(
                "${stringResource(R.string.settings_font_size)}: ${current.fontSize.roundToInt()} sp",
                style = MaterialTheme.typography.labelLarge,
            )
            Slider(
                value = current.fontSize.coerceIn(12f, 34f),
                onValueChange = { value -> vm.edit { it.copy(fontSize = value) } },
                valueRange = 12f..34f,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = current.ttsVoice,
                onValueChange = { value -> vm.edit { it.copy(ttsVoice = value) } },
                label = { Text(stringResource(R.string.settings_tts_voice)) },
                placeholder = { Text(stringResource(R.string.settings_tts_voice_default)) },
                supportingText = { Text(stringResource(R.string.settings_tts_voice_help)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                "${stringResource(R.string.settings_tts_speed)}: ${"%.2f".format(current.ttsRate)}×",
                style = MaterialTheme.typography.labelLarge,
            )
            Slider(
                value = current.ttsRate.coerceIn(0.5f, 2.0f),
                onValueChange = { value -> vm.setTtsRate(value) },
                valueRange = 0.5f..2.0f,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "${stringResource(R.string.settings_tts_pitch)}: ${"%.2f".format(current.ttsPitch)}×",
                style = MaterialTheme.typography.labelLarge,
            )
            Slider(
                value = current.ttsPitch.coerceIn(0.5f, 2.0f),
                onValueChange = { value -> vm.setTtsPitch(value) },
                valueRange = 0.5f..2.0f,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedButton(
                onClick = { showWhatsNew = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.NewReleases, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.settings_whats_new),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            OutlinedButton(
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_URL)),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.settings_check_update),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Text(
                text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = { vm.save() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 24.dp),
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    }

    if (showWhatsNew) {
        WhatsNewDialog(onDismiss = { showWhatsNew = false })
    }

    if (showSavePreset) {
        // Creating a preset just needs a name: the values come from the blocks
        // above, which exist for exactly this.
        PresetTitleDialog(
            onDismiss = { showSavePreset = false },
            onConfirm = { title ->
                vm.savePreset(title)
                showSavePreset = false
            },
        )
    }

    pendingRestore?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.restore_mode_title)) },
            text = { Text(stringResource(R.string.restore_mode_help)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    runRestore(json, RestoreMode.MERGE)
                }) { Text(stringResource(R.string.restore_merge)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        pendingRestore = null
                        runRestore(json, RestoreMode.REPLACE)
                    }) { Text(stringResource(R.string.restore_replace)) }
                    TextButton(onClick = { pendingRestore = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            },
        )
    }

    editTarget?.let { preset ->
        PresetEditDialog(
            initialTitle = preset.title,
            initialApiKey = preset.apiKey,
            initialModel = preset.textModel,
            initialPrompt = preset.systemPrompt,
            initialLanguage = preset.contentLanguage,
            initialRegion = preset.region,
            onDismiss = { editTarget = null },
            onConfirm = { title, key, model, prompt, language, region ->
                vm.updatePreset(preset.id, title, key, model, prompt, language, region)
                editTarget = null
            },
        )
    }

    deleteTarget?.let { preset ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.settings_preset_delete)) },
            text = { Text(stringResource(R.string.settings_preset_delete_confirm, preset.title)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deletePreset(preset.id)
                    deleteTarget = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun PresetRow(
    preset: Preset,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onEdit() },
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    preset.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        R.string.settings_preset_summary,
                        preset.textModel.ifBlank { "—" },
                        preset.contentLanguage.ifBlank { "—" },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.settings_preset_edit),
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.settings_preset_delete),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun PresetTitleDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_preset_new)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.settings_preset_title_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(title.ifBlank { "Preset" }) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** Edits every field of a preset, not just its name. */
@Composable
private fun PresetEditDialog(
    initialTitle: String,
    initialApiKey: String,
    initialModel: String,
    initialPrompt: String,
    initialLanguage: String,
    initialRegion: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, String, String) -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    var apiKey by remember { mutableStateOf(initialApiKey) }
    var model by remember { mutableStateOf(initialModel) }
    var prompt by remember { mutableStateOf(initialPrompt) }
    var language by remember { mutableStateOf(initialLanguage) }
    var region by remember { mutableStateOf(initialRegion) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_preset_edit)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.settings_preset_title_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(stringResource(R.string.settings_api_key)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text(stringResource(R.string.settings_text_model)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text(stringResource(R.string.settings_system_prompt)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = language,
                    onValueChange = { language = it },
                    label = { Text(stringResource(R.string.settings_language)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = region,
                    onValueChange = { region = it },
                    label = { Text(stringResource(R.string.settings_region)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        title.ifBlank { "Preset" },
                        apiKey.trim(),
                        model.trim(),
                        prompt,
                        language.trim(),
                        region.trim(),
                    )
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 10.dp),
    )
}
