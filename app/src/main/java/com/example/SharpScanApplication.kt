package com.example

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

class SharpScanApplication : Application() {

    override fun attachBaseContext(base: Context) {
        Locale.setDefault(Locale.ENGLISH)
        val config = Configuration(base.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        }
        super.attachBaseContext(base.createConfigurationContext(config))
    }

    override fun onCreate() {
        super.onCreate()
        Locale.setDefault(Locale.ENGLISH)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Locale.setDefault(Locale.ENGLISH)
        val english = Configuration(newConfig).apply { setLocale(Locale.ENGLISH) }
        resources.updateConfiguration(english, resources.displayMetrics)
    }
}
