package com.mkasberg.nightstand.testing

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation

/** Echo Show 5 (2nd gen): 960 x 480 px landscape, 195 dpi (about 788 x 394 dp). */
val EchoShow5: DeviceConfig = DeviceConfig.NEXUS_5.copy(
    screenWidth = 960,
    screenHeight = 480,
    xdpi = 195,
    ydpi = 195,
    density = Density.create(195),
    orientation = ScreenOrientation.LANDSCAPE,
)

/** Use in every screenshot test: `@get:Rule val paparazzi = echoShow5Paparazzi()`. */
fun echoShow5Paparazzi(): Paparazzi = Paparazzi(
    deviceConfig = EchoShow5,
    theme = "android:Theme.Material.NoActionBar",
)
