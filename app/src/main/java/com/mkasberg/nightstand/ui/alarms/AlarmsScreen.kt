package com.mkasberg.nightstand.ui.alarms

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.ui.text.TextStyle
import com.mkasberg.nightstand.format.ClockFormat
import com.mkasberg.nightstand.format.TimeText
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.WakeMethod
import com.mkasberg.nightstand.sound.BundledSounds
import com.mkasberg.nightstand.ui.components.NsButton
import com.mkasberg.nightstand.ui.components.NsIcon
import com.mkasberg.nightstand.ui.components.NsIconView
import com.mkasberg.nightstand.ui.components.NsSwitch
import com.mkasberg.nightstand.ui.components.NsText
import com.mkasberg.nightstand.ui.components.ScrollBody
import com.mkasberg.nightstand.ui.components.SettingsFrame
import com.mkasberg.nightstand.ui.settings.SettingsNav
import com.mkasberg.nightstand.ui.settings.SettingsSection
import com.mkasberg.nightstand.ui.theme.LocalAccent
import com.mkasberg.nightstand.ui.theme.NsDim
import com.mkasberg.nightstand.ui.theme.NsInk
import com.mkasberg.nightstand.ui.theme.NsMuted
import com.mkasberg.nightstand.ui.theme.NsSurface
import com.mkasberg.nightstand.ui.theme.NsSurface2
import com.mkasberg.nightstand.ui.theme.OutfitFamily
import com.mkasberg.nightstand.ui.theme.pd
import com.mkasberg.nightstand.ui.theme.ps
import java.time.DayOfWeek

/** One row of the alarm list. Exactly one of [days] and [onceDate] is set. */
@Immutable
data class AlarmRowUi(
    val id: String,
    val time: TimeText,
    val label: String,
    val days: Set<DayOfWeek>?,
    val onceDate: String?,
    val wakeSummary: String,
    val sunrise: Boolean,
    val enabled: Boolean,
)

@Immutable
data class AlarmsUiState(val rows: List<AlarmRowUi>)

/** Maps stored alarms to list rows. */
fun alarmRows(alarms: List<Alarm>, use24Hour: Boolean): List<AlarmRowUi> = alarms.map { a ->
    AlarmRowUi(
        id = a.id,
        time = ClockFormat.time(a.time, use24Hour),
        label = a.label,
        days = (a.schedule as? AlarmSchedule.Repeating)?.days,
        onceDate = (a.schedule as? AlarmSchedule.OneTime)?.date?.let { ClockFormat.date(it) },
        wakeSummary = wakeSummary(a.wake),
        sunrise = a.wake is WakeMethod.Sunrise,
        enabled = a.enabled,
    )
}

fun wakeSummary(wake: WakeMethod): String = when (wake) {
    is WakeMethod.Sound -> BundledSounds.displayName(wake.sound)
    is WakeMethod.Sunrise -> "Sunrise · ${wake.rampMinutes} min"
}

/** Sunday first, as in the prototype. */
val WeekOrder: List<DayOfWeek> = listOf(
    DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
)

fun DayOfWeek.letter(): String = name.first().toString()

@Composable
fun AlarmsScreen(
    state: AlarmsUiState,
    nav: SettingsNav,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onAlarmSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsFrame(
        current = SettingsSection.ALARMS,
        title = "Alarms",
        onSelectSection = nav.onSelectSection,
        onBackToClock = nav.onBackToClock,
        onOtherApps = nav.onOtherApps,
        modifier = modifier,
        actions = {
            NsButton("Alarm settings", onAlarmSettings, primary = false)
            NsButton("Add alarm", onAdd, icon = NsIcon.PLUS)
        },
    ) {
        if (state.rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                NsText("No alarms yet. Add one to wake up on time.", size = 16.0, color = NsMuted)
            }
        } else {
            ScrollBody {
                Column(verticalArrangement = Arrangement.spacedBy(10.pd)) {
                    state.rows.forEach { row -> AlarmRow(row, { onEdit(row.id) }, { onToggle(row.id, it) }) }
                }
            }
        }
    }
}

@Composable
private fun AlarmRow(row: AlarmRowUi, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(80.pd)
            .clip(RoundedCornerShape(16.pd))
            .background(NsSurface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 18.pd, end = 10.pd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val dim = Modifier.alpha(if (row.enabled) 1f else 0.45f)
        Row(dim.width(150.pd), verticalAlignment = Alignment.Bottom) {
            Text(
                row.time.time,
                style = TextStyle(color = NsInk, fontFamily = OutfitFamily, fontWeight = FontWeight.Bold, fontSize = 38.ps, fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
            if (row.time.amPm != null) {
                NsText(row.time.amPm, Modifier.padding(start = 4.pd, bottom = 5.pd), size = 16.0, weight = FontWeight.Medium, color = NsMuted)
            }
        }
        Column(dim.weight(1f)) {
            NsText(row.label.ifBlank { "Alarm" }, size = 16.0, weight = FontWeight.SemiBold, maxLines = 1)
            if (row.days != null) {
                Row(Modifier.padding(top = 6.pd), horizontalArrangement = Arrangement.spacedBy(5.pd)) {
                    WeekOrder.forEach { d ->
                        val on = d in row.days
                        Box(
                            Modifier.size(22.pd).clip(CircleShape).background(if (on) accent.soft else NsSurface2),
                            contentAlignment = Alignment.Center,
                        ) { NsText(d.letter(), size = 11.0, weight = FontWeight.SemiBold, color = if (on) accent.accent else NsDim) }
                    }
                }
            } else {
                Row(Modifier.padding(top = 6.pd), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.pd)) {
                    Box(Modifier.clip(RoundedCornerShape(6.pd)).background(accent.soft).padding(horizontal = 8.pd, vertical = 2.pd)) {
                        Text("ONCE", style = TextStyle(color = accent.accent, fontSize = 11.ps, fontWeight = FontWeight.SemiBold, letterSpacing = androidx.compose.ui.unit.TextUnit(0.08f, androidx.compose.ui.unit.TextUnitType.Em)))
                    }
                    NsText(row.onceDate.orEmpty(), size = 13.5, color = NsMuted, maxLines = 1)
                }
            }
        }
        Row(dim.width(190.pd), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.pd)) {
            NsIconView(if (row.sunrise) NsIcon.SUNRISE else NsIcon.SPEAKER, NsMuted, size = 18.pd)
            NsText(row.wakeSummary, size = 14.0, color = NsMuted, maxLines = 1)
        }
        NsSwitch(row.enabled, onToggle)
    }
}

