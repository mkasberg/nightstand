package com.mkasberg.nightstand.ui.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import com.mkasberg.nightstand.weather.WeatherIcon

// Our own weather icons, drawn on a 64-unit grid in the style of the prototype's sun and snow icons.

private val SunYellow = Color(0xFFFFD36B)
private val CloudWhite = Color(0xFFEEF2F9)
private val CloudGrey = Color(0xFFB9C2D3)
private val CloudDark = Color(0xFF8D98AE)
private val RainBlue = Color(0xFF7DB8F5)
private val SnowBlue = Color(0xFFCFE3FF)
private val MoonPale = Color(0xFFF3EFD9)

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

/** The prototype's cloud, spanning x 9..58, y 10..40. */
private val CloudPath by lazy { path("M16 40h32a10 10 0 0 0 0-20 13 13 0 0 0-25 3 8.5 8.5 0 0 0-7 17z") }
private val SunRays by lazy { path("M32 6v7M32 51v7M6 32h7M51 32h7M13.6 13.6l5 5M45.4 45.4l5 5M13.6 50.4l5-5M45.4 18.6l5-5") }
private val Moon by lazy { path("M43 40.5A19 19 0 1 1 25 12.5a15 15 0 0 0 18 28z") }
private val Bolt by lazy { path("M34 36 26 49h7l-3 11 11-16h-7l3-8z") }
private val WindLines by lazy {
    listOf(
        path("M8 24h30a6 6 0 1 0-6-6"),
        path("M8 34h40a7 7 0 1 1-7 7"),
        path("M8 44h20a5 5 0 1 1-5 5"),
    )
}

private fun DrawScope.sun(cx: Float, cy: Float, k: Float, rays: Boolean = true) {
    translate(cx - 32f * k, cy - 32f * k) {
        scale(k, k, pivot = Offset.Zero) {
            if (rays) drawPath(SunRays, SunYellow, style = Stroke(4f, cap = StrokeCap.Round))
            drawCircle(SunYellow, 12f, Offset(32f, 32f))
        }
    }
}

private fun DrawScope.cloud(dx: Float, dy: Float, k: Float, color: Color) {
    translate(dx, dy) { scale(k, k, pivot = Offset.Zero) { drawPath(CloudPath, color) } }
}

private fun DrawScope.drops(color: Color, points: List<Pair<Float, Float>>) {
    points.forEach { (x, y) ->
        drawLine(color, Offset(x, y), Offset(x - 3.5f, y + 8f), strokeWidth = 3.4f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.flakes(color: Color, points: List<Pair<Float, Float>>) {
    points.forEach { (x, y) -> drawCircle(color, 2.8f, Offset(x, y)) }
}

private fun DrawScope.paint(icon: WeatherIcon) {
    when (icon) {
        WeatherIcon.SUNNY -> sun(32f, 32f, 1f)
        WeatherIcon.CLEAR_NIGHT -> {
            translate(2f, 2f) { drawPath(Moon, MoonPale) }
            drawCircle(MoonPale, 2f, Offset(48f, 14f))
            drawCircle(MoonPale, 1.4f, Offset(54f, 28f))
            drawCircle(MoonPale, 1.6f, Offset(40f, 8f))
        }
        WeatherIcon.PARTLY_CLOUDY -> {
            sun(24f, 24f, 0.78f)
            cloud(4f, 14f, 1f, CloudWhite)
        }
        WeatherIcon.MOSTLY_CLOUDY -> {
            sun(21f, 20f, 0.5f)
            cloud(-2f, 6f, 0.8f, CloudGrey)
            cloud(6f, 16f, 1f, CloudWhite)
        }
        WeatherIcon.CLOUDY -> {
            cloud(-4f, 2f, 0.82f, CloudDark)
            cloud(6f, 14f, 1f, CloudGrey)
        }
        WeatherIcon.RAIN -> {
            cloud(0f, 0f, 1f, CloudGrey)
            drops(RainBlue, listOf(24f to 44f, 35f to 48f, 46f to 44f, 29f to 55f, 40f to 57f))
        }
        WeatherIcon.SHOWERS -> {
            sun(20f, 18f, 0.5f)
            cloud(2f, 2f, 1f, CloudGrey)
            drops(RainBlue, listOf(26f to 46f, 38f to 49f, 48f to 45f))
        }
        WeatherIcon.THUNDERSTORM -> {
            cloud(0f, -4f, 1f, CloudDark)
            translate(0f, -1f) { drawPath(Bolt, SunYellow) }
            drops(RainBlue, listOf(20f to 44f, 48f to 44f))
        }
        WeatherIcon.SNOW -> {
            cloud(0f, 0f, 1f, CloudWhite)
            flakes(SnowBlue, listOf(22f to 49f, 34f to 52f, 46f to 49f, 28f to 58f, 40f to 58f))
        }
        WeatherIcon.SLEET -> {
            cloud(0f, 0f, 1f, CloudGrey)
            drops(RainBlue, listOf(24f to 44f, 44f to 44f))
            flakes(SnowBlue, listOf(34f to 52f, 22f to 55f, 46f to 54f))
        }
        WeatherIcon.FOG -> {
            cloud(0f, -6f, 1f, CloudGrey)
            val s = Stroke(4f, cap = StrokeCap.Round)
            listOf(Triple(12f, 48f, 52f), Triple(18f, 56f, 46f), Triple(8f, 41f, 40f)).forEach { (x1, y, x2) ->
                drawLine(CloudWhite, Offset(x1, y), Offset(x2, y), strokeWidth = s.width, cap = StrokeCap.Round)
            }
        }
        WeatherIcon.WINDY -> {
            val s = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            WindLines.forEach { drawPath(it, CloudWhite, style = s) }
        }
        WeatherIcon.HAZE -> {
            sun(32f, 26f, 0.8f, rays = false)
            val s = Stroke(4f, cap = StrokeCap.Round)
            listOf(36f to 8f, 44f to 14f, 52f to 20f).forEach { (y, x) ->
                drawLine(Color(0xFFE3C79A), Offset(x, y), Offset(64f - x, y), strokeWidth = s.width, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
fun WeatherIconView(icon: WeatherIcon, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val k = this.size.width / 64f
        scale(k, k, pivot = Offset.Zero) { paint(icon) }
    }
}
