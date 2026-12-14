package com.mkasberg.nightstand

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.alarm.AlarmIntents
import com.mkasberg.nightstand.alarm.AlarmReceiver
import com.mkasberg.nightstand.alarm.AlarmScheduling
import com.mkasberg.nightstand.alarm.RescheduleReceiver
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.RuntimeState
import com.mkasberg.nightstand.model.WakeMethod
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** Runs on the emulator against the real AlarmManager and the app's own data store. */
@RunWith(AndroidJUnit4::class)
class AlarmSchedulingInstrumentedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val container = (context.applicationContext as NightstandApplication).container
    private val manager = context.getSystemService(AlarmManager::class.java)

    @Before fun clean() = runBlocking {
        container.alarmRepository.getAll().forEach { container.alarmRepository.delete(it.id) }
        container.runtimeStateRepository.update { RuntimeState() }
        container.alarmScheduler.rescheduleNow()
    }

    @After fun cleanUp() = clean()

    /** An alarm whose system alarm (its sunrise's start) goes off in about a minute. */
    private fun inAMinute(id: String, wake: WakeMethod = Alarm().wake): Alarm {
        val lead = com.mkasberg.nightstand.alarm.NextAlarmCalculator.leadTime(Alarm(wake = wake))
        val t = ZonedDateTime.now(container.clock).plusMinutes(1).plus(lead)
        return Alarm(id = id, hour = t.hour, minute = t.minute, wake = wake, schedule = AlarmSchedule.Repeating())
    }

    @Test fun schedulingAnAlarmSetsTheSystemAlarmClock() = runBlocking {
        assertThat(manager.nextAlarmClock).isNull()
        val alarm = inAMinute("a1")
        container.alarmRepository.add(alarm)
        container.alarmScheduler.rescheduleNow()

        val info = manager.nextAlarmClock
        assertThat(info).isNotNull()
        val expected = AlarmScheduling.target(listOf(alarm), RuntimeState(), ZonedDateTime.now(container.clock))!!
        assertThat(info.triggerTime).isEqualTo(expected.triggerAt.toEpochMilli())
        assertThat(info.triggerTime - System.currentTimeMillis()).isAtMost(120_000L)
        assertThat(info.showIntent).isNotNull()
    }

    @Test fun disablingTheOnlyAlarmCancelsTheSystemAlarm() = runBlocking {
        container.alarmRepository.add(inAMinute("a2"))
        container.alarmScheduler.rescheduleNow()
        assertThat(manager.nextAlarmClock).isNotNull()
        container.alarmRepository.setEnabled("a2", false)
        container.alarmScheduler.rescheduleNow()
        assertThat(manager.nextAlarmClock).isNull()
    }

    @Test fun aSnoozeIsScheduledBeforeTheNextOccurrence() = runBlocking {
        container.alarmRepository.add(Alarm(id = "a3", hour = 3, minute = 0))
        val until = ZonedDateTime.now(container.clock).plusMinutes(9).truncatedTo(ChronoUnit.SECONDS).toInstant()
        container.runtimeStateRepository.update { it.copy(snoozedUntil = mapOf("a3" to until)) }
        container.alarmScheduler.rescheduleNow()
        assertThat(manager.nextAlarmClock.triggerTime).isEqualTo(until.toEpochMilli())
    }

    @Test fun theRescheduleReceiverRestoresALostAlarm() = runBlocking {
        container.alarmRepository.add(inAMinute("a4"))
        container.alarmScheduler.rescheduleNow()
        assertThat(manager.nextAlarmClock).isNotNull()

        // Simulate the system forgetting the alarm (as after a reboot).
        val op = PendingIntent.getBroadcast(
            context, 1, Intent(context, AlarmReceiver::class.java).setAction(AlarmIntents.ACTION_FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.cancel(op)
        assertThat(manager.nextAlarmClock).isNull()

        RescheduleReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        repeat(50) { if (manager.nextAlarmClock == null) delay(100) }
        assertThat(manager.nextAlarmClock).isNotNull()
    }

    @Test fun firingASunriseAlarmStartsTheRampAndClearsOverrides() = runBlocking {
        val alarm = inAMinute("a5", WakeMethod.Sunrise(10)).copy(schedule = AlarmSchedule.OneTime(LocalDate.now()))
        container.alarmRepository.add(alarm)
        val outcome = container.alarmRinger.fire("a5", isSnooze = false)
        assertThat(outcome).isInstanceOf(com.mkasberg.nightstand.alarm.AlarmRinger.Outcome.Sunrise::class.java)
        val state = container.runtimeStateRepository.get()
        assertThat(state.sunrise).isNotNull()
        assertThat(state.sunrise!!.rampMinutes).isEqualTo(10)
        assertThat(state.nightOverride).isNull() // only the light decides after a sunrise (SPEC)
        assertThat(container.alarmRepository.getAll().single().enabled).isFalse()
    }
}
