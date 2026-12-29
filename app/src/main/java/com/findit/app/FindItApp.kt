package com.findit.app

import android.app.Application
import com.findit.app.di.AppContainer

class FindItApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
