package com.mkasberg.nightstand.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.mkasberg.nightstand.model.MenuAccent
import androidx.compose.ui.text.TextStyle

@Composable
fun NightstandTheme(
    accent: MenuAccent = MenuAccent.AMBER,
    content: @Composable () -> Unit,
) {
    val accentColors = accent.colors()
    val colors = darkColorScheme(
        primary = accentColors.accent,
        onPrimary = accentColors.ink,
        background = NsBackground,
        onBackground = NsInk,
        surface = NsSurface,
        onSurface = NsInk,
        surfaceVariant = NsSurface2,
        onSurfaceVariant = NsMuted,
        outline = NsLine,
    )
    val base = Typography()
    val typography = Typography(
        displayLarge = base.displayLarge.copy(fontFamily = OutfitFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = OutfitFamily),
        titleLarge = base.titleLarge.copy(fontFamily = OutfitFamily),
        bodyLarge = TextStyle.Default.merge(base.bodyLarge),
    )
    CompositionLocalProvider(LocalAccent provides accentColors) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}
