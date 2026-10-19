package com.somdatt.aibooks

import android.app.Application
import com.somdatt.aibooks.di.AppContainer

class AiBooksApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
