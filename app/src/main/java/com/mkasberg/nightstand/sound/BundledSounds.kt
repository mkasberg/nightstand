package com.mkasberg.nightstand.sound

import androidx.annotation.RawRes
import com.mkasberg.nightstand.R
import com.mkasberg.nightstand.model.AlarmSound
import com.mkasberg.nightstand.model.DEFAULT_BUNDLED_SOUND

/**
 * A sound shipped in the app: [id] is what alarms store, [rawRes] the resource in `res/raw`, [credit] who
 * made it and its license, as shown on the Credits screen.
 */
data class BundledSound(val id: String, val displayName: String, @RawRes val rawRes: Int, val credit: String)

private const val MACLEOD = "Kevin MacLeod (incompetech.com) · CC BY 4.0"
private const val ORIGINAL = "Made for Nightstand · CC0"

/**
 * Catalog of bundled alarm sounds. The songs are by Kevin MacLeod (incompetech.com), licensed under
 * CC BY 4.0 (see `assets/licenses/CC-BY-4.0-Kevin-MacLeod.txt`); the short tones are synthesized by
 * `tools/generate_sounds.py` (original, CC0).
 */
object BundledSounds {
    val all: List<BundledSound> = listOf(
        BundledSound(DEFAULT_BUNDLED_SOUND, "Blippy Trance", R.raw.sound_blippy_trance, MACLEOD),
        BundledSound("bit-quest", "Bit Quest", R.raw.sound_bit_quest, MACLEOD),
        BundledSound("how-it-begins", "How it Begins", R.raw.sound_how_it_begins, MACLEOD),
        BundledSound("kawai-kitsune", "Kawai Kitsune", R.raw.sound_kawai_kitsune, MACLEOD),
        BundledSound("soft-chime", "Soft Chime", R.raw.sound_soft_chime, ORIGINAL),
        BundledSound("marimba", "Marimba", R.raw.sound_marimba, ORIGINAL),
        BundledSound("classic-beep", "Classic Beep", R.raw.sound_classic_beep, ORIGINAL),
    )

    /** The sound with [id]; an unknown id falls back to the default so an alarm never ends up silent. */
    fun byId(id: String): BundledSound = all.firstOrNull { it.id == id } ?: all.first()

    /** Human name of [sound] for lists and summaries. */
    fun displayName(sound: AlarmSound): String = when (sound) {
        is AlarmSound.Bundled -> all.firstOrNull { it.id == sound.name }?.displayName ?: sound.name
        is AlarmSound.DeviceFile -> "Device file"
    }
}
