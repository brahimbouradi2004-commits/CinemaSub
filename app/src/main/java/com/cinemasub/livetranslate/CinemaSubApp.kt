package com.cinemasub.livetranslate

import android.app.Application
import com.cinemasub.livetranslate.data.ModelManager
import com.cinemasub.livetranslate.data.SessionStateHolder
import com.cinemasub.livetranslate.data.SettingsRepository
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class CinemaSubApp : Application() {

    lateinit var httpClient: OkHttpClient
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var modelManager: ModelManager
        private set

    lateinit var sessionState: SessionStateHolder
        private set

    override fun onCreate() {
        super.onCreate()
        httpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()

        settingsRepository = SettingsRepository(this)
        modelManager = ModelManager(this, httpClient)
        sessionState = SessionStateHolder()
    }
}
