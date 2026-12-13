package com.mkasberg.nightstand.ui.nav

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mkasberg.nightstand.AppContainer
import com.mkasberg.nightstand.alarm.AlarmTakeover
import com.mkasberg.nightstand.model.Settings
import com.mkasberg.nightstand.ui.alarms.AlarmEditorScreen
import com.mkasberg.nightstand.ui.alarms.AlarmEditorViewModel
import com.mkasberg.nightstand.ui.alarms.AlarmsScreen
import com.mkasberg.nightstand.ui.alarms.AlarmsViewModel
import com.mkasberg.nightstand.ui.clock.ClockScreen
import com.mkasberg.nightstand.ui.clock.ClockViewModel
import com.mkasberg.nightstand.ui.containerViewModel
import com.mkasberg.nightstand.ui.menu.QuickMenu
import com.mkasberg.nightstand.ui.menu.QuickMenuActions
import com.mkasberg.nightstand.ui.rememberBackgroundPainter
import com.mkasberg.nightstand.ui.rememberBundledPainter
import com.mkasberg.nightstand.ui.ringing.RingingScreen
import com.mkasberg.nightstand.ui.ringing.RingingViewModel
import com.mkasberg.nightstand.ui.settings.CreditsScreen
import com.mkasberg.nightstand.ui.settings.SettingsActions
import com.mkasberg.nightstand.ui.settings.SettingsNav
import com.mkasberg.nightstand.ui.settings.SettingsScreen
import com.mkasberg.nightstand.ui.settings.SettingsSection
import com.mkasberg.nightstand.ui.settings.SettingsViewModel
import com.mkasberg.nightstand.ui.theme.NightstandTheme

/** Where the user is. State-based navigation: no navigation library. */
sealed interface Route {
    data object Clock : Route
    data object Alarms : Route
    /** [token] makes every visit a fresh editor ViewModel. */
    data class AlarmEdit(val alarmId: String?, val token: Long = System.nanoTime()) : Route
    data class Settings(val section: SettingsSection) : Route
    /** Credits for bundled pictures, sounds and font, opened from (and returning to) [from]. */
    data class Credits(val from: SettingsSection) : Route
}

/** Hooks into the Android system, supplied by the activity; the defaults do nothing. */
class SystemActions(
    val onOtherApps: () -> Unit = {},
    /** Opens the system folder picker (OpenDocumentTree); calls back with the persisted tree URI. */
    val onPickFolder: (onPicked: (String) -> Unit) -> Unit = {},
    /** Opens the audio file picker; calls back with the persisted content URI. */
    val onPickSoundFile: (onPicked: (String) -> Unit) -> Unit = {},
    /** Plays about 5 seconds of the bundled sound with this id, or stops it when it is already playing. */
    val onPreviewSound: (String) -> Unit = {},
    /** Stops any sound preview (leaving the Sounds screen). */
    val onStopPreview: () -> Unit = {},
)

/**
 * Hosts all screens. When [alarm] is set (an alarm rings or is snoozed) the ringing screen takes over. [onClockScreen] reports
 * whether the clock (with its quick menu) is what is showing, which decides the window brightness.
 * [clockViewModel] lets the activity share the clock's ViewModel; by default the screens create it.
 */
@Composable
fun NightstandApp(
    container: AppContainer,
    system: SystemActions,
    alarm: AlarmTakeover? = null,
    clockViewModel: ClockViewModel? = null,
    onClockScreen: (Boolean) -> Unit = {},
) {
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = Settings())
    var route by remember { mutableStateOf<Route>(Route.Clock) }
    val alarmId = alarm?.alarmId
    LaunchedEffect(route, alarmId) { onClockScreen(route == Route.Clock && alarmId == null) }

    NightstandTheme(settings.menuAccent) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (alarmId != null) {
                RingingRoute(container, alarmId, clockViewModel)
            } else {
                BackHandler(enabled = route != Route.Clock) {
                    route = when (val r = route) {
                        is Route.AlarmEdit -> Route.Alarms
                        is Route.Credits -> Route.Settings(r.from)
                        else -> Route.Clock
                    }
                }
                val nav = SettingsNav(
                    onSelectSection = { s -> route = Route.Settings(s) },
                    onBackToClock = { route = Route.Clock },
                    onOtherApps = system.onOtherApps,
                )
                when (val r = route) {
                    Route.Clock -> ClockRoute(
                        container, system, clockViewModel,
                        onAlarms = { route = Route.Alarms },
                        onSettings = { route = Route.Settings(SettingsSection.CLOCK) },
                    )
                    Route.Alarms -> {
                        val vm = containerViewModel(container) { AlarmsViewModel(it) }
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        AlarmsScreen(
                            state, nav,
                            onAdd = { route = Route.AlarmEdit(null) },
                            onEdit = { route = Route.AlarmEdit(it) },
                            onToggle = vm::setEnabled,
                            onAlarmSettings = { route = Route.Settings(SettingsSection.ALARMS) },
                        )
                    }
                    is Route.AlarmEdit -> {
                        val vm = containerViewModel(container, key = "editor-${r.token}") { AlarmEditorViewModel(it, r.alarmId) }
                        val state by vm.state.collectAsStateWithLifecycle()
                        state?.let { s ->
                            AlarmEditorScreen(
                                s, vm::onChange, nav,
                                onSave = { vm.save { route = Route.Alarms } },
                                onCancel = { route = Route.Alarms },
                                onDelete = { vm.delete { route = Route.Alarms } },
                                onPickDeviceFile = { system.onPickSoundFile(vm::onDeviceFilePicked) },
                            )
                        }
                    }
                    is Route.Settings -> {
                        val vm = containerViewModel(container) { SettingsViewModel(it) }
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        DisposableEffect(Unit) { onDispose { system.onStopPreview() } }
                        SettingsScreen(
                            section = r.section,
                            state = state,
                            actions = SettingsActions(
                                onSettings = vm::onSettings,
                                onQuery = vm::onQuery,
                                onSelectPlace = vm::onSelectPlace,
                                onClearLocation = vm::onClearLocation,
                                onPickFolder = { system.onPickFolder(vm::onFolderPicked) },
                                onPreviewSound = system.onPreviewSound,
                                onOpenAlarmList = { route = Route.Alarms },
                                onOpenCredits = { from -> route = Route.Credits(from) },
                            ),
                            nav = SettingsNav(
                                onSelectSection = { s -> route = Route.Settings(s) },
                                onBackToClock = { route = Route.Clock },
                                onOtherApps = system.onOtherApps,
                            ),
                            thumbnail = { name -> rememberBundledPainter(name) },
                        )
                    }
                    is Route.Credits -> CreditsScreen(r.from, nav, onBack = { route = Route.Settings(r.from) })
                }
            }
        }
    }
}

@Composable
private fun ClockRoute(
    container: AppContainer,
    system: SystemActions,
    shared: ClockViewModel?,
    onAlarms: () -> Unit,
    onSettings: () -> Unit,
) {
    val vm = shared ?: containerViewModel(container) { ClockViewModel(it) }
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val menu by vm.menu.collectAsStateWithLifecycle()
    val bg by vm.background.collectAsStateWithLifecycle()
    val painter = rememberBackgroundPainter(bg)
    val state = ui ?: return
    Box(Modifier.fillMaxSize()) {
        ClockScreen(state, painter, onTap = vm::openMenu, onSwipe = vm::cycleBackground, onEndSunrise = vm::endSunrise)
        menu?.let { m ->
            QuickMenu(
                m,
                QuickMenuActions(
                    onDismissNext = vm::dismissNext,
                    onToggleNight = vm::toggleNightMode,
                    onAlarms = { vm.closeMenu(); onAlarms() },
                    onSettings = { vm.closeMenu(); onSettings() },
                    onOtherApps = { vm.closeMenu(); system.onOtherApps() },
                    onClose = vm::closeMenu,
                    onInteraction = vm::onMenuInteraction,
                ),
            )
        }
    }
}

@Composable
private fun RingingRoute(container: AppContainer, alarmId: String, shared: ClockViewModel?) {
    val vm = containerViewModel(container, key = "ringing-$alarmId") { RingingViewModel(it, alarmId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val bgVm = shared ?: containerViewModel(container) { ClockViewModel(it) }
    val bg by bgVm.background.collectAsStateWithLifecycle()
    val painter = rememberBackgroundPainter(bg)
    state?.let {
        RingingScreen(
            it, painter,
            onSnooze = { container.alarmController.snooze(alarmId) },
            onDismiss = { container.alarmController.dismiss(alarmId) },
        )
    }
}
