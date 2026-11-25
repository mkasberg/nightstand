package com.mkasberg.nightstand

import android.content.Context
import java.time.Clock

/**
 * Manual dependency container. Later phases add repositories, schedulers, etc.
 * [clock] is injectable so tests can control time.
 */
class AppContainer(
    val appContext: Context,
    val clock: Clock = Clock.systemDefaultZone(),
)
