package com.somdatt.aibooks.data.model

data class AppSettings(
    val apiKey: String = "",
    val textModel: String = "gemini-3.8-flash",
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val contentLanguage: String = "English",
    val region: String = "India",
    val uiLanguage: String = "en",
    val fontSize: Float = 18f,
    val readerTheme: Int = 0,
    val ttsVoice: String = "",
    val ttsRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val appLock: Boolean = false,
) {
    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "You are a skilled author and storyteller. Write engaging, well-structured book " +
                "content with clear chapters, vivid descriptions and natural pacing. " +
                "Return clean prose (no markdown symbols like # or *). " +
                "Begin each chapter with a short chapter title on its own line."
    }
}
