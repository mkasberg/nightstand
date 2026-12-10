package com.mkasberg.nightstand.ui.menu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import com.mkasberg.nightstand.ui.components.NsIcon
import com.mkasberg.nightstand.ui.components.NsIconView
import com.mkasberg.nightstand.ui.theme.pd
import com.mkasberg.nightstand.ui.theme.ps

/** What the quick menu shows. */
@Immutable
data class QuickMenuUiState(
    /** "7:15 AM · Tuesday". */
    val title: String,
    /** The next alarm's day and time ("Wed 6:30 AM"), or null when there is none (button disabled). */
    val dismissNextLabel: String?,
    /** In night mode the menu is black with white text and dim red icons and outlines, and offers "Day mode now". */
    val night: Boolean,
    val closesInSeconds: Int = 10,
)

/** Callbacks of the quick menu. [onInteraction] fires on any touch so the auto-close timer can restart. */
@Immutable
class QuickMenuActions(
    val onDismissNext: () -> Unit = {},
    val onToggleNight: () -> Unit = {},
    val onAlarms: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onOtherApps: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onInteraction: () -> Unit = {},
)

private val NightRed = Color(0xFF7A1A1A)
private val NightRedLine = Color(0xFF3A0A0A)

/** Opaque, so the big clock digits behind the veil do not show through the tiles. */
private val DayTile = Color(0xFF221D2A)

/** Observes every pointer event without consuming it. */
fun Modifier.onAnyTouch(callback: () -> Unit): Modifier = pointerInput(callback) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
            callback()
        }
    }
}

@Composable
fun QuickMenu(state: QuickMenuUiState, actions: QuickMenuActions, modifier: Modifier = Modifier) {
    val night = state.night
    Box(
        modifier
            .fillMaxSize()
            .background(if (night) Color.Black else Color(0xFF08060C).copy(alpha = 0.96f))
            .onAnyTouch(actions.onInteraction)
            // Swallow taps on the empty veil so they do not reach the clock underneath.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
    ) {
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.pd),
        ) {
            Text(
                state.title,
                Modifier.alpha(if (night) 1f else 0.85f),
                style = TextStyle(color = Color.White, fontSize = 20.ps, fontWeight = FontWeight.Medium),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.pd)) {
                Tile(
                    NsIcon.BELL, "Dismiss next", night, actions.onDismissNext,
                    enabled = state.dismissNextLabel != null,
                    sub = state.dismissNextLabel ?: "No alarm",
                )
                if (night) Tile(NsIcon.SUNRISE, "Day mode now", true, actions.onToggleNight)
                else Tile(NsIcon.MOON, "Night mode now", false, actions.onToggleNight)
                Tile(NsIcon.ALARM, "Alarms", night, actions.onAlarms)
                Tile(NsIcon.SLIDERS, "Settings", night, actions.onSettings)
                Tile(NsIcon.APPS, "Other apps", night, actions.onOtherApps)
            }
            Text(
                "Closes in ${state.closesInSeconds} seconds",
                Modifier.alpha(if (night) 1f else 0.65f),
                style = TextStyle(color = Color.White, fontSize = 14.ps),
            )
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.pd, end = 12.pd)
                .size(48.dp)
                .clip(CircleShape)
                .then(if (night) Modifier.border(1.dp, NightRedLine, CircleShape) else Modifier.background(Color.White.copy(alpha = 0.1f)))
                .clickable(role = Role.Button, onClick = actions.onClose),
            contentAlignment = Alignment.Center,
        ) { NsIconView(NsIcon.CLOSE, if (night) NightRed else Color.White, size = 22.dp) }
    }
}

@Composable
private fun Tile(
    icon: NsIcon,
    label: String,
    night: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    sub: String? = null,
) {
    val fg = Color.White
    val iconColor = if (night) NightRed else Color(0xFFFFD9B0)
    val shape = RoundedCornerShape(22.pd)
    Column(
        Modifier
            .width(158.pd)
            .height(150.pd)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(if (night) Color.Transparent else DayTile)
            .border(BorderStroke(1.dp, if (night) NightRedLine else Color.White.copy(alpha = 0.16f)), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.pd),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NsIconView(icon, iconColor, size = 40.pd)
        Text(
            label,
            Modifier.padding(top = 14.pd),
            style = TextStyle(color = fg, fontSize = 18.ps, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
            maxLines = 1,
        )
        if (sub != null) {
            Text(
                sub,
                Modifier.padding(top = 4.pd).alpha(0.7f),
                style = TextStyle(color = fg, fontSize = 13.ps, textAlign = TextAlign.Center),
                maxLines = 1,
            )
        }
    }
}
