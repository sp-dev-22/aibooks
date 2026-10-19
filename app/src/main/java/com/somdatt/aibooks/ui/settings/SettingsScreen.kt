package com.somdatt.aibooks.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.somdatt.aibooks.R
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.di.AppContainer
import com.somdatt.aibooks.ui.common.ScreenHeader
import com.somdatt.aibooks.util.Locales
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(container: AppContainer) {
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()

    var apiKey by remember { mutableStateOf("") }
    var textModel by remember { mutableStateOf("") }
    var audioModel by remember { mutableStateOf("") }
    var systemPrompt by remember { mutableStateOf("") }
    var contentLanguage by remember { mutableStateOf("") }
    var region by remember { mutableStateOf("") }
    var ttsVoice by remember { mutableStateOf("") }
    var fontSize by remember { mutableFloatStateOf(18f) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(settings) {
        if (!loaded) {
            apiKey = settings.apiKey
            textModel = settings.textModel
            audioModel = settings.audioModel
            systemPrompt = settings.systemPrompt
            contentLanguage = settings.contentLanguage
            region = settings.region
            ttsVoice = settings.ttsVoice
            fontSize = settings.fontSize
            loaded = true
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.tab_settings))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel(stringResource(R.string.settings_api_section))

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text(stringResource(R.string.settings_api_key)) },
                placeholder = { Text(stringResource(R.string.settings_api_key_hint)) },
                supportingText = { Text(stringResource(R.string.settings_api_key_help)) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = textModel,
                onValueChange = { textModel = it },
                label = { Text(stringResource(R.string.settings_text_model)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = audioModel,
                onValueChange = { audioModel = it },
                label = { Text(stringResource(R.string.settings_audio_model)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionLabel(stringResource(R.string.settings_content_section))

            OutlinedTextField(
                value = systemPrompt,
                onValueChange = { systemPrompt = it },
                label = { Text(stringResource(R.string.settings_system_prompt)) },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = contentLanguage,
                    onValueChange = { contentLanguage = it },
                    label = { Text(stringResource(R.string.settings_language)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = region,
                    onValueChange = { region = it },
                    label = { Text(stringResource(R.string.settings_region)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            SectionLabel(stringResource(R.string.settings_app_section))

            Text(stringResource(R.string.settings_ui_language), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.uiLanguage == "en",
                    onClick = {
                        scope.launch { container.settings.setUiLanguage("en") }
                        Locales.apply("en")
                    },
                    label = { Text(stringResource(R.string.settings_ui_english)) },
                )
                FilterChip(
                    selected = settings.uiLanguage == "hi",
                    onClick = {
                        scope.launch { container.settings.setUiLanguage("hi") }
                        Locales.apply("hi")
                    },
                    label = { Text(stringResource(R.string.settings_ui_hindi)) },
                )
            }

            SectionLabel(stringResource(R.string.settings_reader_section))

            Text(
                "${stringResource(R.string.settings_font_size)}: ${fontSize.roundToInt()} sp",
                style = MaterialTheme.typography.labelLarge,
            )
            Slider(
                value = fontSize,
                onValueChange = { fontSize = it },
                onValueChangeFinished = {
                    scope.launch { container.settings.setFontSize(fontSize) }
                },
                valueRange = 12f..34f,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = ttsVoice,
                onValueChange = { ttsVoice = it },
                label = { Text(stringResource(R.string.settings_tts_voice)) },
                placeholder = { Text(stringResource(R.string.settings_tts_voice_default)) },
                supportingText = { Text("e.g. Kore, Puck, Charon, Aoede (Gemini TTS voice)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = {
                    scope.launch {
                        container.settings.setApiKey(apiKey.trim())
                        container.settings.setTextModel(textModel.trim())
                        container.settings.setAudioModel(audioModel.trim())
                        container.settings.setSystemPrompt(systemPrompt)
                        container.settings.setContentLanguage(contentLanguage.trim())
                        container.settings.setRegion(region.trim())
                        container.settings.setTtsVoice(ttsVoice.trim())
                        container.settings.setFontSize(fontSize)
                    }
                },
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
