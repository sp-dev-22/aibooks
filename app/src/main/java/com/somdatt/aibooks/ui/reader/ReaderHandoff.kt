package com.somdatt.aibooks.ui.reader

import com.somdatt.aibooks.data.model.PreviewPayload

/**
 * Carries an unsaved, just-generated chapter from the Studio chat into the
 * Reader for preview. The Reader saves it only if the user asks to.
 */
object ReaderHandoff {
    @Volatile
    var preview: PreviewPayload? = null

    fun put(payload: PreviewPayload) { preview = payload }
    fun take(): PreviewPayload? = preview
    fun clear() { preview = null }
}
