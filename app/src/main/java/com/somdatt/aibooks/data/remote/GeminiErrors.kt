package com.somdatt.aibooks.data.remote

import com.google.gson.JsonParser
import retrofit2.HttpException
import java.io.IOException

/**
 * Turns a failed Gemini call into something a person can act on, instead of a
 * bare status code. The server's own explanation is appended when it has one.
 */
object GeminiErrors {

    fun describe(throwable: Throwable, model: String): String = when (throwable) {
        is HttpException -> describeHttp(throwable, model)
        is IOException -> "Could not reach Gemini. Check your internet connection.\n\n" +
            (throwable.message ?: "Network error")
        else -> throwable.message ?: throwable.toString()
    }

    private fun describeHttp(error: HttpException, model: String): String {
        val code = error.code()
        val headline = when (code) {
            400 -> "Gemini rejected the request (400). The prompt or the model settings are not valid."
            401 -> "Gemini did not accept the API key (401). Check the key in Settings."
            403 -> "This API key is not allowed to use \"$model\" (403). Check the key and the model name in Settings."
            404 -> "The model \"$model\" was not found (404). Check the model name in Settings."
            413 -> "The request was too large for Gemini (413). Try a shorter prompt."
            429 -> "Gemini's rate limit was reached (429). Wait a minute and try again."
            500, 502, 503, 504 -> "Gemini is temporarily unavailable ($code). Try again in a moment."
            else -> "Gemini returned an error ($code)."
        }
        val detail = serverMessage(error)
        return if (detail.isNullOrBlank()) headline else "$headline\n\n$detail"
    }

    /** Reads {"error":{"message":"..."}} out of the response body, if present. */
    private fun serverMessage(error: HttpException): String? = runCatching {
        val body = error.response()?.errorBody()?.string()
        if (body.isNullOrBlank()) return null
        JsonParser.parseString(body)
            .takeIf { it.isJsonObject }
            ?.asJsonObject
            ?.getAsJsonObject("error")
            ?.get("message")
            ?.asString
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()
}
