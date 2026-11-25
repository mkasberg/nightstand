package com.mkasberg.nightstand

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.mkasberg.nightstand.background.BackgroundResolver
import com.mkasberg.nightstand.background.DefaultBackgroundResolver
import com.mkasberg.nightstand.data.AlarmRepository
import com.mkasberg.nightstand.data.RuntimeStateRepository
import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.night.NightModePolicy
import com.mkasberg.nightstand.weather.GeocodingClient
import com.mkasberg.nightstand.weather.NwsClient
import com.mkasberg.nightstand.weather.WeatherRepository
import okhttp3.OkHttpClient
import java.time.Clock
import java.util.concurrent.TimeUnit

/**
 * Manual dependency container. [clock] is injectable so tests can control time.
 */
class AppContainer(
    val appContext: Context,
    val clock: Clock = Clock.systemDefaultZone(),
) {
    val dataStore: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create { appContext.preferencesDataStoreFile("nightstand") }
    }
    val alarmRepository by lazy { AlarmRepository(dataStore) }
    val settingsRepository by lazy { SettingsRepository(dataStore) }
    val runtimeStateRepository by lazy { RuntimeStateRepository(dataStore) }

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    val geocodingClient by lazy { GeocodingClient(httpClient) }
    val nwsClient by lazy { NwsClient(httpClient, NwsClient.userAgentFor(versionName())) }
    val weatherRepository by lazy { WeatherRepository(nwsClient, clock) }

    val nightModePolicy = NightModePolicy()
    val backgroundResolver: BackgroundResolver = DefaultBackgroundResolver()

    private fun versionName(): String =
        runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName }
            .getOrNull() ?: "0"
}
