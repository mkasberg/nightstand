package com.mkasberg.nightstand.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun circle(cx: Number, cy: Number, r: Number): String =
    "M${cx.toDouble() - r.toDouble()} ${cy}a$r $r 0 1 0 ${r.toDouble() * 2} 0a$r $r 0 1 0 ${-r.toDouble() * 2} 0z"

private fun rect(x: Number, y: Number, w: Number, h: Number, r: Number): String {
    val rr = r.toDouble()
    val xx = x.toDouble()
    val yy = y.toDouble()
    val ww = w.toDouble()
    val hh = h.toDouble()
    return "M${xx + rr} ${yy}h${ww - 2 * rr}a$rr $rr 0 0 1 $rr $rr" +
        "v${hh - 2 * rr}a$rr $rr 0 0 1 ${-rr} ${rr}h${-(ww - 2 * rr)}a$rr $rr 0 0 1 ${-rr} ${-rr}" +
        "v${-(hh - 2 * rr)}a$rr $rr 0 0 1 $rr ${-rr}z"
}

/** Line icons on a 24-unit grid, stroke 2, round caps (the prototype's Lucide-style set). */
enum class NsIcon(vararg val paths: String) {
    BELL("M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9", "M10.3 21a1.94 1.94 0 0 0 3.4 0"),
    ALARM(circle(12, 13, 8), "M12 9v4l2 2M5 3 2 6M22 6l-3-3"),
    SLIDERS("M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12", circle(16, 6, 2), circle(10, 12, 2), circle(18, 18, 2)),
    MOON("M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z"),
    APPS(rect(4, 4, 6, 6, 1.5), rect(14, 4, 6, 6, 1.5), rect(4, 14, 6, 6, 1.5), rect(14, 14, 6, 6, 1.5)),
    BACK("M15 18l-6-6 6-6"),
    CHEVRON("M9 18l6-6-6-6"),
    UP("M6 15l6-6 6 6"),
    DOWN("M6 9l6 6 6-6"),
    IMAGE(rect(3, 5, 18, 14, 2), circle(9, 10, 2), "M21 16l-5-5-9 8"),
    MUSIC("M9 18V5l11-2v13", circle(6, 18, 3), circle(17, 16, 3)),
    SEARCH(circle(11, 11, 7), "M20 20l-4-4"),
    PLUS("M12 5v14M5 12h14"),
    MINUS("M5 12h14"),
    CLOSE("M6 6l12 12M18 6 6 18"),
    CHECK("M5 12l5 5 9-10"),
    SUNRISE("M12 2v4M4.9 8.9l1.4 1.4M2 16h2M20 16h2M17.7 10.3l1.4-1.4M22 20H2M16 16a4 4 0 0 0-8 0"),
    SPEAKER("M11 5 6 9H3v6h3l5 4z", "M15.5 8.5a5 5 0 0 1 0 7M18.5 5.5a9 9 0 0 1 0 13"),
    CLOUD("M7 18h10a4 4 0 0 0 .6-8A6 6 0 0 0 6 11a3.5 3.5 0 0 0 1 7z"),
    HOME("M4 11l8-7 8 7v9H4z"),
    PLAY("M8 5v14l11-7z"),
    STOP(rect(6, 6, 12, 12, 2)),
    TRASH("M4 7h16M10 11v6M14 11v6M5 7l1 13h12l1-13M9 7V4h6v3"),
    FOLDER("M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"),
    ;

    internal val parsed: List<Path> by lazy { paths.map { PathParser().parsePathString(it).toPath() } }
}

/** Draws [icon] with a 2-unit stroke scaled to [size]. */
@Composable
fun NsIconView(
    icon: NsIcon,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    strokeWidth: Float = 2f,
) {
    Canvas(modifier.size(size)) {
        val s = this.size.width / 24f
        scale(s, s, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            icon.parsed.forEach { drawPath(it, tint, style = stroke) }
        }
    }
}

