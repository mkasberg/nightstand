package com.mkasberg.nightstand.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The HTML prototype is drawn at 960 x 480 physical pixels; the device is 195 dpi, so one prototype px is
 * 160/195 dp. These helpers let layouts quote prototype numbers directly: `24.pd` is 24 prototype px.
 */
private const val PX_PER_DP = 195f / 160f

/** Prototype px to dp. */
val Int.pd: Dp get() = (this / PX_PER_DP).dp
val Double.pd: Dp get() = (this.toFloat() / PX_PER_DP).dp

/** Prototype px to sp (assumes font scale 1). */
val Int.ps: TextUnit get() = (this / PX_PER_DP).sp
val Double.ps: TextUnit get() = (this.toFloat() / PX_PER_DP).sp
