package com.mkasberg.nightstand.ui.ringing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mkasberg.nightstand.format.TimeText
import com.mkasberg.nightstand.ui.clock.ClockGlow
import com.mkasberg.nightstand.ui.clock.HaloText
import com.mkasberg.nightstand.ui.clock.OverlayButtonBg
import com.mkasberg.nightstand.ui.clock.OverlayButtonBorder
import com.mkasberg.nightstand.ui.clock.TextGlow
import com.mkasberg.nightstand.ui.clock.TimeLine
import com.mkasberg.nightstand.ui.clock.softScrim
import com.mkasberg.nightstand.ui.components.NsIcon
import com.mkasberg.nightstand.ui.components.NsIconView
import com.mkasberg.nightstand.ui.theme.OutfitFamily
import com.mkasberg.nightstand.ui.theme.pd
import com.mkasberg.nightstand.ui.theme.ps

/** Controls the ringing alarm; the app implements it with `AlarmRinger` (stop sound, schedule the snooze). */
interface AlarmController {
    /** Stop ringing and ring again after the snooze length. */
    fun snooze(alarmId: String)

    /** Stop ringing; the alarm counts as handled. */
    fun dismiss(alarmId: String)
}

/** Does nothing; for previews and tests. */
object NoOpAlarmController : AlarmController {
    override fun snooze(alarmId: String) = Unit
    override fun dismiss(alarmId: String) = Unit
}

@Immutable
data class RingingUiState(
    /** "Work days · Blippy Trance": the alarm label and what is playing. */
    val title: String,
    val time: TimeText,
    val snoozeMinutes: Int,
    /** "6:39 AM" while the alarm is snoozed until then; null while it rings. */
    val snoozedUntil: String? = null,
)

private val RingShadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1.5f), 4f)
private val DismissBg = Color(0xFFF2A65A)
private val DismissInk = Color(0xFF2A1606)

/**
 * The ringing screen, shown while an alarm rings and while it is snoozed. Snoozed, the Snooze button becomes
 * a card saying when it rings again, and Dismiss cancels the snooze. Ringing keeps its own colors; it does not
 * follow the menu accent.
 */
@Composable
fun RingingScreen(
    state: RingingUiState,
    background: Painter?,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().background(Color.Black)) {
        if (background != null) {
            Image(background, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1E2233), Color(0xFF3A2D3F)))))
        }
        // No full-screen darkening: like the clock, the picture keeps its full brightness (the alarm's sunrise
        // has just brought the screen up to it) and the text reads by its glow and a soft dark area behind it.
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 38.pd).softScrim(alpha = 0.3f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.pd)) {
                NsIconView(NsIcon.BELL, Color.White, size = 24.pd)
                HaloText(
                    state.title,
                    TextStyle(color = Color.White, fontSize = 24.ps, fontWeight = FontWeight.Medium, shadow = RingShadow),
                    TextGlow,
                    maxLines = 1,
                )
            }
            TimeLine(state.time, 150.0, Color.White, Modifier.padding(top = 6.pd), shadow = RingShadow, glow = ClockGlow, lineHeightEm = 0.9)
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 58.pd),
            horizontalArrangement = Arrangement.spacedBy(28.pd),
        ) {
            val snoozedUntil = state.snoozedUntil
            if (snoozedUntil == null) {
                BigButton(
                    "Snooze", "${state.snoozeMinutes} minutes", onSnooze,
                    bg = OverlayButtonBg, fg = Color.White, border = OverlayButtonBorder,
                )
            } else {
                // Not a button: snoozing again would only push the alarm later.
                BigButton("Snoozed", "Rings at $snoozedUntil", null, bg = Color.Black.copy(alpha = 0.59f), fg = Color.White, border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.22f)))
            }
            BigButton("Dismiss", "Stop alarm", onDismiss, bg = DismissBg, fg = DismissInk, border = null)
        }
        HaloText(
            if (state.snoozedUntil == null) "Volume buttons also snooze" else "Dismiss to cancel the snooze",
            TextStyle(color = Color.White.copy(alpha = 0.85f), fontSize = 18.ps, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, shadow = RingShadow),
            TextGlow,
            Modifier.align(Alignment.BottomCenter).padding(bottom = 18.pd),
        )
    }
}

@Composable
private fun BigButton(label: String, sub: String, onClick: (() -> Unit)?, bg: Color, fg: Color, border: BorderStroke?) {
    val shape = RoundedCornerShape(28.pd)
    Column(
        Modifier
            .width(360.pd)
            .height(118.pd)
            .clip(shape)
            .background(bg)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = TextStyle(color = fg, fontFamily = OutfitFamily, fontWeight = FontWeight.Bold, fontSize = 34.ps))
        Text(sub, Modifier.padding(top = 2.pd), style = TextStyle(color = fg.copy(alpha = 0.8f), fontSize = 22.ps, fontWeight = FontWeight.Medium))
    }
}
