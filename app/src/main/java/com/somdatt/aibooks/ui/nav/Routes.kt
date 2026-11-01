package com.somdatt.aibooks.ui.nav

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val STUDIO = "studio/{bookId}"
    const val READER = "reader/{bookId}"

    /** The chapter editor lives in the Studio flow, never on its own. */
    const val EDITOR = "studio/{bookId}/editor?chapterId={chapterId}"

    fun studio(bookId: Long) = "studio/$bookId"
    fun reader(bookId: Long) = "reader/$bookId"

    fun editor(bookId: Long, chapterId: Long = -1L) =
        "studio/$bookId/editor?chapterId=$chapterId"
}
