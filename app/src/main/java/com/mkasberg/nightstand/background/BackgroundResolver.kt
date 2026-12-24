package com.mkasberg.nightstand.background

import com.mkasberg.nightstand.model.BackgroundRotation
import com.mkasberg.nightstand.model.BackgroundSource
import com.mkasberg.nightstand.model.Settings
import java.time.LocalDate
import java.time.LocalDateTime

/** Names of the pictures bundled in assets/backgrounds (file `<name>.jpg`), from their credits. */
val BUNDLED_BACKGROUNDS: List<String> = BUNDLED_BACKGROUND_CREDITS.map { it.name }

/** The background to show at a given time. */
sealed interface BackgroundChoice {
    data class Bundled(val name: String) : BackgroundChoice

    /**
     * Pick an image from [treeUri]: the first by name, or when rotating ([slot] not null) by
     * [pickRotatingImage]; then move [shift] entries along the name-sorted list (swiping the clock).
     */
    data class DeviceFolder(val treeUri: String, val slot: Long?, val shift: Int = 0) : BackgroundChoice

    /** The painting for a holiday, from `assets/holidays`. The clock uses its own layout beside it. */
    data class ForHoliday(val holiday: Holiday) : BackgroundChoice
}

/** This choice moved [steps] pictures along its list, wrapping around (positive = next). A holiday has only one. */
fun BackgroundChoice.shifted(steps: Int): BackgroundChoice = when (this) {
    is BackgroundChoice.Bundled -> BackgroundChoice.Bundled(shiftImage(BUNDLED_BACKGROUNDS, name, steps)!!)
    is BackgroundChoice.DeviceFolder -> copy(shift = shift + steps)
    is BackgroundChoice.ForHoliday -> this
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

/** Single place deciding which background is active, including date rules (holidays). */
interface BackgroundResolver {
    fun resolve(time: LocalDateTime, settings: Settings): BackgroundChoice
}

/**
 * Settings-based resolver. With holiday images on, a [Holiday] replaces the usual picture all day. A bundled source with DAILY or HOURLY rotation cycles through the bundled
 * pictures by [rotationSlot]; an unknown bundled name falls back to the first bundled picture.
 */
class DefaultBackgroundResolver : BackgroundResolver {
    override fun resolve(time: LocalDateTime, settings: Settings): BackgroundChoice {
        if (settings.holidayImages) {
            HolidayCalendar.on(time.toLocalDate())?.let { return BackgroundChoice.ForHoliday(it) }
        }
        val slot = rotationSlot(settings.rotation, time)
        return when (val source = settings.background) {
            is BackgroundSource.DeviceFolder -> BackgroundChoice.DeviceFolder(source.treeUri, slot)
            is BackgroundSource.Bundled -> BackgroundChoice.Bundled(
                slot?.let { pickRotatingImage(BUNDLED_BACKGROUNDS, it)!! }
                    ?: source.name.takeIf { it in BUNDLED_BACKGROUNDS } ?: BUNDLED_BACKGROUNDS.first(),
            )
        }
    }
}

/**
 * The rotation step at local [time]: the epoch day for DAILY, the hour since the epoch (local day × 24 +
 * hour) for HOURLY, null for NEVER. Consecutive days or hours give consecutive slots.
 */
fun rotationSlot(rotation: BackgroundRotation, time: LocalDateTime): Long? = when (rotation) {
    BackgroundRotation.NEVER -> null
    BackgroundRotation.DAILY -> time.toLocalDate().toEpochDay()
    BackgroundRotation.HOURLY -> time.toLocalDate().toEpochDay() * 24 + time.hour
}

/**
 * The entry for rotation [slot]: one step along the name-sorted list per slot (modulo the size), so the
 * order does not depend on listing order. Null for an empty list.
 */
fun pickRotatingImage(imageNames: List<String>, slot: Long): String? {
    if (imageNames.isEmpty()) return null
    val sorted = imageNames.sorted()
    return sorted[Math.floorMod(slot, sorted.size.toLong()).toInt()]
}

/** [pickRotatingImage] for daily rotation: stable within a day, one step per day. */
fun pickDailyImage(imageNames: List<String>, date: LocalDate): String? = pickRotatingImage(imageNames, date.toEpochDay())
