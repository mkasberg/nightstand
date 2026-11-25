package com.mkasberg.nightstand.sound

import androidx.annotation.RawRes
import com.mkasberg.nightstand.R
import com.mkasberg.nightstand.model.AlarmSound
import com.mkasberg.nightstand.model.DEFAULT_BUNDLED_SOUND

/** A sound shipped in the app: [id] is what alarms store, [rawRes] the resource in `res/raw`. */
data class BundledSound(val id: String, val displayName: String, @RawRes val rawRes: Int)

/**
 * Catalog of bundled alarm sounds. The files are synthesized by `tools/generate_sounds.py`
 * (original, CC0), so there is no third-party licence to track.
 */
object BundledSounds {
    val all: List<BundledSound> = listOf(
        BundledSound(DEFAULT_BUNDLED_SOUND, "Soft Chime", R.raw.sound_soft_chime),
        BundledSound("marimba", "Marimba", R.raw.sound_marimba),
        BundledSound("morning-birds", "Morning Birds", R.raw.sound_morning_birds),
        BundledSound("classic-beep", "Classic Beep", R.raw.sound_classic_beep),
    )

    /** The sound with [id]; an unknown id falls back to the default so an alarm never ends up silent. */
    fun byId(id: String): BundledSound = all.firstOrNull { it.id == id } ?: all.first()

    /** Human name of [sound] for lists and summaries. */
    fun displayName(sound: AlarmSound): String = when (sound) {
        is AlarmSound.Bundled -> all.firstOrNull { it.id == sound.name }?.displayName ?: sound.name
        is AlarmSound.DeviceFile -> "Device file"
    }
}
