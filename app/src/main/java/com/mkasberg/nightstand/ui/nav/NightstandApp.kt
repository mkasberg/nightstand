package com.mkasberg.nightstand.ui.nav

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mkasberg.nightstand.AppContainer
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
}

/** Hooks into the Android system that Phase 4 fills in; defaults do nothing. */
class SystemActions(
    val onOtherApps: () -> Unit = {},
    /** Phase 4: open the SAF folder picker (OpenDocumentTree) and pass the result to SettingsViewModel.onFolderPicked. */
    val onPickFolder: () -> Unit = {},
    /** Phase 4: open the audio file picker and pass the URI to AlarmEditorViewModel.onDeviceFilePicked. */
    val onPickSoundFile: () -> Unit = {},
    /** Phase 4: start or stop the sound preview player for a bundled sound id. */
    val onPreviewSound: (String) -> Unit = {},
)

/** Hosts all screens. When [ringingAlarmId] is set the ringing screen takes over (Phase 4 sets it from the alarm intent). */
@Composable
fun NightstandApp(
    container: AppContainer,
    system: SystemActions,
    ringingAlarmId: String? = null,
) {
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = Settings())
    var route by remember { mutableStateOf<Route>(Route.Clock) }

    NightstandTheme(settings.menuAccent) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (ringingAlarmId != null) {
                RingingRoute(container, ringingAlarmId)
            } else {
                BackHandler(enabled = route != Route.Clock) {
                    route = if (route is Route.AlarmEdit) Route.Alarms else Route.Clock
                }
                val nav = SettingsNav(
                    onSelectSection = { s -> route = Route.Settings(s) },
                    onBackToClock = { route = Route.Clock },
                    onOtherApps = system.onOtherApps,
                )
                when (val r = route) {
                    Route.Clock -> ClockRoute(
                        container, system,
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
                                onPickDeviceFile = system.onPickSoundFile,
                            )
                        }
                    }
                    is Route.Settings -> {
                        val vm = containerViewModel(container) { SettingsViewModel(it) }
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        SettingsScreen(
                            section = r.section,
                            state = state,
                            actions = SettingsActions(
                                onSettings = vm::onSettings,
                                onQuery = vm::onQuery,
                                onSelectPlace = vm::onSelectPlace,
                                onClearLocation = vm::onClearLocation,
                                onPickFolder = system.onPickFolder,
                                onPreviewSound = { vm.onPreviewSound(it); system.onPreviewSound(it) },
                                onOpenAlarmList = { route = Route.Alarms },
                            ),
                            nav = SettingsNav(
                                onSelectSection = { s -> route = Route.Settings(s) },
                                onBackToClock = { route = Route.Clock },
                                onOtherApps = system.onOtherApps,
                            ),
                            thumbnail = { name -> rememberBundledPainter(name) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockRoute(container: AppContainer, system: SystemActions, onAlarms: () -> Unit, onSettings: () -> Unit) {
    val vm = containerViewModel(container) { ClockViewModel(it) }
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val menu by vm.menu.collectAsStateWithLifecycle()
    val bg by vm.background.collectAsStateWithLifecycle()
    val painter = rememberBackgroundPainter(bg)
    val state = ui ?: return
    Box(Modifier.fillMaxSize()) {
        ClockScreen(state, painter, onTap = vm::openMenu)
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
private fun RingingRoute(container: AppContainer, alarmId: String) {
    val vm = containerViewModel(container, key = "ringing-$alarmId") { RingingViewModel(it, alarmId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val bgVm = containerViewModel(container) { ClockViewModel(it) }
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
