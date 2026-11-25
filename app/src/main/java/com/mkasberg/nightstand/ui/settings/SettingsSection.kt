package com.mkasberg.nightstand.ui.settings

import com.mkasberg.nightstand.ui.components.NsIcon

/** The sections of the left rail of the settings screens. */
enum class SettingsSection(val title: String, val icon: NsIcon) {
    ALARMS("Alarms", NsIcon.ALARM),
    CLOCK("Clock & night", NsIcon.MOON),
    WEATHER("Weather", NsIcon.CLOUD),
    BACKGROUNDS("Backgrounds", NsIcon.IMAGE),
    SOUNDS("Sounds", NsIcon.MUSIC),
}

/** Navigation callbacks shared by every settings screen's rail. */
class SettingsNav(
    val onSelectSection: (SettingsSection) -> Unit = {},
    val onBackToClock: () -> Unit = {},
    val onOtherApps: () -> Unit = {},
)
