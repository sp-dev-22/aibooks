package com.somdatt.aibooks.util

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

object Locales {
    fun apply(tag: String) {
        val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        // Nothing to do on first launch with the default language.
        if (current.isEmpty() && tag == "en") return
        if (current != tag) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }
    }
}
