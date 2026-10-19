package com.somdatt.aibooks.ui.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.Preset
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.ui.common.ScreenHeader
import com.somdatt.aibooks.util.Locales
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(container: AppContainer) {
    val vm: SettingsViewModel = viewModel {
        SettingsViewModel(container.settings, container.presets)
    }
    val form by vm.form.collectAsState()
    val presets by vm.presets.collectAsState()
    val toast by vm.toast.collectAsState()
    val context = LocalContext.current

    var showSavePreset by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Preset?>(null) }
    var deleteTarget by remember { mutableStateOf<Preset?>(null) }

    LaunchedEffect(toast) {
        val id = toast ?: return@LaunchedEffect
        val text = when (id) {
            SettingsViewModel.TOAST_PRESET_SAVED -> R.string.settings_preset_saved
            SettingsViewModel.TOAST_PRESET_APPLIED -> R.string.settings_preset_applied
            else -> R.string.settings_saved
        }
        Toast.makeText(context, context.getString(text), Toast.LENGTH_SHORT).show()
        vm.consumeToast()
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
            // ------------------------------------------------------- presets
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
                        onApply = { vm.applyPreset(preset) },
                        onUpdate = { vm.updatePreset(preset.id) },
                        onRename = { renameTarget = preset },
                        onDelete = { deleteTarget = preset },
                    )
                }
            }

            OutlinedButton(
                onClick = { showSavePreset = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(R.string.settings_preset_new),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            // ----------------------------------------------------------- api
            SectionLabel(stringResource(R.string.settings_api_section))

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

            // ------------------------------------------------------- content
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

            // ----------------------------------------------------------- app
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

            // -------------------------------------------------------- reader
            SectionLabel(stringResource(R.string.settings_reader_section))

            Text(
                "${stringResource(R.string.settings_font_size)}: ${current.fontSize.roundToInt()} sp",
                style = MaterialTheme.typography.labelLarge,
            )
            Slider(
                value = current.fontSize,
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

    if (showSavePreset) {
        TitleDialog(
            titleRes = R.string.settings_preset_new,
            initial = "",
            onDismiss = { showSavePreset = false },
            onConfirm = { title ->
                vm.savePreset(title)
                showSavePreset = false
            },
        )
    }

    renameTarget?.let { preset ->
        TitleDialog(
            titleRes = R.string.settings_preset_rename,
            initial = preset.title,
            onDismiss = { renameTarget = null },
            onConfirm = { title ->
                vm.renamePreset(preset.id, title)
                renameTarget = null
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
    onApply: () -> Unit,
    onUpdate: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onApply() },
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
            IconButton(onClick = onApply) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = stringResource(R.string.settings_preset_apply),
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onUpdate) {
                Icon(
                    Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.settings_preset_update),
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onRename) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.settings_preset_rename),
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
private fun TitleDialog(
    titleRes: Int,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.settings_preset_title_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.ifBlank { "Preset" }) }) {
                Text(stringResource(R.string.action_save))
            }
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
