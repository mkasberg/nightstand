package com.mkasberg.nightstand.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import coil3.compose.rememberAsyncImagePainter
import com.mkasberg.nightstand.background.BackgroundChoice
import com.mkasberg.nightstand.background.DeviceFolderImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Painter for a bundled picture (loaded by Coil from the app's assets). */
@Composable
fun rememberBundledPainter(name: String): Painter =
    rememberAsyncImagePainter(model = "file:///android_asset/backgrounds/$name.jpg")

/** Painter for the resolved background; null while a device folder is still being scanned. */
@Composable
fun rememberBackgroundPainter(choice: BackgroundChoice?): Painter? {
    val context = LocalContext.current
    return when (choice) {
        null -> null
        is BackgroundChoice.Bundled -> rememberBundledPainter(choice.name)
        is BackgroundChoice.ForHoliday ->
            rememberAsyncImagePainter(model = "file:///android_asset/holidays/${choice.holiday.image}.jpg")
        is BackgroundChoice.DeviceFolder -> {
            val uri by produceState<Uri?>(null, choice) {
                value = withContext(Dispatchers.IO) { DeviceFolderImages.pick(context, choice.treeUri, choice.slot, choice.shift) }
            }
            uri?.let { rememberAsyncImagePainter(model = it) }
        }
    }
}
