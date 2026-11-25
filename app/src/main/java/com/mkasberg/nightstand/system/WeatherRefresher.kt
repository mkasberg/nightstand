package com.mkasberg.nightstand.system

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.weather.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Refreshes the forecast every 30 minutes while the process runs, right away on start, and whenever a
 * network becomes available again. The repository hides the forecast when a fetch fails (offline).
 */
class WeatherRefresher(
    private val context: Context,
    private val weather: WeatherRepository,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private var lastRefreshAt = 0L

    fun start() {
        scope.launch {
            while (true) {
                refresh()
                delay(WeatherRepository.REFRESH_INTERVAL.toMillis())
            }
        }
        runCatching {
            context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        // Debounced: registering already reports the current network.
                        scope.launch { refresh(minGapMillis = NETWORK_DEBOUNCE_MILLIS) }
                    }
                },
            )
        }.onFailure { Log.w(TAG, "no network callback: $it") }
    }

    private suspend fun refresh(minGapMillis: Long = 0) = mutex.withLock {
        val now = System.currentTimeMillis()
        if (now - lastRefreshAt < minGapMillis) return@withLock
        lastRefreshAt = now
        val s = settings.get()
        weather.refresh(s.weatherLocation, s.temperatureUnit)
    }

    private companion object {
        const val TAG = "WeatherRefresher"
        const val NETWORK_DEBOUNCE_MILLIS = 15_000L
    }
}
