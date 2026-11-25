package com.mkasberg.nightstand.testing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import com.mkasberg.nightstand.alarm.AlarmScheduler
import com.mkasberg.nightstand.data.AlarmRepository
import com.mkasberg.nightstand.data.RuntimeStateRepository
import com.mkasberg.nightstand.data.SettingsRepository
import com.mkasberg.nightstand.weather.NwsClient
import com.mkasberg.nightstand.weather.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.ExternalResource
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** A [Clock] driven by the test scheduler's virtual time, starting at [start] (UTC). */
class VirtualClock(private val scheduler: TestCoroutineScheduler, private val start: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = this
    override fun instant(): Instant = start.plusMillis(scheduler.currentTime)
}

class CountingScheduler : AlarmScheduler {
    var calls = 0
    override fun reschedule() { calls++ }
}

/**
 * Real repositories on a temp DataStore whose work runs on the test scheduler, with Main set to the same
 * dispatcher, so ViewModels are deterministic in virtual time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTestEnv : ExternalResource() {
    private val tmp = TemporaryFolder()
    val dispatcher = StandardTestDispatcher()
    private lateinit var scope: CoroutineScope
    lateinit var alarms: AlarmRepository
    lateinit var settings: SettingsRepository
    lateinit var runtime: RuntimeStateRepository
    val scheduler = CountingScheduler()
    lateinit var weather: WeatherRepository

    private val models = mutableListOf<androidx.lifecycle.ViewModel>()

    /** Registers [vm] so [test] stops its coroutines (an endless clock tick would keep runTest busy forever). */
    fun <T : androidx.lifecycle.ViewModel> track(vm: T): T = vm.also { models += it }

    fun test(block: suspend kotlinx.coroutines.test.TestScope.() -> Unit) = kotlinx.coroutines.test.runTest(dispatcher) {
        try {
            block()
        } finally {
            models.forEach { it.viewModelScope.cancel() }
        }
    }

    fun clock(start: String) = VirtualClock(dispatcher.scheduler, Instant.parse(start))

    override fun before() {
        tmp.create()
        kotlinx.coroutines.Dispatchers.setMain(dispatcher)
        scope = CoroutineScope(dispatcher + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "t.preferences_pb") }
        alarms = AlarmRepository(store)
        settings = SettingsRepository(store)
        runtime = RuntimeStateRepository(store)
        weather = WeatherRepository(NwsClient(testHttpClient(), "test", okhttp3.HttpUrl.Builder().scheme("http").host("localhost").build()))
    }

    override fun after() {
        scope.cancel()
        kotlinx.coroutines.Dispatchers.resetMain()
        tmp.delete()
    }
}
