package com.mkasberg.nightstand.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mkasberg.nightstand.background.BUNDLED_BACKGROUNDS
import com.mkasberg.nightstand.model.BackgroundRotation
import com.mkasberg.nightstand.model.BackgroundSource
import com.mkasberg.nightstand.model.MenuAccent
import com.mkasberg.nightstand.model.NightOutline
import com.mkasberg.nightstand.model.Settings
import com.mkasberg.nightstand.model.TemperatureUnit
import com.mkasberg.nightstand.sound.BundledSound
import com.mkasberg.nightstand.sound.BundledSounds
import com.mkasberg.nightstand.ui.alarms.AccentSlider
import com.mkasberg.nightstand.ui.components.GroupLabel
import com.mkasberg.nightstand.ui.components.MinTouch
import com.mkasberg.nightstand.ui.components.NsButton
import com.mkasberg.nightstand.ui.components.NsCard
import com.mkasberg.nightstand.ui.components.NsIcon
import com.mkasberg.nightstand.ui.components.NsIconView
import com.mkasberg.nightstand.ui.components.NsRow
import com.mkasberg.nightstand.ui.components.NsSegmented
import com.mkasberg.nightstand.ui.components.NsStepper
import com.mkasberg.nightstand.ui.components.NsSwitch
import com.mkasberg.nightstand.ui.components.NsText
import com.mkasberg.nightstand.ui.components.ScrollBody
import com.mkasberg.nightstand.ui.components.SettingsFrame
import com.mkasberg.nightstand.ui.components.ValueWithChevron
import com.mkasberg.nightstand.ui.theme.AccentAmber
import com.mkasberg.nightstand.ui.theme.AccentBlue
import com.mkasberg.nightstand.ui.theme.AccentPurple
import com.mkasberg.nightstand.ui.theme.LocalAccent
import com.mkasberg.nightstand.ui.theme.NsDim
import com.mkasberg.nightstand.ui.theme.NsInk
import com.mkasberg.nightstand.ui.theme.NsMuted
import com.mkasberg.nightstand.ui.theme.NsSurface
import com.mkasberg.nightstand.ui.theme.NsSurface3
import com.mkasberg.nightstand.ui.theme.OutfitFamily
import com.mkasberg.nightstand.ui.theme.pd
import com.mkasberg.nightstand.ui.theme.ps
import com.mkasberg.nightstand.weather.Place
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** Progress of the weather place search. */
enum class SearchStatus { IDLE, SEARCHING, DONE, FAILED }

@Immutable
data class WeatherSearchUi(
    val query: String = "",
    val results: List<Place> = emptyList(),
    val status: SearchStatus = SearchStatus.IDLE,
)

@Immutable
data class SettingsUiState(
    val settings: Settings,
    val search: WeatherSearchUi = WeatherSearchUi(),
    val sounds: List<BundledSound> = BundledSounds.all,
    /** Id of the bundled sound being previewed, if any. */
    val previewingSoundId: String? = null,
    val use24HourPreview: Boolean = settings.use24Hour,
)

/** Everything the settings screens can ask for. The system layer supplies the folder picker and sound preview. */
@Immutable
class SettingsActions(
    val onSettings: ((Settings) -> Settings) -> Unit = {},
    val onQuery: (String) -> Unit = {},
    val onSelectPlace: (Place) -> Unit = {},
    val onClearLocation: () -> Unit = {},
    /** Open the system folder picker (SAF) and store the chosen tree as BackgroundSource.DeviceFolder. */
    val onPickFolder: () -> Unit = {},
    /** Play (or stop, when already previewing) the bundled sound with this id. */
    val onPreviewSound: (String) -> Unit = {},
    val onOpenAlarmList: () -> Unit = {},
    /** Open the Credits screen (photos, music and font), coming from the given section. */
    val onOpenCredits: (SettingsSection) -> Unit = {},
)

/** Settings screens other than the alarm list: one composable, the section picks the body. */
@Composable
fun SettingsScreen(
    section: SettingsSection,
    state: SettingsUiState,
    actions: SettingsActions,
    nav: SettingsNav,
    thumbnail: @Composable (String) -> Painter?,
    modifier: Modifier = Modifier,
) {
    SettingsFrame(
        current = section,
        title = section.title,
        onSelectSection = nav.onSelectSection,
        onBackToClock = nav.onBackToClock,
        onOtherApps = nav.onOtherApps,
        modifier = modifier,
        actions = {
            if (section == SettingsSection.BACKGROUNDS) {
                NsButton("Device folder…", actions.onPickFolder, primary = false, icon = NsIcon.FOLDER)
            }
        },
    ) {
        when (section) {
            SettingsSection.ALARMS -> AlarmSettings(state.settings, actions)
            SettingsSection.CLOCK -> ClockSettings(state.settings, actions)
            SettingsSection.WEATHER -> WeatherSettings(state, actions)
            SettingsSection.BACKGROUNDS -> BackgroundSettings(state.settings, actions, thumbnail)
            SettingsSection.SOUNDS -> SoundSettings(state, actions)
        }
    }
}

@Composable
private fun SliderRow(
    title: String,
    subtitle: String?,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    label: String,
    onChange: (Float) -> Unit,
    divider: Boolean = true,
    steps: Int = 0,
    sliderWidth: Int = 200,
) {
    NsRow(title, subtitle = subtitle, divider = divider) {
        AccentSlider(value, onChange, range, Modifier.width(sliderWidth.dp), steps = steps)
        NsText(label, Modifier.width(48.dp), size = 14.0, weight = FontWeight.SemiBold, textAlign = TextAlign.End, maxLines = 1)
    }
}

@Composable
private fun AlarmSettings(s: Settings, a: SettingsActions) {
    ScrollBody {
        NsCard {
            NsRow("Alarms", subtitle = "Add, edit, switch on or off", divider = false, onClick = a.onOpenAlarmList) {
                ValueWithChevron("Manage")
            }
        }
        Box(Modifier.height(16.pd))
        GroupLabel("All alarms")
        NsCard {
            SliderRow(
                "Alarm volume", "One volume for every alarm", s.alarmVolume, 0.05f..1f, "${(s.alarmVolume * 100).toInt()}%",
                { a.onSettings { cur -> cur.copy(alarmVolume = (it * 20).toInt() / 20f) } }, divider = false, sliderWidth = 260,
            )
            NsRow("Fade-in", subtitle = "Sound alarms start quiet and rise to full volume") {
                NsStepper(
                    "${s.fadeInSeconds} s",
                    { a.onSettings { cur -> cur.copy(fadeInSeconds = (cur.fadeInSeconds - 10).coerceAtLeast(0)) } },
                    { a.onSettings { cur -> cur.copy(fadeInSeconds = (cur.fadeInSeconds + 10).coerceAtMost(300)) } },
                    minusEnabled = s.fadeInSeconds > 0, plusEnabled = s.fadeInSeconds < 300,
                )
            }
            NsRow("Snooze length") {
                NsStepper(
                    "${s.snoozeMinutes} min",
                    { a.onSettings { cur -> cur.copy(snoozeMinutes = (cur.snoozeMinutes - 1).coerceAtLeast(1)) } },
                    { a.onSettings { cur -> cur.copy(snoozeMinutes = (cur.snoozeMinutes + 1).coerceAtMost(30)) } },
                    minusEnabled = s.snoozeMinutes > 1, plusEnabled = s.snoozeMinutes < 30,
                )
            }
        }
    }
}

private val TimeLabel = DateTimeFormatter.ofPattern("h:mm a")

private fun minuteOfDayLabel(minute: Int, use24Hour: Boolean): String {
    val t = LocalTime.of(minute / 60, minute % 60)
    return if (use24Hour) "%d:%02d".format(t.hour, t.minute) else t.format(TimeLabel)
}

@Composable
private fun ClockSettings(s: Settings, a: SettingsActions) {
    val hasLocation = s.weatherLocation != null
    Row(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 26.pd, vertical = 14.pd),
        horizontalArrangement = Arrangement.spacedBy(20.pd),
    ) {
        Column(Modifier.weight(1f)) {
            GroupLabel("Clock")
            NsCard {
                NsRow("Time format", divider = false) {
                    NsSegmented(listOf(false to "12-hour", true to "24-hour"), s.use24Hour, { a.onSettings { cur -> cur.copy(use24Hour = it) } })
                }
                NsRow("Show next alarm") { NsSwitch(s.showNextAlarm, { a.onSettings { cur -> cur.copy(showNextAlarm = it) } }) }
                NsRow("Menu accent", subtitle = "Settings screens only") {
                    Row {
                        listOf(
                            MenuAccent.AMBER to AccentAmber, MenuAccent.BLUE to AccentBlue, MenuAccent.PURPLE to AccentPurple,
                        ).forEach { (accent, color) ->
                            val on = s.menuAccent == accent
                            Box(
                                Modifier.size(MinTouch).clip(CircleShape).clickable(role = Role.RadioButton) { a.onSettings { cur -> cur.copy(menuAccent = accent) } },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier.size(32.dp).clip(CircleShape).background(color)
                                        .then(if (on) Modifier.border(3.dp, NsInk, CircleShape) else Modifier),
                                )
                            }
                        }
                    }
                }
                SliderRow(
                    "Brightness", "Without light sensor", s.fallbackBrightness, 0.05f..1f,
                    "${(s.fallbackBrightness * 100).toInt()}%", { a.onSettings { cur -> cur.copy(fallbackBrightness = (it * 20).toInt() / 20f) } },
                    sliderWidth = 80,
                )
            }
        }
        Column(Modifier.weight(1f)) {
            GroupLabel("Night mode")
            NsCard {
                NsRow("Outline", subtitle = "Dim red, 3 levels", divider = false) {
                    Row {
                        NightOutline.entries.forEach { level ->
                            OutlineSwatch(level, s.nightOutline == level) { a.onSettings { cur -> cur.copy(nightOutline = level) } }
                        }
                    }
                }
                NsRow(
                    "Sunset offset",
                    subtitle = if (hasLocation) "After sunset" else "Needs a location",
                ) {
                    NsStepper(
                        offsetLabel(s.sunsetOffsetMinutes),
                        { a.onSettings { cur -> cur.copy(sunsetOffsetMinutes = (cur.sunsetOffsetMinutes - 5).coerceAtLeast(-180)) } },
                        { a.onSettings { cur -> cur.copy(sunsetOffsetMinutes = (cur.sunsetOffsetMinutes + 5).coerceAtMost(180)) } },
                    )
                }
                NsRow("Night starts", subtitle = "Fixed, without sunset") {
                    NsStepper(
                        minuteOfDayLabel(s.fixedNightStartMinute, s.use24Hour),
                        { a.onSettings { cur -> cur.copy(fixedNightStartMinute = Math.floorMod(cur.fixedNightStartMinute - 15, 1440)) } },
                        { a.onSettings { cur -> cur.copy(fixedNightStartMinute = Math.floorMod(cur.fixedNightStartMinute + 15, 1440)) } },
                    )
                }
                NsRow("Night ends", subtitle = "If no alarm") {
                    NsStepper(
                        minuteOfDayLabel(s.fixedNightEndMinute, s.use24Hour),
                        { a.onSettings { cur -> cur.copy(fixedNightEndMinute = Math.floorMod(cur.fixedNightEndMinute - 15, 1440)) } },
                        { a.onSettings { cur -> cur.copy(fixedNightEndMinute = Math.floorMod(cur.fixedNightEndMinute + 15, 1440)) } },
                    )
                }
            }
        }
    }
}

private fun offsetLabel(minutes: Int): String = when {
    minutes == 0 -> "0 min"
    minutes > 0 -> "+$minutes min"
    else -> "−${abs(minutes)} min"
}

@Composable
private fun OutlineSwatch(level: NightOutline, selected: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Box(
        Modifier.size(MinTouch).clip(CircleShape).clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(Color.Black)
                .border(2.dp, if (selected) accent.accent else NsSurface3, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "8",
                style = TextStyle(
                    color = Color(level.argb), fontFamily = OutfitFamily, fontWeight = FontWeight.Bold, fontSize = 20.ps,
                    drawStyle = Stroke(width = 1.5f, join = StrokeJoin.Round),
                ),
            )
        }
    }
}

@Composable
private fun WeatherSettings(state: SettingsUiState, a: SettingsActions) {
    val s = state.settings
    val accent = LocalAccent.current
    Row(
        Modifier.fillMaxSize().padding(horizontal = 26.pd, vertical = 14.pd),
        horizontalArrangement = Arrangement.spacedBy(20.pd),
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.pd)).background(NsSurface)
                    .border(2.dp, accent.accent, RoundedCornerShape(14.pd)).padding(horizontal = 14.pd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.pd),
            ) {
                NsIconView(NsIcon.SEARCH, NsMuted, size = 20.dp)
                Box(Modifier.weight(1f)) {
                    if (state.search.query.isEmpty()) NsText("City or ZIP code", size = 17.0, color = NsDim)
                    BasicTextField(
                        value = state.search.query,
                        onValueChange = a.onQuery,
                        singleLine = true,
                        textStyle = TextStyle(color = NsInk, fontSize = 17.ps),
                        cursorBrush = SolidColor(accent.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Box(Modifier.height(12.pd))
            when {
                state.search.status == SearchStatus.SEARCHING -> NsText("Searching…", Modifier.padding(4.pd), size = 14.0, color = NsMuted)
                state.search.status == SearchStatus.FAILED ->
                    NsText("Search failed. Check the internet connection and try again.", Modifier.padding(4.pd), size = 14.0, color = NsMuted)
                state.search.status == SearchStatus.DONE && state.search.results.isEmpty() ->
                    NsText("No US places found.", Modifier.padding(4.pd), size = 14.0, color = NsMuted)
                state.search.results.isNotEmpty() -> NsCard {
                    state.search.results.forEachIndexed { i, p ->
                        val on = s.weatherLocation?.let { it.lat == p.lat && it.lon == p.lon } == true
                        NsRow(
                            title = p.toLocation().displayName,
                            subtitle = placeDetail(p),
                            divider = i > 0,
                            onClick = { a.onSelectPlace(p) },
                            titleColor = if (on) accent.accent else NsInk,
                        ) { if (on) NsIconView(NsIcon.CHECK, accent.accent, size = 20.dp) }
                    }
                }
                else -> NsText(
                    "Type a city or a ZIP code. Results come from Open-Meteo; the forecast comes from the National Weather Service.",
                    Modifier.padding(4.pd), size = 13.0, color = NsMuted,
                )
            }
        }
        Column(Modifier.width(270.pd)) {
            NsCard {
                NsRow("Location", subtitle = s.weatherLocation?.displayName ?: "Not set", divider = false) {
                    if (s.weatherLocation != null) NsButton("Clear", a.onClearLocation, primary = false)
                }
                NsRow("Units") {
                    NsSegmented(
                        listOf(TemperatureUnit.F to "°F", TemperatureUnit.C to "°C"), s.temperatureUnit,
                        { a.onSettings { cur -> cur.copy(temperatureUnit = it) } },
                    )
                }
                NsRow("Forecast", subtitle = "Refreshed every 30 minutes") {}
            }
            NsText(
                "Forecasts from the National Weather Service. US locations only. Without a forecast the weather is hidden.",
                Modifier.padding(start = 4.pd, top = 10.pd), size = 12.5, color = NsDim,
            )
        }
    }
}

private fun placeDetail(p: Place): String {
    val coords = "%.2f° %s, %.2f° %s".format(abs(p.lat), if (p.lat >= 0) "N" else "S", abs(p.lon), if (p.lon >= 0) "E" else "W")
    return listOfNotNull(p.postcodes.firstOrNull()?.let { "ZIP $it" }, coords).joinToString(" · ")
}

@Composable
private fun BackgroundSettings(s: Settings, a: SettingsActions, thumbnail: @Composable (String) -> Painter?) {
    val accent = LocalAccent.current
    Row(
        Modifier.fillMaxSize().padding(horizontal = 26.pd, vertical = 14.pd),
        horizontalArrangement = Arrangement.spacedBy(20.pd),
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val source = s.background
            NsText(
                when (source) {
                    is BackgroundSource.Bundled -> "Bundled pictures · ${BUNDLED_BACKGROUNDS.size}"
                    is BackgroundSource.DeviceFolder -> "Device folder · " + folderName(source.treeUri)
                },
                Modifier.padding(start = 4.pd, bottom = 10.pd), size = 13.0, color = NsMuted, maxLines = 1,
            )
            BUNDLED_BACKGROUNDS.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.pd), horizontalArrangement = Arrangement.spacedBy(12.pd)) {
                    row.forEach { name ->
                        // While the bundled set rotates daily no single picture is the choice; picking one stops rotating.
                        val on = s.rotation == BackgroundRotation.NEVER && (source as? BackgroundSource.Bundled)?.name == name
                        Column(
                            Modifier.weight(1f).clickable(role = Role.RadioButton) {
                                a.onSettings { cur -> cur.copy(background = BackgroundSource.Bundled(name), rotation = BackgroundRotation.NEVER) }
                            },
                        ) {
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(2f).clip(RoundedCornerShape(10.pd))
                                    .background(NsSurface3)
                                    .border(2.dp, if (on) accent.accent else Color.Transparent, RoundedCornerShape(10.pd)),
                            ) {
                                val painter = thumbnail(name)
                                if (painter != null) Image(painter, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                if (on) {
                                    Box(
                                        Modifier.align(Alignment.TopEnd).padding(6.pd).size(22.pd).clip(CircleShape).background(accent.accent),
                                        contentAlignment = Alignment.Center,
                                    ) { NsIconView(NsIcon.CHECK, accent.ink, size = 14.dp, strokeWidth = 3f) }
                                }
                            }
                            NsText(name, Modifier.padding(top = 4.pd), size = 12.0, color = NsMuted, maxLines = 1)
                        }
                    }
                    repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
            CreditsLink("Photo credits", { a.onOpenCredits(SettingsSection.BACKGROUNDS) })
        }
        Column(Modifier.width(260.pd)) {
            NsCard {
                NsRow("Rotate", divider = false) {
                    NsSegmented(
                        listOf(BackgroundRotation.NEVER to "Never", BackgroundRotation.DAILY to "Daily"), s.rotation,
                        { a.onSettings { cur -> cur.copy(rotation = it) } },
                    )
                }
                SliderRow(
                    "Darken", "Readability", s.darkenOverlay, 0f..0.8f, "${(s.darkenOverlay * 100).toInt()}%",
                    { a.onSettings { cur -> cur.copy(darkenOverlay = (it * 20).toInt() / 20f) } }, sliderWidth = 70,
                )
                NsRow("Holidays & birthdays", titleColor = NsMuted) {
                    Box(Modifier.clip(RoundedCornerShape(6.pd)).border(1.dp, NsSurface3, RoundedCornerShape(6.pd)).padding(horizontal = 8.pd, vertical = 3.pd)) {
                        Text("LATER", style = TextStyle(color = NsDim, fontSize = 11.ps, fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
    }
}

private fun folderName(treeUri: String): String =
    java.net.URLDecoder.decode(treeUri, "UTF-8").substringAfterLast(':').substringAfterLast('/').ifBlank { treeUri }

@Composable
private fun SoundSettings(state: SettingsUiState, a: SettingsActions) {
    val accent = LocalAccent.current
    ScrollBody {
        GroupLabel("Bundled alarm sounds")
        NsCard {
            state.sounds.forEachIndexed { i, sound ->
                val playing = state.previewingSoundId == sound.id
                NsRow(sound.displayName, divider = i > 0, onClick = { a.onPreviewSound(sound.id) }) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(if (playing) accent.accent else NsSurface3),
                        contentAlignment = Alignment.Center,
                    ) { NsIconView(if (playing) NsIcon.STOP else NsIcon.PLAY, if (playing) accent.ink else NsInk, size = 18.dp) }
                }
            }
        }
        NsText(
            "Each alarm picks its own sound in the alarm editor, where you can also choose any audio file on the device.",
            Modifier.padding(start = 4.pd, top = 10.pd), size = 12.5, color = NsDim,
        )
        CreditsLink("Music credits", { a.onOpenCredits(SettingsSection.SOUNDS) }, Modifier.padding(top = 6.pd))
    }
}
