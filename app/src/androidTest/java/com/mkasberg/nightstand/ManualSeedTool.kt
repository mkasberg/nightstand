package com.mkasberg.nightstand

import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.WakeMethod
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZonedDateTime

/**
 * Developer helper for manual emulator checks, skipped in normal runs. With `clear` = true first deletes all alarms. Adds an alarm that fires in
 * `minutes` minutes (default 2) with `wake` = `sound` or `sunrise`, then schedules it:
 *
 *     adb -s emulator-5560 shell am instrument -w -e seed true -e minutes 2 -e wake sunrise \
 *         -e class com.mkasberg.nightstand.ManualSeedTool com.mkasberg.nightstand.test/androidx.test.runner.AndroidJUnitRunner
 */
@RunWith(AndroidJUnit4::class)
class ManualSeedTool {
    /** `-e fire true -e hold 10`: starts the alarm service for the first alarm and keeps the process alive. */
    @Test fun fireFirst() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("fire") == "true")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val container = (context.applicationContext as NightstandApplication).container
        val id = container.alarmRepository.getAll().first().id
        androidx.core.content.ContextCompat.startForegroundService(
            context,
            android.content.Intent(context, com.mkasberg.nightstand.alarm.AlarmService::class.java)
                .setAction(com.mkasberg.nightstand.alarm.AlarmIntents.ACTION_FIRE)
                .putExtra(com.mkasberg.nightstand.alarm.AlarmIntents.EXTRA_ALARM_ID, id),
        )
        kotlinx.coroutines.delay((args.getString("hold") ?: "10").toLong() * 1000)
    }

    @Test fun seed() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("seed") == "true")
        val container = (ApplicationProvider.getApplicationContext<android.content.Context>().applicationContext as NightstandApplication).container
        if (args.getString("clear") == "true") {
            container.alarmRepository.getAll().forEach { container.alarmRepository.delete(it.id) }
            container.runtimeStateRepository.update { com.mkasberg.nightstand.model.RuntimeState() }
        }
        val wake = if (args.getString("wake") == "sunrise") WakeMethod.Sunrise(5) else Alarm().wake
        // Fires (its sunrise starts) after "minutes"; it rings or ends its sunrise the lead time later.
        val lead = com.mkasberg.nightstand.alarm.NextAlarmCalculator.leadTime(Alarm(wake = wake))
        val t = ZonedDateTime.now(container.clock).plusMinutes((args.getString("minutes") ?: "2").toLong()).plus(lead)
        container.alarmRepository.add(Alarm(hour = t.hour, minute = t.minute, label = "E2E", wake = wake, schedule = AlarmSchedule.Repeating()))
        container.alarmScheduler.rescheduleNow()
    }
}
