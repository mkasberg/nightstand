package com.mkasberg.nightstand.system

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.weather.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration

/**
 * Refreshes the forecast right away on start and whenever the weather location changes, then every
 * 30 minutes while the process runs. A failed fetch is retried sooner (1, 2, 4, ... minutes, capped at the
 * regular interval), and also whenever a network becomes available again. The repository keeps showing
 * the last forecast through failures until it is 2 hours old.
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
            // collectLatest restarts the schedule (and refreshes immediately) when the location changes.
            settings.settings.map { it.weatherLocation }.distinctUntilChanged().collectLatest {
                var failures = 0
                while (true) {
                    failures = if (refresh()) 0 else failures + 1
                    delay(delayAfter(failures).toMillis())
                }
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

    /** Returns false when the fetch failed; a debounced (skipped) refresh counts as success. */
    private suspend fun refresh(minGapMillis: Long = 0): Boolean = mutex.withLock {
        val now = System.currentTimeMillis()
        if (now - lastRefreshAt < minGapMillis) return@withLock true
        lastRefreshAt = now
        val s = settings.get()
        val error = weather.refresh(s.weatherLocation, s.temperatureUnit)
        if (error != null) Log.w(TAG, "weather refresh failed: $error")
        error == null
    }

    companion object {
        private const val TAG = "WeatherRefresher"
        private const val NETWORK_DEBOUNCE_MILLIS = 15_000L
        private val FIRST_RETRY: Duration = Duration.ofMinutes(1)

        /** Wait before the next fetch after [consecutiveFailures] failed fetches in a row (0 = last one worked). */
        fun delayAfter(consecutiveFailures: Int): Duration {
            if (consecutiveFailures <= 0) return WeatherRepository.REFRESH_INTERVAL
            val backoff = FIRST_RETRY.multipliedBy(1L shl (consecutiveFailures - 1).coerceAtMost(10))
            return minOf(backoff, WeatherRepository.REFRESH_INTERVAL)
        }
    }
}
