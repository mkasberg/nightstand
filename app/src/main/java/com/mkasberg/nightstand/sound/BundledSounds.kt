package com.mkasberg.nightstand.sound

import com.mkasberg.nightstand.model.AlarmSound
import com.mkasberg.nightstand.model.DEFAULT_BUNDLED_SOUND

/** A sound shipped in the app. */
data class BundledSound(val id: String, val displayName: String)

/**
 * Catalog of bundled alarm sounds.
 *
 * Phase 4: the audio files are not in the repository yet (the spec says they are still to be found, CC0);
 * add them as raw resources/assets under these ids when they are.
 */
object BundledSounds {
    val all: List<BundledSound> = listOf(
        BundledSound(DEFAULT_BUNDLED_SOUND, "Default"),
        BundledSound("morning-birds", "Morning Birds"),
        BundledSound("classic-beep", "Classic Beep"),
        BundledSound("soft-chime", "Soft Chime"),
    )

    /** Human name of [sound] for lists and summaries. */
    fun displayName(sound: AlarmSound): String = when (sound) {
        is AlarmSound.Bundled -> all.firstOrNull { it.id == sound.name }?.displayName ?: sound.name
        is AlarmSound.DeviceFile -> "Device file"
    }
}
