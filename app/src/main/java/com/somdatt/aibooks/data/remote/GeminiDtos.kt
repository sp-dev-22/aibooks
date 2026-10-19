package com.somdatt.aibooks.data.remote

data class GenerateRequest(
    val contents: List<GContent>,
    val systemInstruction: GContent? = null,
    val generationConfig: GenerationConfig? = null,
)

data class GContent(
    val role: String? = null,
    val parts: List<GPart> = emptyList(),
)

data class GPart(
    val text: String? = null,
    val inlineData: InlineData? = null,
)

data class InlineData(
    val mimeType: String,
    val data: String,
)

data class GenerationConfig(
    val temperature: Float? = null,
    val maxOutputTokens: Int? = null,
    val responseModalities: List<String>? = null,
    val speechConfig: SpeechConfig? = null,
)

data class SpeechConfig(
    val voiceConfig: VoiceConfig? = null,
)

data class VoiceConfig(
    val prebuiltVoiceConfig: PrebuiltVoiceConfig? = null,
)

data class PrebuiltVoiceConfig(
    val voiceName: String? = null,
)

data class GenerateResponse(
    val candidates: List<Candidate>? = null,
    val promptFeedback: PromptFeedback? = null,
)

data class Candidate(
    val content: GContent? = null,
    val finishReason: String? = null,
)

data class PromptFeedback(
    val blockReason: String? = null,
)
