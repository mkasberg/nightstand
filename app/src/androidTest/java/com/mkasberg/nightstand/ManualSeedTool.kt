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
 * Developer helper for manual emulator checks, skipped in normal runs. Adds an alarm that fires in
 * `minutes` minutes (default 2) with `wake` = `sound` or `sunrise`, then schedules it:
 *
 *     adb -s emulator-5560 shell am instrument -w -e seed true -e minutes 2 -e wake sunrise \
 *         -e class com.mkasberg.nightstand.ManualSeedTool com.mkasberg.nightstand.test/androidx.test.runner.AndroidJUnitRunner
 */
@RunWith(AndroidJUnit4::class)
class ManualSeedTool {
    @Test fun seed() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("seed") == "true")
        val container = (ApplicationProvider.getApplicationContext<android.content.Context>().applicationContext as NightstandApplication).container
        val t = ZonedDateTime.now(container.clock).plusMinutes((args.getString("minutes") ?: "2").toLong())
        val wake = if (args.getString("wake") == "sunrise") WakeMethod.Sunrise(5) else Alarm().wake
        container.alarmRepository.add(Alarm(hour = t.hour, minute = t.minute, label = "E2E", wake = wake, schedule = AlarmSchedule.Repeating()))
        container.alarmScheduler.rescheduleNow()
    }
}
