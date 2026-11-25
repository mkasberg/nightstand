package com.mkasberg.nightstand.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.mkasberg.nightstand.model.MenuAccent

/** The accent of the settings UI: the color, the ink on top of it, and a soft tint. */
@Immutable
data class AccentColors(val accent: Color, val ink: Color, val soft: Color)

fun MenuAccent.colors(): AccentColors = when (this) {
    MenuAccent.AMBER -> AccentColors(AccentAmber, Color(0xFF2A1606), AccentAmber.copy(alpha = 0.16f))
    MenuAccent.BLUE -> AccentColors(AccentBlue, Color(0xFF1A1B26), AccentBlue.copy(alpha = 0.16f))
    MenuAccent.PURPLE -> AccentColors(AccentPurple, Color(0xFF1A1B26), AccentPurple.copy(alpha = 0.16f))
}

val LocalAccent = staticCompositionLocalOf { MenuAccent.AMBER.colors() }
