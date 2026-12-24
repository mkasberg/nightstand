package com.mkasberg.nightstand.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mkasberg.nightstand.background.Holiday
import com.mkasberg.nightstand.testing.Fixtures
import com.mkasberg.nightstand.testing.echoShow5Paparazzi
import com.mkasberg.nightstand.ui.clock.ClockScreen
import com.mkasberg.nightstand.ui.clock.ClockUiState
import com.mkasberg.nightstand.ui.menu.QuickMenu
import com.mkasberg.nightstand.ui.menu.QuickMenuActions
import com.mkasberg.nightstand.ui.menu.QuickMenuUiState
import com.mkasberg.nightstand.ui.ringing.RingingScreen
import com.mkasberg.nightstand.ui.ringing.RingingUiState
import com.mkasberg.nightstand.ui.theme.NightstandTheme
import com.mkasberg.nightstand.ui.weather.WeatherIconView
import com.mkasberg.nightstand.weather.WeatherIcon
import org.junit.Rule
import org.junit.Test

class MenuRingingScreenshotTest {
    @get:Rule
    val paparazzi = echoShow5Paparazzi()

    @Test
    fun quickMenuDay() {
        val bg = Fixtures.background("lake-mcdonald-alpenglow")
        paparazzi.snapshot {
            NightstandTheme {
                Box(Modifier.fillMaxSize()) {
                    ClockScreen(
                        ClockUiState(Fixtures.time12(7, 15), "Tuesday, November 24", "Wed 6:30 AM", Fixtures.forecast),
                        bg, onTap = {},
                    )
                    QuickMenu(QuickMenuUiState("7:15 AM · Tuesday", "Wed 6:30 AM", night = false), QuickMenuActions())
                }
            }
        }
    }

    @Test
    fun quickMenuNight() = paparazzi.snapshot {
        NightstandTheme { QuickMenu(QuickMenuUiState("2:38 AM · Wednesday", "Wed 6:30 AM", night = true), QuickMenuActions()) }
    }

    @Test
    fun quickMenuDayNoAlarm() = paparazzi.snapshot {
        NightstandTheme {
            Box(Modifier.fillMaxSize()) {
                ClockScreen(ClockUiState(Fixtures.time24(19, 5), "Tuesday, November 24"), Fixtures.background("alpine-ridge-sunset"), onTap = {})
                QuickMenu(QuickMenuUiState("19:05 · Tuesday", null, night = false, closesInSeconds = 4), QuickMenuActions())
            }
        }
    }

    @Test
    fun ringing() {
        val bg = Fixtures.background("kearsarge-pinnacles-stars")
        paparazzi.snapshot {
            NightstandTheme { RingingScreen(RingingUiState("Work days · Blippy Trance", Fixtures.time12(6, 30), 9), bg, {}, {}) }
        }
    }

    /** Nothing darkens the picture, so the text and buttons must read on a bright one too. */
    @Test
    fun ringingBrightPicture() {
        val bg = Fixtures.background("maldives-beach")
        paparazzi.snapshot {
            NightstandTheme { RingingScreen(RingingUiState("Work days · Blippy Trance", Fixtures.time12(6, 30), 9), bg, {}, {}) }
        }
    }

    /** On a holiday the ringing screen keeps its own centered layout over the painting. */
    @Test
    fun ringingHoliday() {
        val bg = Fixtures.background(Holiday.ALL_SAINTS)
        paparazzi.snapshot {
            NightstandTheme { RingingScreen(RingingUiState("Work days · Blippy Trance", Fixtures.time12(6, 30), 9), bg, {}, {}) }
        }
    }

    @Test
    fun ringingSnoozed() {
        val bg = Fixtures.background("kearsarge-pinnacles-stars")
        paparazzi.snapshot {
            NightstandTheme {
                RingingScreen(RingingUiState("Work days · Blippy Trance", Fixtures.time12(6, 34), 9, snoozedUntil = "6:39 AM"), bg, {}, {})
            }
        }
    }

    @Test
    fun weatherIconGallery() = paparazzi.snapshot {
        NightstandTheme {
            Column(Modifier.fillMaxSize().background(Color(0xFF3A4A6A)).padding(16.dp)) {
                WeatherIcon.entries.chunked(7).forEach { row ->
                    Row { row.forEach { Box(Modifier.padding(6.dp)) { WeatherIconView(it, 80.dp) } } }
                }
                Row { WeatherIcon.entries.take(7).forEach { Box(Modifier.padding(6.dp)) { WeatherIconView(it, 36.dp) } } }
            }
        }
    }
}
