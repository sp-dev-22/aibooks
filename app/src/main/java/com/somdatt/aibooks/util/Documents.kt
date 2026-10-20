package com.somdatt.aibooks.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream

/** Reading and writing the files the user picks through the system file picker. */
object Documents {

    suspend fun writeText(context: Context, uri: Uri, text: String): Boolean =
        write(context, uri) { it.write(text.toByteArray(Charsets.UTF_8)) }

    suspend fun readText(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            }
        }.getOrNull()
    }

    suspend fun write(context: Context, uri: Uri, block: (OutputStream) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val stream = context.contentResolver.openOutputStream(uri)
                    ?: error("Could not open the file for writing")
                stream.use(block)
            }.isSuccess
        }
}
