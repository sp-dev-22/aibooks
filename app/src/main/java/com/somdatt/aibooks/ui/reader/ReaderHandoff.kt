package com.somdatt.aibooks.ui.reader

import com.somdatt.aibooks.data.model.PreviewPayload

/**
 * Carries an unsaved, just-generated chapter from the Studio chat into the
 * Reader's edit screen.
 *
 * [take] is deliberately one-shot: the payload is consumed the first time the
 * Reader reads it, so a later visit to the same book can never fall back into
 * edit mode on its own.
 */
object ReaderHandoff {

    @Volatile
    private var preview: PreviewPayload? = null

    fun put(payload: PreviewPayload) { preview = payload }

    fun peek(): PreviewPayload? = preview

    fun take(): PreviewPayload? {
        val current = preview
        preview = null
        return current
    }

    fun clear() { preview = null }
}
