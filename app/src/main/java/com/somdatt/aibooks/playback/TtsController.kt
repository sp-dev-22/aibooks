package com.somdatt.aibooks.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live read-aloud position, shared between the foreground service that does
 * the speaking and the reader that draws the highlight. It survives the
 * screen being locked, so coming back to the app lands on the right page.
 */
object TtsController {

    data class State(
        val bookId: Long,
        val chapterId: Long,
        val chunkIndex: Int,
        val chunkCount: Int,
        val playing: Boolean,
    )

    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> = _state.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun publish(state: State) { _state.value = state }

    /** Keeps the last position so playback can resume from the same place. */
    fun pause(bookId: Long, chapterId: Long, chunkIndex: Int, chunkCount: Int) {
        _state.value = State(bookId, chapterId, chunkIndex, chunkCount, playing = false)
    }

    fun reportError(message: String?) { _error.value = message }

    fun clear() {
        _state.value = null
        _error.value = null
    }
}
