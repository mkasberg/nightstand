package com.mkasberg.nightstand.ui

import androidx.compose.ui.graphics.painter.Painter
import com.mkasberg.nightstand.model.BackgroundRotation
import com.mkasberg.nightstand.model.BackgroundSource
import com.mkasberg.nightstand.model.MenuAccent
import com.mkasberg.nightstand.model.NightOutline
import com.mkasberg.nightstand.model.Settings
import com.mkasberg.nightstand.model.WeatherLocation
import com.mkasberg.nightstand.testing.Fixtures
import com.mkasberg.nightstand.testing.echoShow5Paparazzi
import com.mkasberg.nightstand.ui.settings.CreditsScreen
import com.mkasberg.nightstand.ui.settings.SearchStatus
import com.mkasberg.nightstand.ui.settings.SettingsActions
import com.mkasberg.nightstand.ui.settings.SettingsNav
import com.mkasberg.nightstand.ui.settings.SettingsScreen
import com.mkasberg.nightstand.ui.settings.SettingsSection
import com.mkasberg.nightstand.ui.settings.SettingsUiState
import com.mkasberg.nightstand.ui.settings.WeatherSearchUi
import com.mkasberg.nightstand.ui.theme.NightstandTheme
import com.mkasberg.nightstand.weather.Place
import org.junit.Rule
import org.junit.Test

class SettingsScreenshotTest {
    @get:Rule
    val paparazzi = echoShow5Paparazzi()

    private val denver = Place("Denver", "Colorado", 39.7392, -104.9847, listOf("80201", "80202"))
    private val places = listOf(
        denver,
        Place("Denver", "Pennsylvania", 40.2323, -76.1405),
        Place("Denver", "Iowa", 42.6677, -92.3382),
        Place("Denver City", "Texas", 32.9648, -102.8329),
    )

    private val thumbs = HashMap<String, Painter>()

    private fun show(section: SettingsSection, state: SettingsUiState) {
        BUNDLED.forEach { thumbs[it] = Fixtures.background(it) }
        paparazzi.snapshot {
            NightstandTheme(state.settings.menuAccent) {
                SettingsScreen(section, state, SettingsActions(), SettingsNav(), { thumbs[it] })
            }
        }
    }

    private val base = Settings(weatherLocation = WeatherLocation("Denver", "Colorado", 39.7392, -104.9847))

    @Test
    fun alarmsSection() = show(SettingsSection.ALARMS, SettingsUiState(base))

    @Test
    fun clockAndNight() = show(SettingsSection.CLOCK, SettingsUiState(base.copy(nightStartMinute = 22 * 60 + 30)))

    @Test
    fun clockAndNightBluePurpleVariants() = show(
        SettingsSection.CLOCK,
        SettingsUiState(Settings(menuAccent = MenuAccent.PURPLE, use24Hour = true, nightOutline = NightOutline.BRIGHT, nightStartMinute = 20 * 60 + 45)),
    )

    @Test
    fun weatherSearchResults() = show(
        SettingsSection.WEATHER,
        SettingsUiState(base, WeatherSearchUi("Denver", places, SearchStatus.DONE)),
    )

    @Test
    fun weatherEmptyBlue() = show(SettingsSection.WEATHER, SettingsUiState(Settings(menuAccent = MenuAccent.BLUE)))

    @Test
    fun backgrounds() = show(
        SettingsSection.BACKGROUNDS, SettingsUiState(base.copy(rotation = BackgroundRotation.NEVER, darkenOverlay = 0.3f)),
    )

    @Test
    fun backgroundsDeviceFolderDaily() = show(
        SettingsSection.BACKGROUNDS,
        SettingsUiState(
            base.copy(
                background = BackgroundSource.DeviceFolder("content://com.android.externalstorage.documents/tree/primary%3APictures%2FNightstand"),
                rotation = BackgroundRotation.DAILY, menuAccent = MenuAccent.BLUE,
            ),
        ),
    )

    @Test
    fun sounds() = show(SettingsSection.SOUNDS, SettingsUiState(base, previewingSoundId = "bit-quest"))

    @Test
    fun credits() = paparazzi.snapshot {
        NightstandTheme(MenuAccent.AMBER) { CreditsScreen(SettingsSection.BACKGROUNDS, SettingsNav(), onBack = {}) }
    }

    private companion object {
        val BUNDLED = com.mkasberg.nightstand.background.BUNDLED_BACKGROUNDS
    }
}
