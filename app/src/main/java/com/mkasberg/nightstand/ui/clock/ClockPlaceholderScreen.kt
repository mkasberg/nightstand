package com.mkasberg.nightstand.ui.clock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.mkasberg.nightstand.ui.theme.OutfitFamily
import kotlinx.coroutines.delay
import java.time.Clock
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val TimeFormat = DateTimeFormatter.ofPattern("h:mm")

/** Phase 1 placeholder: a centered time in Outfit Bold. */
@Composable
fun ClockPlaceholderScreen(clock: Clock, modifier: Modifier = Modifier) {
    var now by remember { mutableStateOf(LocalTime.now(clock)) }
    LaunchedEffect(clock) {
        while (true) {
            now = LocalTime.now(clock)
            delay(1_000)
        }
    }
    Box(
        modifier = modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = now.format(TimeFormat),
            color = Color(0xFFF1EDF6),
            style = TextStyle(fontFamily = OutfitFamily, fontSize = 188.sp),
        )
    }
}
