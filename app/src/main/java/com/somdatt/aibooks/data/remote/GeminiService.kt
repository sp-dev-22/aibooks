package com.somdatt.aibooks.data.remote

import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

interface GeminiService {
    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Query("key") apiKey: String,
        @Body body: GenerateRequest,
    ): GenerateResponse

    /**
     * The streaming twin of [generateContent]: the reply arrives as
     * server-sent events ("data: {...}" lines), so the chat can show the
     * text while Gemini is still writing it. Callers fall back to
     * [generateContent] when this fails.
     */
    @Streaming
    @POST("v1beta/models/{model}:streamGenerateContent")
    suspend fun streamGenerateContent(
        @Path("model") model: String,
        @Query("key") apiKey: String,
        @Query("alt") alt: String = "sse",
        @Body body: GenerateRequest,
    ): ResponseBody
}
