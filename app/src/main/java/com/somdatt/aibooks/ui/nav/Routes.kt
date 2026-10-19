package com.somdatt.aibooks.ui.nav

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val STUDIO = "studio/{bookId}"
    const val READER = "reader/{bookId}"

    fun studio(bookId: Long) = "studio/$bookId"
    fun reader(bookId: Long) = "reader/$bookId"
}
