package com.mkasberg.nightstand.ui.clock

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import com.mkasberg.nightstand.format.TimeText
import com.mkasberg.nightstand.model.NightOutline
import com.mkasberg.nightstand.ui.components.NsIcon
import com.mkasberg.nightstand.ui.components.NsIconView
import com.mkasberg.nightstand.ui.theme.HolidayFamily
import com.mkasberg.nightstand.ui.theme.OutfitFamily
import com.mkasberg.nightstand.ui.theme.pd
import com.mkasberg.nightstand.ui.theme.ps
import com.mkasberg.nightstand.ui.weather.WeatherIconView
import com.mkasberg.nightstand.weather.DayForecast
import com.mkasberg.nightstand.weather.Forecast

/** Everything the clock screen draws. */
@Immutable
data class ClockUiState(
    val time: TimeText,
    /** "Tuesday, November 24". */
    val date: String,
    /** "Wed 6:30 AM", or null when hidden or there is no alarm. */
    val nextAlarm: String? = null,
    /** Null hides the weather block entirely. */
    val forecast: Forecast? = null,
    val night: Boolean = false,
    val nightOutline: NightOutline = NightOutline.DEFAULT,
    /** Black overlay strength over the background, 0..1 (settings). */
    val darkenOverlay: Float = 0f,
    /** Extra black overlay of the sunrise ramp, 0..1 (see `SunriseRamp.overlayAlpha`). */
    val sunriseOverlayAlpha: Float = 0f,
    /** Anti-burn-in offset of the text, changed on the minute tick (see [PixelShift]). */
    val drift: Drift = Drift.ZERO,
    /** The next alarm is a silent sunrise: show a sunrise icon instead of the bell. */
    val nextAlarmSunrise: Boolean = false,
    /** A sunrise is running (ramp, hold or fade): show the "End Sunrise" button. */
    val sunriseActive: Boolean = false,
    /** On a holiday, its name: the day clock then moves to the left, clear of the painting. */
    val holidayName: String? = null,
)

private val Double.em: TextUnit get() = TextUnit(this.toFloat(), TextUnitType.Em)

/** Horizontal travel that counts as a swipe. */
private val SWIPE_THRESHOLD = 48.dp

private val TextShadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1.5f), 4f)

/**
 * Wide, soft, centered shadows drawn under the day text (beneath [TextShadow]'s crisp edge). They read as a
 * dark halo rather than an outline and keep white text legible on bright pictures with little or no darken.
 */
internal val ClockGlow = Shadow(Color.Black.copy(alpha = 0.5f), Offset.Zero, 32f)
internal val TextGlow = Shadow(Color.Black.copy(alpha = 0.6f), Offset.Zero, 12f)

/**
 * [Text] with a second shadow: Compose allows one shadow per style, so with a [glow] the text is drawn twice,
 * first with the glow and then with the style's own shadow on top. Without one it is a plain [Text].
 */
@Composable
internal fun HaloText(
    text: String,
    style: TextStyle,
    glow: Shadow?,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    softWrap: Boolean = true,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    if (glow == null) {
        Text(text, modifier, style = style, maxLines = maxLines, minLines = minLines, softWrap = softWrap, overflow = overflow)
        return
    }
    Box(modifier) {
        Text(text, style = style.copy(shadow = glow), maxLines = maxLines, minLines = minLines, softWrap = softWrap, overflow = overflow)
        Text(text, style = style, maxLines = maxLines, minLines = minLines, softWrap = softWrap, overflow = overflow)
    }
}

/**
 * A soft dark ellipse behind this element, reaching a bit past its bounds and fading to nothing, so the text
 * stays readable while the rest of the picture keeps its full brightness. It moves with the element.
 */
internal fun Modifier.softScrim(alpha: Float): Modifier = drawBehind {
    val rx = size.width * 0.62f
    val ry = size.height * 0.85f
    withTransform({ scale(1f, ry / rx, pivot = center) }) {
        drawCircle(
            Brush.radialGradient(
                0f to Color.Black.copy(alpha = alpha), 0.5f to Color.Black.copy(alpha = alpha * 0.6f), 1f to Color.Transparent,
                center = center, radius = rx,
            ),
            radius = rx,
            center = center,
        )
    }
}

/**
 * The clock screen: day (layout A) or night. A tap anywhere calls [onTap]. [background] is the day picture,
 * center-cropped; null draws a plain dark fill. In day mode a horizontal swipe calls [onSwipe] with +1
 * (swipe left: next picture) or -1 (swipe right: previous).
 */
@Composable
fun ClockScreen(
    state: ClockUiState,
    background: Painter?,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    onSwipe: (Int) -> Unit = {},
    onEndSunrise: () -> Unit = {},
) {
    val swipe = if (state.night) {
        Modifier
    } else {
        Modifier.pointerInput(onSwipe) {
            val threshold = SWIPE_THRESHOLD.toPx()
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = { total = 0f },
                onDragEnd = { if (kotlin.math.abs(total) >= threshold) onSwipe(if (total < 0) 1 else -1) },
            ) { change, dx ->
                change.consume()
                total += dx
            }
        }
    }
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(swipe)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap),
    ) {
        if (state.night) {
            NightClock(state)
        } else {
            if (state.holidayName != null) HolidayClock(state, state.holidayName, background) else DayClock(state, background)
            if (state.sunriseActive) EndSunriseButton(onEndSunrise, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * Small pill at the bottom of the clock while a sunrise runs; it sits above the sunrise overlay so it can
 * be found in the dark. Tapping it ends the sunrise (and does not open the quick menu).
 */
@Composable
private fun EndSunriseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .padding(bottom = 18.pd)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.pd, vertical = 10.pd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.pd),
    ) {
        NsIconView(NsIcon.SUNRISE, Color.White.copy(alpha = 0.85f), size = 20.pd)
        Text(
            "End Sunrise",
            style = TextStyle(color = Color.White.copy(alpha = 0.85f), fontSize = 20.ps, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
    }
}

@Composable
private fun BoxScope.DayClock(state: ClockUiState, background: Painter?) {
    if (background != null) {
        Image(background, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1E2233), Color(0xFF3A2D3F)))))
    }
    // Darken overlay from settings, then the prototype's scrims (top-left for the weather, bottom for the clock).
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = state.darkenOverlay.coerceIn(0f, 1f))))
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(
                Brush.radialGradient(
                    0f to Color.Black.copy(alpha = 0.5f), 0.7f to Color.Transparent,
                    center = Offset.Zero, radius = 520f,
                ),
            )
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f)))
        },
    )

    // Only the text drifts; the picture and the soft scrims stay put.
    WeatherAndClock(state, Modifier.drift(state.drift))
    NextAlarmIndicator(state, Color.White, TextShadow, alpha = 0.9f, glow = TextGlow)
    if (state.sunriseOverlayAlpha > 0f) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = state.sunriseOverlayAlpha.coerceIn(0f, 1f))))
    }
}

/**
 * The day clock on a holiday. The painting is at the right of [background] and its left side is already dark,
 * so everything sits in one column at the left, always in the same place: weather (without descriptions, to
 * leave room), time, date, the holiday's name and the next alarm.
 */
@Composable
private fun BoxScope.HolidayClock(state: ClockUiState, name: String, background: Painter?) {
    if (background != null) {
        Image(background, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = state.darkenOverlay.coerceIn(0f, 1f))))
    Box(Modifier.fillMaxSize().drift(state.drift).padding(start = WEATHER_START)) {
        state.forecast?.let { f ->
            Column(Modifier.padding(top = WEATHER_TOP), verticalArrangement = Arrangement.spacedBy(12.pd)) {
                DayBlock("Today", f.today, f.current, large = true, color = HolidayInk, showDescription = false)
                // Tomorrow's smaller icon is centered under today's, so both texts line up.
                DayBlock(
                    "Tomorrow", f.tomorrow, current = null, large = false, Modifier.padding(start = 13.pd),
                    color = HolidayInk, showDescription = false, iconGap = 25.pd,
                )
            }
        }
        Column(Modifier.padding(top = 196.pd)) {
            TimeLine(state.time, 138.0, HolidayInk, shadow = TextShadow, glow = ClockGlow)
            HaloText(
                state.date,
                TextStyle(color = HolidayInk, fontSize = 26.ps, lineHeight = 39.ps, fontWeight = FontWeight.Medium, shadow = TextShadow),
                TextGlow, Modifier.padding(top = 9.pd), maxLines = 1,
            )
            HaloText(
                name,
                TextStyle(
                    color = HolidayInk, fontFamily = HolidayFamily, fontStyle = FontStyle.Italic, fontWeight = FontWeight.SemiBold,
                    fontSize = 28.ps, lineHeight = 34.ps, shadow = TextShadow,
                ),
                TextGlow, maxLines = 1,
            )
        }
        NextAlarmRow(state, HolidayInk, TextShadow, Modifier.padding(top = 430.pd), TextGlow)
    }
    if (state.sunriseOverlayAlpha > 0f) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = state.sunriseOverlayAlpha.coerceIn(0f, 1f))))
    }
}

/** Warm white of the text beside a painting. */
private val HolidayInk = Color(0xFFF8EFE0)

/**
 * Big time with the smaller AM/PM aligned to its top, as in the prototype. [shadow] is for the day clock
 * over a picture.
 */
@Composable
fun TimeLine(
    time: TimeText,
    sizePx: Double,
    color: Color,
    modifier: Modifier = Modifier,
    shadow: Shadow? = null,
    /** A wide halo under [shadow]; see [HaloText]. */
    glow: Shadow? = null,
    letterSpacing: Double = -0.02,
    /** CSS-style unitless line height of the prototype: 0.85 on the day clock, 1.0 at night. */
    lineHeightEm: Double = 0.85,
) {
    fun style(size: Double, weight: FontWeight, spacing: Double) = TextStyle(
        color = color,
        fontFamily = OutfitFamily,
        fontWeight = weight,
        fontSize = size.ps,
        letterSpacing = spacing.em,
        fontFeatureSettings = "tnum",
        shadow = shadow,
    )
    val halo = glow
    Row(modifier, verticalAlignment = Alignment.Top) {
        HaloText(
            time.time,
            style(sizePx, FontWeight.Bold, letterSpacing), halo,
            Modifier.lineBox(sizePx, lineHeightEm), maxLines = 1, softWrap = false,
        )
        if (time.amPm != null) {
            val ampmSize = sizePx * 0.24
            HaloText(
                time.amPm,
                style(ampmSize, FontWeight.SemiBold, 0.02), halo,
                Modifier.padding(start = (sizePx * 0.14 * 0.24).pd, top = (ampmSize * 0.12).pd).lineBox(ampmSize, lineHeightEm),
                maxLines = 1, softWrap = false,
            )
        }
    }
}

/**
 * Reproduces a CSS line box of [lineHeightEm] x font size without depending on the font's metrics: the box is
 * that tall and the first baseline sits where CSS puts it for Outfit (half-leading around ascent + descent).
 * Sizes are in prototype px, which are device px on the Echo Show 5.
 */
private fun Modifier.lineBox(fontSizePx: Double, lineHeightEm: Double): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
    val boxHeight = (lineHeightEm * fontSizePx).toFloat()
    val baselineFromTop = ((lineHeightEm / 2 + OUTFIT_BASELINE_BIAS) * fontSizePx).toFloat()
    val baseline = p[FirstBaseline]
    layout(p.width, boxHeight.roundToInt()) { p.place(0, (baselineFromTop - baseline).roundToInt()) }
}

/** Moves the content by [d] device px without changing its layout. */
private fun Modifier.drift(d: Drift): Modifier =
    if (d == Drift.ZERO) this else offset { IntOffset(d.x, d.y) }

/** Baseline position beyond half the line height, in em, measured from the HTML prototype (Outfit Bold). */
private const val OUTFIT_BASELINE_BIAS = 0.385

@Composable
private fun BoxScope.NightClock(state: ClockUiState) {
    val red = Color(state.nightOutline.argb)
    Box(Modifier.fillMaxSize().drift(state.drift), contentAlignment = Alignment.Center) {
        TimeLine(state.time, 250.0, red, letterSpacing = -0.01, lineHeightEm = 1.0)
    }
    // Same icon and font as by day, in the night red at full strength (no shadow on black).
    NextAlarmIndicator(state, red, shadow = null, alpha = 1f)
}

/**
 * The next alarm in the top right: a bell (or a sunrise icon for a silent alarm) and its day and time, in
 * [color] at [alpha]. Drifts with the clock text. Draws nothing when [ClockUiState.nextAlarm] is null.
 */
@Composable
private fun BoxScope.NextAlarmIndicator(state: ClockUiState, color: Color, shadow: Shadow?, alpha: Float, glow: Shadow? = null) {
    NextAlarmRow(
        state, color, shadow,
        Modifier.align(Alignment.TopEnd).padding(top = 26.pd, end = 30.pd).drift(state.drift).alpha(alpha), glow,
    )
}

@Composable
private fun NextAlarmRow(state: ClockUiState, color: Color, shadow: Shadow?, modifier: Modifier, glow: Shadow?) {
    val text = state.nextAlarm ?: return
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.pd),
    ) {
        NsIconView(if (state.nextAlarmSunrise) NsIcon.SUNRISE else NsIcon.BELL, color, size = 22.pd)
        HaloText(
            text,
            TextStyle(color = color, fontSize = 22.ps, fontWeight = FontWeight.Medium, shadow = shadow), glow,
            maxLines = 1,
        )
    }
}

/**
 * The weather panel (top left) and the clock with its date. The clock is centered vertically, but pushed
 * down if it would overlap today's weather; tomorrow's smaller block is ignored for that. Today's block and
 * the clock have fixed heights, so the clock only moves when the weather appears or disappears.
 */
@Composable
private fun WeatherAndClock(state: ClockUiState, modifier: Modifier = Modifier) {
    val forecast = state.forecast
    Layout(
        content = {
            Column(Modifier.softScrim(alpha = 0.3f), horizontalAlignment = Alignment.CenterHorizontally) {
                TimeLine(state.time, 188.0, Color.White, shadow = TextShadow, glow = ClockGlow)
                HaloText(
                    state.date,
                    TextStyle(color = Color.White, fontSize = 30.ps, lineHeight = 45.ps, fontWeight = FontWeight.Medium, shadow = TextShadow),
                    TextGlow,
                    Modifier.padding(top = 12.pd),
                    maxLines = 1,
                )
            }
            if (forecast != null) {
                DayBlock("Today", forecast.today, forecast.current, large = true, Modifier.widthIn(min = WEATHER_WIDTH))
                DayBlock("Tomorrow", forecast.tomorrow, current = null, large = false, Modifier.alpha(0.92f))
            }
        },
        modifier = modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val clock = measurables[0].measure(loose)
        val today = measurables.getOrNull(1)?.measure(loose)
        val top = WEATHER_TOP.roundToPx()
        val start = WEATHER_START.roundToPx()
        // Tomorrow may sit beside the clock: keep it left of the clock's digits (it wraps, then ellipsizes).
        val clockLeft = (constraints.maxWidth - clock.width) / 2
        val tomorrowWidth = (clockLeft - start - TOMORROW_CLOCK_GAP.roundToPx()).coerceIn(0, WEATHER_WIDTH.roundToPx())
        val tomorrow = measurables.getOrNull(2)?.measure(loose.copy(maxWidth = tomorrowWidth))
        val centeredY = (constraints.maxHeight - clock.height) / 2
        val clockY = if (today == null) centeredY else maxOf(centeredY, top + today.height + CLOCK_GAP.roundToPx())
        layout(constraints.maxWidth, constraints.maxHeight) {
            today?.place(start, top)
            if (today != null) tomorrow?.place(start, top + today.height + TOMORROW_GAP.roundToPx())
            clock.place((constraints.maxWidth - clock.width) / 2, clockY)
        }
    }
}

private val WEATHER_TOP = 24.pd
private val WEATHER_START = 28.pd
private val TOMORROW_GAP = 16.pd
private val WEATHER_WIDTH = 330.pd
/** Least space between tomorrow's text and the clock's digits. */
private val TOMORROW_CLOCK_GAP = 16.pd
/** Least space between the bottom of today's weather and the clock's line box (the digits sit lower). */
private val CLOCK_GAP = 20.pd

@Composable
private fun DayBlock(
    label: String,
    day: DayForecast,
    current: Int?,
    large: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    showDescription: Boolean = true,
    iconGap: Dp = 12.pd,
) {
    val shadow = TextShadow
    val glow = TextGlow
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(iconGap)) {
            WeatherIconView(day.icon, if (large) 62.pd else 36.pd)
            Column {
                HaloText(
                    label.uppercase(),
                    TextStyle(
                        color = color, fontSize = (if (large) 19 else 18).ps, fontWeight = FontWeight.SemiBold,
                        // Tomorrow's label is tracked tighter so it stays on one line beside a wide clock.
                        letterSpacing = (if (large) 0.12 else 0.06).em, shadow = shadow,
                    ),
                    glow,
                    Modifier.alpha(0.85f),
                    maxLines = 1,
                    softWrap = false,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    // Only today has a current temperature; "—" keeps today's layout fixed when it is unknown.
                    if (large) {
                        HaloText(
                            "${current?.toString() ?: "—"}°",
                            TextStyle(
                                color = color, fontFamily = OutfitFamily, fontWeight = FontWeight.Bold,
                                fontSize = 36.ps, fontFeatureSettings = "tnum", shadow = shadow,
                            ),
                            glow,
                            Modifier.padding(end = 10.pd),
                            maxLines = 1,
                        )
                    }
                    HaloText(
                        "${day.high?.toString() ?: "—"}°/${day.low?.toString() ?: "—"}°",
                        TextStyle(
                            color = color, fontFamily = OutfitFamily, fontWeight = FontWeight.Medium,
                            fontSize = (if (large) 26 else 21).ps, fontFeatureSettings = "tnum", shadow = shadow,
                        ),
                        glow,
                        Modifier.alpha(0.8f),
                        maxLines = 1,
                    )
                }
            }
        }
        if (!showDescription) return@Column
        val descriptionStyle = TextStyle(
            color = color, fontSize = (if (large) 20 else 18).ps,
            lineHeight = (if (large) 20 * 1.35 else 18 * 1.35).ps, shadow = shadow,
        )
        // Today widens, up to a point, so a long forecast fits its two lines instead of ellipsizing; at the
        // narrowest width that fits, the two lines stay about even. Tomorrow is bounded by the clock instead.
        val descriptionWidth = if (large) {
            fittedTwoLineWidth(day.description, descriptionStyle, TODAY_DESCRIPTION_WIDTH, TODAY_DESCRIPTION_MAX_WIDTH)
        } else {
            330.pd
        }
        HaloText(
            day.description,
            descriptionStyle,
            glow,
            Modifier.padding(top = (if (large) 8 else 4).pd).width(descriptionWidth),
            maxLines = 2,
            // Today always takes two lines so its height, and with it the clock's position, never changes.
            minLines = if (large) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val TODAY_DESCRIPTION_WIDTH = 320.pd
/** Widest today's forecast text may grow to fit its two lines, still well clear of the centered clock's top. */
private val TODAY_DESCRIPTION_MAX_WIDTH = 480.pd

/**
 * The width for [text] in two lines: [min] when it fits there, otherwise the narrowest width up to [max] that
 * fits (which keeps the lines balanced), or [max] when nothing does and the text ellipsizes.
 */
@Composable
private fun fittedTwoLineWidth(text: String, style: TextStyle, min: Dp, max: Dp): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val resolved = LocalTextStyle.current.merge(style)
    return remember(text, resolved, min, max, density) {
        with(density) {
            fun fits(widthPx: Int) = !measurer.measure(
                text, resolved, maxLines = 2, constraints = Constraints(maxWidth = widthPx),
            ).hasVisualOverflow
            var lo = min.roundToPx()
            var hi = max.roundToPx()
            when {
                fits(lo) -> min
                !fits(hi) -> max
                else -> {
                    // Invariant: lo does not fit, hi fits.
                    while (hi - lo > 1) {
                        val mid = (lo + hi) / 2
                        if (fits(mid)) hi = mid else lo = mid
                    }
                    hi.toDp()
                }
            }
        }
    }
}
