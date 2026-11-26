package com.mkasberg.nightstand.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkasberg.nightstand.ui.settings.SettingsSection
import com.mkasberg.nightstand.ui.theme.LocalAccent
import com.mkasberg.nightstand.ui.theme.NsBackground
import com.mkasberg.nightstand.ui.theme.NsDim
import com.mkasberg.nightstand.ui.theme.NsInk
import com.mkasberg.nightstand.ui.theme.NsLine
import com.mkasberg.nightstand.ui.theme.NsMuted
import com.mkasberg.nightstand.ui.theme.NsRail
import com.mkasberg.nightstand.ui.theme.NsSurface
import com.mkasberg.nightstand.ui.theme.NsSurface2
import com.mkasberg.nightstand.ui.theme.NsSurface3
import com.mkasberg.nightstand.ui.theme.OutfitFamily
import com.mkasberg.nightstand.ui.theme.pd
import com.mkasberg.nightstand.ui.theme.ps

/** Minimum touch target. */
val MinTouch = 48.dp

@Composable
fun NsText(
    text: String,
    modifier: Modifier = Modifier,
    size: Double = 15.0,
    weight: FontWeight = FontWeight.Normal,
    color: Color = NsInk,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
) {
    Text(
        text, modifier,
        style = TextStyle(fontSize = size.ps, fontWeight = weight, color = color, textAlign = textAlign ?: TextAlign.Unspecified),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun NsHeading(text: String, modifier: Modifier = Modifier, size: Double = 24.0, color: Color = NsInk) {
    Text(text, modifier, style = TextStyle(fontFamily = OutfitFamily, fontWeight = FontWeight.Bold, fontSize = size.ps, color = color), maxLines = 1)
}

/** The prototype's `.switch`: a 52 x 30 px pill inside a 48 dp touch target. */
@Composable
fun NsSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current
    Box(
        modifier.size(MinTouch).toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(52.pd, 30.pd).clip(RoundedCornerShape(15.pd)).background(if (checked) accent.accent else NsSurface3),
        ) {
            Box(
                Modifier
                    .padding(start = if (checked) 26.pd else 4.pd, top = 4.pd)
                    .size(22.pd)
                    .clip(CircleShape)
                    .background(if (checked) accent.ink else Color(0xFF8B8597)),
            )
        }
    }
}

/**
 * The prototype's `.seg` segmented control. Segments fit their labels; with [fillWidth] the control fills
 * the available width and the segments share it equally.
 */
@Composable
fun <T> NsSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
) {
    Row(
        modifier.then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(12.pd)).background(NsSurface3).padding(3.pd),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .then(if (fillWidth) Modifier.weight(1f) else Modifier)
                    .height(42.dp)
                    .clip(RoundedCornerShape(9.pd))
                    .background(if (on) NsInk else Color.Transparent)
                    .selectable(on, role = Role.RadioButton, onClick = { onSelect(value) })
                    .padding(horizontal = 14.pd),
                contentAlignment = Alignment.Center,
            ) {
                NsText(label, size = 14.0, weight = FontWeight.Medium, color = if (on) NsBackground else NsMuted, maxLines = 1)
            }
        }
    }
}

@Composable
fun NsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    icon: NsIcon? = null,
    danger: Boolean = false,
) {
    val accent = LocalAccent.current
    val bg = if (primary) accent.accent else Color.Transparent
    val fg = when {
        primary -> accent.ink
        danger -> Color(0xFFE5877F)
        else -> NsMuted
    }
    Row(
        modifier
            .height(MinTouch)
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.pd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.pd, Alignment.CenterHorizontally),
    ) {
        if (icon != null) NsIconView(icon, fg, size = 17.dp)
        NsText(text, size = 15.0, weight = FontWeight.SemiBold, color = fg, maxLines = 1)
    }
}

@Composable
fun NsIconButton(icon: NsIcon, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = NsInk, size: Int = 20) {
    Box(
        modifier.size(MinTouch).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { NsIconView(icon, tint, size = size.dp) }
}

@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), modifier.padding(start = 4.pd, end = 4.pd, top = 2.pd, bottom = 8.pd),
        style = TextStyle(fontSize = 12.ps, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.em, color = NsDim),
    )
}

private val Int.em get() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Em)
private val Double.em get() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Em)

/** A group of settings rows on a rounded surface; rows are separated by hairlines. */
@Composable
fun NsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.pd)).background(NsSurface), content = content)
}

/** One row of a card: [title] (+ optional [subtitle]) on the left, [trailing] on the right. */
@Composable
fun NsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    divider: Boolean = true,
    onClick: (() -> Unit)? = null,
    titleColor: Color = NsInk,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier) {
        if (divider) Box(Modifier.fillMaxWidth().height(1.dp).background(NsLine))
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(horizontal = 16.pd, vertical = 6.pd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.pd),
        ) {
            Column(Modifier.weight(1f)) {
                NsText(title, size = 15.0, weight = FontWeight.Medium, color = titleColor)
                if (subtitle != null) NsText(subtitle, size = 12.5, color = NsMuted)
            }
            trailing()
        }
    }
}

/** Value text followed by an optional chevron, for rows that open something. */
@Composable
fun RowScope.ValueWithChevron(value: String, chevron: Boolean = true) {
    NsText(value, size = 14.0, color = NsMuted, maxLines = 1)
    if (chevron) NsIconView(NsIcon.CHEVRON, NsMuted, size = 18.dp)
}

/** [-] value [+] stepper with 44 dp buttons. */
@Composable
fun NsStepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        StepButton(NsIcon.MINUS, "Decrease", onMinus, minusEnabled)
        NsText(value, Modifier.widthIn(min = 60.dp), size = 14.0, weight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
        StepButton(NsIcon.PLUS, "Increase", onPlus, plusEnabled)
    }
}

@Composable
private fun StepButton(icon: NsIcon, description: String, onClick: () -> Unit, enabled: Boolean) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(12.pd)).background(NsSurface2).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { NsIconView(icon, if (enabled) NsInk else NsDim, size = 20.dp) }
}

/** Outline used for dashed selection rings etc. */
fun selectedBorder(color: Color) = BorderStroke(2.dp, color)

/**
 * The shell of every settings screen: a left rail of sections, a header with title and actions, and a body.
 * The rail's "Alarms" entry is highlighted for the alarm list and editor too.
 */
@Composable
fun SettingsFrame(
    current: SettingsSection,
    title: String,
    onSelectSection: (SettingsSection) -> Unit,
    onBackToClock: () -> Unit,
    onOtherApps: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    body: @Composable () -> Unit,
) {
    val accent = LocalAccent.current
    Row(modifier.fillMaxSize().background(NsBackground)) {
        // Rail
        Column(
            Modifier.width(200.pd).fillMaxHeight().background(NsRail).padding(horizontal = 10.pd, vertical = 8.dp),
        ) {
            Row(
                Modifier.padding(start = 12.pd, top = 4.pd, bottom = 6.pd).height(30.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.pd),
            ) {
                NsIconView(NsIcon.ALARM, accent.accent, size = 20.dp)
                NsHeading("Nightstand", size = 17.0)
            }
            SettingsSection.entries.forEach { s ->
                RailItem(s.title, s.icon, s == current) { onSelectSection(s) }
            }
            Box(Modifier.weight(1f))
            RailItem("Back to clock", NsIcon.BACK, false, onBackToClock)
            RailItem("Other apps", NsIcon.APPS, false, onOtherApps)
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(NsLine))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(
                Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 26.pd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.pd),
            ) {
                if (onBack != null) {
                    NsIconButton(NsIcon.BACK, "Back", onBack, Modifier.offset(x = (-12).dp))
                }
                NsHeading(title, Modifier.weight(1f))
                actions()
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(NsLine))
            Box(Modifier.fillMaxWidth().weight(1f)) { body() }
        }
    }
}

@Composable
private fun RailItem(label: String, icon: NsIcon, on: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(MinTouch)
            .clip(RoundedCornerShape(12.pd))
            .background(if (on) NsSurface2 else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.pd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.pd),
    ) {
        NsIconView(icon, if (on) accent.accent else NsMuted, size = 20.dp)
        NsText(label, size = 15.0, weight = FontWeight.Medium, color = if (on) NsInk else NsMuted, maxLines = 1)
    }
}

/** Body padding used by the settings screens. */
val BodyPadding = PaddingValues(horizontal = 26.pd, vertical = 14.pd)

@Composable
fun ScrollBody(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(BodyPadding), content = content)
}

/** Draws a 1 dp border around a rounded rect in [color]. */
fun Modifier.ring(color: Color, radius: androidx.compose.ui.unit.Dp, width: androidx.compose.ui.unit.Dp = 2.dp): Modifier =
    border(width, color, RoundedCornerShape(radius))
