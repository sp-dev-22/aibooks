package com.somdatt.aibooks.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.somdatt.aibooks.R
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.ui.common.ScreenHeader
import com.somdatt.aibooks.util.Locales
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(container: AppContainer) {
    val vm: SettingsViewModel = viewModel { SettingsViewModel(container.settings) }
    val form by vm.form.collectAsState()
    val savedTick by vm.savedTick.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(savedTick) {
        if (savedTick > 0) {
            Toast.makeText(
                context,
                context.getString(R.string.settings_saved),
                Toast.LENGTH_SHORT,
            ).show()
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

            OutlinedTextField(
                value = current.audioModel,
                onValueChange = { value -> vm.edit { it.copy(audioModel = value) } },
                label = { Text(stringResource(R.string.settings_audio_model)) },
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
                supportingText = { Text("e.g. Kore, Puck, Charon, Aoede (Gemini TTS voice)") },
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
