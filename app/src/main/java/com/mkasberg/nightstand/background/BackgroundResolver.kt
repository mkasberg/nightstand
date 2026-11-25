package com.mkasberg.nightstand.background

import com.mkasberg.nightstand.model.BackgroundRotation
import com.mkasberg.nightstand.model.BackgroundSource
import com.mkasberg.nightstand.model.Settings
import java.time.LocalDate

/** Names of the pictures bundled in assets/backgrounds (file `<name>.jpg`). */
val BUNDLED_BACKGROUNDS: List<String> = listOf(
    "glacier-lake-sunset", "granite-dome", "milky-way-peaks", "mountain-lake-twilight", "mountain-reflection",
    "northern-lights-lake", "ocean-sunrise", "palm-silhouettes", "pink-sky-peaks", "rocky-coast-dusk",
    "tropical-beach-sunset",
)

/** The background to show for a date. */
sealed interface BackgroundChoice {
    data class Bundled(val name: String) : BackgroundChoice

    /**
     * Pick an image from [treeUri]: the first by name, or with [BackgroundRotation.DAILY] by [pickDailyImage];
     * then move [shift] entries along the name-sorted list (swiping the clock).
     */
    data class DeviceFolder(val treeUri: String, val rotation: BackgroundRotation, val shift: Int = 0) : BackgroundChoice
}

/** This choice moved [steps] pictures along its list, wrapping around (positive = next). */
fun BackgroundChoice.shifted(steps: Int): BackgroundChoice = when (this) {
    is BackgroundChoice.Bundled -> BackgroundChoice.Bundled(shiftImage(BUNDLED_BACKGROUNDS, name, steps)!!)
    is BackgroundChoice.DeviceFolder -> copy(shift = shift + steps)
}

/**
 * The name [steps] entries after [current] in the name-sorted [imageNames], wrapping around; an unknown
 * [current] counts as the first. Null for an empty list.
 */
fun shiftImage(imageNames: List<String>, current: String?, steps: Int): String? {
    if (imageNames.isEmpty()) return null
    val sorted = imageNames.sorted()
    val i = sorted.indexOf(current).coerceAtLeast(0)
    return sorted[Math.floorMod(i + steps, sorted.size)]
}

/** Single place deciding which background is active; date rules (holidays) can be added later. */
interface BackgroundResolver {
    fun resolve(date: LocalDate, settings: Settings): BackgroundChoice
}

/**
 * Settings-based resolver. A bundled source with DAILY rotation cycles through the bundled pictures by
 * date; an unknown bundled name falls back to the first bundled picture.
 */
class DefaultBackgroundResolver : BackgroundResolver {
    override fun resolve(date: LocalDate, settings: Settings): BackgroundChoice =
        when (val source = settings.background) {
            is BackgroundSource.DeviceFolder -> BackgroundChoice.DeviceFolder(source.treeUri, settings.rotation)
            is BackgroundSource.Bundled -> {
                val name = if (settings.rotation == BackgroundRotation.DAILY) {
                    pickDailyImage(BUNDLED_BACKGROUNDS, date)!!
                } else {
                    source.name.takeIf { it in BUNDLED_BACKGROUNDS } ?: BUNDLED_BACKGROUNDS.first()
                }
                BackgroundChoice.Bundled(name)
            }
        }
}

/**
 * Stable within a day; advances by one entry per day (epoch day modulo the size) over the
 * name-sorted list, so the order does not depend on listing order. Null for an empty list.
 */
fun pickDailyImage(imageNames: List<String>, date: LocalDate): String? {
    if (imageNames.isEmpty()) return null
    val sorted = imageNames.sorted()
    return sorted[Math.floorMod(date.toEpochDay(), sorted.size.toLong()).toInt()]
}
