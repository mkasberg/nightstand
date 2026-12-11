package com.mkasberg.nightstand.ui.alarms

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mkasberg.nightstand.format.ClockFormat
import com.mkasberg.nightstand.model.Alarm
import com.mkasberg.nightstand.model.AlarmSchedule
import com.mkasberg.nightstand.model.AlarmSound
import com.mkasberg.nightstand.model.WakeMethod
import com.mkasberg.nightstand.sound.BundledSounds
import com.mkasberg.nightstand.ui.components.MinTouch
import com.mkasberg.nightstand.ui.components.NsButton
import com.mkasberg.nightstand.ui.components.NsHeading
import com.mkasberg.nightstand.ui.components.NsIcon
import com.mkasberg.nightstand.ui.components.NsIconButton
import com.mkasberg.nightstand.ui.components.NsIconView
import com.mkasberg.nightstand.ui.components.NsSegmented
import com.mkasberg.nightstand.ui.components.NsSwitch
import com.mkasberg.nightstand.ui.components.NsText
import com.mkasberg.nightstand.ui.components.SettingsFrame
import com.mkasberg.nightstand.ui.settings.SettingsNav
import com.mkasberg.nightstand.ui.settings.SettingsSection
import com.mkasberg.nightstand.ui.theme.LocalAccent
import com.mkasberg.nightstand.ui.theme.NsDim
import com.mkasberg.nightstand.ui.theme.NsInk
import com.mkasberg.nightstand.ui.theme.NsLine
import com.mkasberg.nightstand.ui.theme.NsMuted
import com.mkasberg.nightstand.ui.theme.NsSurface
import com.mkasberg.nightstand.ui.theme.NsSurface2
import com.mkasberg.nightstand.ui.theme.NsSurface3
import com.mkasberg.nightstand.ui.theme.OutfitFamily
import com.mkasberg.nightstand.ui.theme.pd
import com.mkasberg.nightstand.ui.theme.ps
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** Editable copy of an alarm plus UI-only flags. */
@Immutable
data class AlarmEditorUiState(
    val id: String,
    val isNew: Boolean,
    val hour: Int,
    val minute: Int,
    val use24Hour: Boolean,
    val label: String,
    val enabled: Boolean,
    /** True: repeat on [days]; false: one time on [date]. */
    val repeat: Boolean,
    val days: Set<DayOfWeek>,
    val date: LocalDate,
    val today: LocalDate,
    val sunrise: Boolean,
    val sound: AlarmSound,
    val rampMinutes: Int,
    /** Read-only echoes of the global settings. */
    val fadeInSeconds: Int,
    val snoozeMinutes: Int,
    val soundPickerOpen: Boolean = false,
    val datePickerOpen: Boolean = false,
    val calendarMonth: YearMonth = YearMonth.from(date),
) {
    val isPm: Boolean get() = hour >= 12
    val hour12: Int get() = ((hour + 11) % 12) + 1

    fun stepHour(delta: Int): AlarmEditorUiState =
        if (use24Hour) copy(hour = Math.floorMod(hour + delta, 24))
        else copy(hour = (Math.floorMod(hour12 - 1 + delta, 12) + 1) % 12 + if (isPm) 12 else 0)

    fun stepMinute(delta: Int): AlarmEditorUiState = copy(minute = Math.floorMod(minute + delta, 60))

    fun withPm(pm: Boolean): AlarmEditorUiState = copy(hour = hour % 12 + if (pm) 12 else 0)

    fun toggleDay(day: DayOfWeek): AlarmEditorUiState = copy(days = if (day in days) days - day else days + day)

    /** The alarm to store. */
    fun toAlarm(): Alarm = Alarm(
        id = id, hour = hour, minute = minute, label = label.trim(), enabled = enabled,
        schedule = if (repeat) AlarmSchedule.Repeating(days) else AlarmSchedule.OneTime(date),
        wake = if (sunrise) WakeMethod.Sunrise(rampMinutes) else WakeMethod.Sound(sound, rampMinutes),
    )

    companion object {
        fun from(
            alarm: Alarm, isNew: Boolean, use24Hour: Boolean, today: LocalDate, fadeInSeconds: Int, snoozeMinutes: Int,
        ): AlarmEditorUiState {
            val one = alarm.schedule as? AlarmSchedule.OneTime
            val wakeSound = (alarm.wake as? WakeMethod.Sound)?.sound
            val date = one?.date ?: today.plusDays(1)
            return AlarmEditorUiState(
                id = alarm.id, isNew = isNew, hour = alarm.hour, minute = alarm.minute, use24Hour = use24Hour,
                label = alarm.label, enabled = alarm.enabled,
                repeat = alarm.schedule is AlarmSchedule.Repeating,
                days = (alarm.schedule as? AlarmSchedule.Repeating)?.days ?: AlarmSchedule.WEEKDAYS,
                date = date, today = today,
                sunrise = alarm.wake is WakeMethod.Sunrise,
                sound = wakeSound ?: Alarm().wake.let { (it as WakeMethod.Sound).sound },
                rampMinutes = when (val w = alarm.wake) {
                    is WakeMethod.Sunrise -> w.rampMinutes
                    is WakeMethod.Sound -> w.sunriseMinutes
                },
                fadeInSeconds = fadeInSeconds, snoozeMinutes = snoozeMinutes,
            )
        }
    }
}

@Composable
fun AlarmEditorScreen(
    state: AlarmEditorUiState,
    onChange: (AlarmEditorUiState) -> Unit,
    nav: SettingsNav,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onPickDeviceFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        SettingsFrame(
            current = SettingsSection.ALARMS,
            title = if (state.isNew) "New alarm" else "Edit alarm",
            onSelectSection = nav.onSelectSection,
            onBackToClock = nav.onBackToClock,
            onOtherApps = nav.onOtherApps,
            onBack = onCancel,
            actions = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NsText("On", size = 14.0, color = NsMuted)
                    NsSwitch(state.enabled, { onChange(state.copy(enabled = it)) })
                }
                if (!state.isNew) NsButton("Delete", onDelete, primary = false, danger = true)
                NsButton("Save", onSave)
            },
        ) {
            Row(Modifier.fillMaxSize()) {
                TimePicker(state, onChange, Modifier.width(250.pd).fillMaxHeight())
                Box(Modifier.width(1.dp).fillMaxHeight().background(NsLine))
                Form(state, onChange, Modifier.weight(1f).fillMaxHeight())
            }
        }
        if (state.soundPickerOpen) {
            SoundPicker(
                state.sound,
                onSelect = { onChange(state.copy(sound = it, soundPickerOpen = false)) },
                onDeviceFile = { onChange(state.copy(soundPickerOpen = false)); onPickDeviceFile() },
                onClose = { onChange(state.copy(soundPickerOpen = false)) },
            )
        }
        if (state.datePickerOpen) {
            DatePicker(
                state,
                onPick = { onChange(state.copy(date = it, datePickerOpen = false)) },
                onMonth = { onChange(state.copy(calendarMonth = it)) },
                onClose = { onChange(state.copy(datePickerOpen = false)) },
            )
        }
    }
}

/** A button that fires once on press and repeats while held. */
@Composable
private fun StepButton(icon: NsIcon, description: String, onStep: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val step = rememberUpdatedState(onStep)
    Box(
        modifier
            .size(64.pd, 48.dp)
            .clip(RoundedCornerShape(12.pd))
            .background(NsSurface)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    step.value()
                    val job = scope.launch {
                        delay(450)
                        var wait = 130L
                        while (true) {
                            step.value()
                            delay(wait)
                            if (wait > 50) wait -= 10
                        }
                    }
                    try {
                        tryAwaitRelease()
                    } finally {
                        job.cancel()
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) { NsIconView(icon, NsInk, size = 22.dp) }
}

@Composable
private fun TimePicker(state: AlarmEditorUiState, onChange: (AlarmEditorUiState) -> Unit, modifier: Modifier) {
    val accent = LocalAccent.current
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Spin(
            if (state.use24Hour) "%02d".format(state.hour) else state.hour12.toString(),
            "Hour", TextAlign.End, { onChange(state.stepHour(1)) }, { onChange(state.stepHour(-1)) },
        )
        Text(
            ":", Modifier.padding(horizontal = 2.pd).padding(bottom = 6.pd),
            style = TextStyle(color = NsInk, fontFamily = OutfitFamily, fontWeight = FontWeight.Bold, fontSize = 56.ps),
        )
        Spin("%02d".format(state.minute), "Minute", TextAlign.Start, { onChange(state.stepMinute(1)) }, { onChange(state.stepMinute(-1)) })
        if (!state.use24Hour) {
            Column(Modifier.padding(start = 8.pd), verticalArrangement = Arrangement.spacedBy(6.pd)) {
                listOf(false to "AM", true to "PM").forEach { (pm, label) ->
                    val on = state.isPm == pm
                    Box(
                        Modifier
                            .size(54.pd, 48.dp)
                            .clip(RoundedCornerShape(10.pd))
                            .background(if (on) accent.accent else NsSurface)
                            .clickable(role = Role.RadioButton) { onChange(state.withPm(pm)) },
                        contentAlignment = Alignment.Center,
                    ) { NsText(label, size = 14.0, weight = FontWeight.SemiBold, color = if (on) accent.ink else NsMuted) }
                }
            }
        }
    }
}

@Composable
private fun Spin(value: String, name: String, align: TextAlign, onUp: () -> Unit, onDown: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.pd)) {
        StepButton(NsIcon.UP, "$name up", onUp)
        Text(
            value,
            Modifier.width(86.pd),
            style = TextStyle(
                color = NsInk, fontFamily = OutfitFamily, fontWeight = FontWeight.Bold, fontSize = 64.ps,
                fontFeatureSettings = "tnum", textAlign = align,
            ),
            maxLines = 1,
        )
        StepButton(NsIcon.DOWN, "$name down", onDown)
    }
}

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        NsText(label, Modifier.width(92.pd), size = 14.0, color = NsMuted, maxLines = 1)
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun InputBox(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.pd))
            .background(NsSurface)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 14.pd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) { content() }
}

@Composable
private fun Form(state: AlarmEditorUiState, onChange: (AlarmEditorUiState) -> Unit, modifier: Modifier) {
    val accent = LocalAccent.current
    Column(modifier.padding(horizontal = 24.pd, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Field("Label") {
            InputBox {
                Box(Modifier.weight(1f)) {
                    if (state.label.isEmpty()) NsText("Alarm label", size = 15.0, color = NsDim)
                    BasicTextField(
                        value = state.label,
                        onValueChange = { onChange(state.copy(label = it.take(40))) },
                        singleLine = true,
                        textStyle = TextStyle(color = NsInk, fontSize = 15.ps),
                        cursorBrush = SolidColor(accent.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Field("Repeat") {
            NsSegmented(
                listOf(true to "Days of the week", false to "One time"), state.repeat,
                { onChange(state.copy(repeat = it)) },
            )
        }
        if (state.repeat) {
            Field("") {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    WeekOrder.forEach { d ->
                        val on = d in state.days
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (on) accent.accent else NsSurface)
                                .clickable(role = Role.Checkbox) { onChange(state.toggleDay(d)) },
                            contentAlignment = Alignment.Center,
                        ) { NsText(d.letter(), size = 14.0, weight = FontWeight.SemiBold, color = if (on) accent.ink else NsMuted) }
                    }
                }
            }
        } else {
            Field("Date") {
                InputBox(onClick = { onChange(state.copy(datePickerOpen = true, calendarMonth = YearMonth.from(state.date))) }) {
                    NsText(ClockFormat.date(state.date), size = 15.0, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NsText("Change", size = 13.5, color = NsMuted)
                        NsIconView(NsIcon.CHEVRON, NsMuted, size = 18.dp)
                    }
                }
            }
        }
        Field("Wake with") {
            NsSegmented(
                listOf(false to "Sound", true to "Sunrise (silent)"), state.sunrise,
                { onChange(state.copy(sunrise = it)) },
            )
        }
        if (!state.sunrise) {
            Field("Sound") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.pd)) {
                    InputBox(Modifier.weight(1.25f), onClick = { onChange(state.copy(soundPickerOpen = true)) }) {
                        NsText(BundledSounds.displayName(state.sound), size = 15.0, maxLines = 1, modifier = Modifier.weight(1f))
                        NsIconView(NsIcon.CHEVRON, NsMuted, size = 18.dp)
                    }
                    InputBox(Modifier.weight(1f)) { NsText("Fade ${state.fadeInSeconds} s", size = 15.0, color = NsMuted, maxLines = 1) }
                }
            }
            // The sunrise before the sound (no room for the read-only snooze length; Sounds settings has it).
            Field("Sunrise") { RampSlider(state, onChange) }
        } else {
            Field("Brighten over") { RampSlider(state, onChange) }
            Field("Afterwards") {
                InputBox { NsText("Stay in day mode", size = 15.0, color = NsMuted) }
            }
        }
    }
}

/** Sunrise length, 5..15 minutes: a silent alarm's ramp, or the sunrise before a sound alarm. */
@Composable
private fun RampSlider(state: AlarmEditorUiState, onChange: (AlarmEditorUiState) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.pd)) {
        NsText("5", size = 12.0, color = NsDim)
        AccentSlider(
            state.rampMinutes.toFloat(), { onChange(state.copy(rampMinutes = it.toInt())) },
            5f..15f, steps = 9, modifier = Modifier.weight(1f),
        )
        NsText("15", size = 12.0, color = NsDim)
        NsText("${state.rampMinutes} min", Modifier.width(52.pd), size = 15.0, weight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

/** A themed horizontal slider (own drawing, so it looks the same everywhere). [steps] are the points between the ends. */
@Composable
fun AccentSlider(
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
) {
    val accent = LocalAccent.current
    val latestOnChange = rememberUpdatedState(onChange)
    val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    fun valueAt(x: Float, width: Float): Float {
        var f = (x / width).coerceIn(0f, 1f)
        if (steps > 0) f = Math.round(f * (steps + 1)) / (steps + 1f)
        return range.start + f * (range.endInclusive - range.start)
    }
    androidx.compose.foundation.Canvas(
        modifier
            .height(MinTouch)
            .pointerInput(range, steps) {
                detectTapGestures { latestOnChange.value(valueAt(it.x, size.width.toFloat())) }
            }
            .pointerInput(range, steps) {
                detectHorizontalDragGestures { change, _ -> latestOnChange.value(valueAt(change.position.x, size.width.toFloat())) }
            },
    ) {
        val thumbR = 11.dp.toPx()
        val trackH = 8.dp.toPx()
        val left = thumbR
        val w = size.width - 2 * thumbR
        val cy = size.height / 2
        val r = androidx.compose.ui.geometry.CornerRadius(trackH / 2)
        drawRoundRect(NsSurface3, androidx.compose.ui.geometry.Offset(left, cy - trackH / 2), androidx.compose.ui.geometry.Size(w, trackH), r)
        drawRoundRect(accent.accent, androidx.compose.ui.geometry.Offset(left, cy - trackH / 2), androidx.compose.ui.geometry.Size(w * fraction, trackH), r)
        drawCircle(accent.accent, thumbR, androidx.compose.ui.geometry.Offset(left + w * fraction, cy))
    }
}

@Composable
private fun Scrim(onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable(
            interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            indication = null, onClick = onClose,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(20.pd)).background(NsSurface2)
                .border(1.dp, NsLine, RoundedCornerShape(20.pd))
                .clickable(interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = {}),
        ) { content() }
    }
}

@Composable
private fun SoundPicker(selected: AlarmSound, onSelect: (AlarmSound) -> Unit, onDeviceFile: () -> Unit, onClose: () -> Unit) {
    val accent = LocalAccent.current
    Scrim(onClose) {
        Column(Modifier.width(380.pd).padding(vertical = 8.pd)) {
            Row(Modifier.padding(start = 20.pd, end = 8.pd), verticalAlignment = Alignment.CenterVertically) {
                NsHeading("Alarm sound", Modifier.weight(1f), size = 20.0)
                NsIconButton(NsIcon.CLOSE, "Close", onClose, tint = NsMuted)
            }
            BundledSounds.all.forEach { s ->
                val on = (selected as? AlarmSound.Bundled)?.name == s.id
                PickerRow(s.displayName, on, accent.accent) { onSelect(AlarmSound.Bundled(s.id)) }
            }
            PickerRow("Device file…", selected is AlarmSound.DeviceFile, accent.accent, trailing = NsIcon.FOLDER, onClick = onDeviceFile)
        }
    }
}

@Composable
private fun PickerRow(text: String, selected: Boolean, accent: Color, trailing: NsIcon? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(MinTouch).clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 20.pd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NsText(text, Modifier.weight(1f), size = 16.0, color = if (selected) accent else NsInk, weight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        if (selected) NsIconView(NsIcon.CHECK, accent, size = 20.dp)
        else if (trailing != null) NsIconView(trailing, NsMuted, size = 20.dp)
    }
}

@Composable
private fun DatePicker(state: AlarmEditorUiState, onPick: (LocalDate) -> Unit, onMonth: (YearMonth) -> Unit, onClose: () -> Unit) {
    val accent = LocalAccent.current
    val month = state.calendarMonth
    Scrim(onClose) {
        Column(Modifier.width(380.pd).padding(horizontal = 14.pd, vertical = 6.pd), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NsIconButton(NsIcon.BACK, "Previous month", { onMonth(month.minusMonths(1)) })
                NsHeading(
                    "${month.month.getDisplayName(java.time.format.TextStyle.FULL, androidx.compose.ui.platform.LocalLocale.current.platformLocale)} ${month.year}",
                    Modifier.weight(1f), size = 19.0,
                )
                NsIconButton(NsIcon.CHEVRON, "Next month", { onMonth(month.plusMonths(1)) })
                NsIconButton(NsIcon.CLOSE, "Close", onClose, tint = NsMuted)
            }
            Row(Modifier.fillMaxWidth()) {
                WeekOrder.forEach { d ->
                    NsText(d.letter(), Modifier.weight(1f), size = 12.0, color = NsDim, textAlign = TextAlign.Center)
                }
            }
            val offset = month.atDay(1).dayOfWeek.value % 7 // Sunday = 0
            val cells = (0 until 42).map { it - offset + 1 }
            cells.chunked(7).forEach { week ->
                if (week.any { it in 1..month.lengthOfMonth() }) {
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { dayNum ->
                            val inMonth = dayNum in 1..month.lengthOfMonth()
                            val date = if (inMonth) month.atDay(dayNum) else null
                            val enabled = date != null && !date.isBefore(state.today)
                            val on = date == state.date
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .padding(2.dp)
                                    .clip(CircleShape)
                                    .background(if (on) accent.accent else Color.Transparent)
                                    .clickable(enabled = enabled, role = Role.Button) { onPick(date!!) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (inMonth) NsText(
                                    dayNum.toString(), size = 15.0,
                                    color = when { on -> accent.ink; enabled -> NsInk; else -> NsDim },
                                    weight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

