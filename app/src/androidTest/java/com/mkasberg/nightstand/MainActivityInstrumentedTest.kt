package com.mkasberg.nightstand

import android.content.Context
import android.view.WindowManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.mkasberg.nightstand.format.ClockFormat
import com.mkasberg.nightstand.model.NightOverride
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {
    @Before fun skipBatteryPrompt() {
        // The first-launch battery dialog would cover the activity.
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("nightstand_system", Context.MODE_PRIVATE).edit().putBoolean("battery_prompted", true).commit()
    }

    /**
     * The date is drawn only by day. Whether the schedule says night depends on the time of day and on the
     * alarms other tests left behind (none means night never ends), so hold day mode explicitly.
     */
    @Before fun forceDayMode() = runBlocking<Unit> {
        val container = (ApplicationProvider.getApplicationContext<Context>() as NightstandApplication).container
        container.runtimeStateRepository.update { it.copy(nightOverride = NightOverride.forceDay(Instant.now(), "test")) }
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @OptIn(ExperimentalTestApi::class)
    @Test fun launchesAndShowsTheClockWithTodaysDate() {
        rule.waitUntilAtLeastOneExists(androidx.compose.ui.test.hasText(ClockFormat.date(LocalDate.now()), substring = true), 10_000)
        rule.onNodeWithText(ClockFormat.date(LocalDate.now()), substring = true).assertExists()
    }

    @Test fun keepsTheScreenOnAndShowsOverTheLockScreen() {
        rule.activityRule.scenario.onActivity { a ->
            assertThat(a.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON).isNotEqualTo(0)
            assertThat(a.requestedOrientation).isEqualTo(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
        }
    }
}
