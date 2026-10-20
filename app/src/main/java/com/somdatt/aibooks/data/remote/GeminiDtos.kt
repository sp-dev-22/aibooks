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
)

data class GenerationConfig(
    val temperature: Float? = null,
    val maxOutputTokens: Int? = null,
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
