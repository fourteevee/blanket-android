// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.fourteevee.blanket.data

import kotlinx.serialization.Serializable

/** How one sound is set up inside a preset. */
@Serializable
data class SoundState(
    val volume: Float = 0.5f,
    val active: Boolean = false,
    /** Id of the selected loop; see [Variant.id]. */
    val variant: String = "original",
)

@Serializable
data class Preset(
    val id: String,
    val name: String,
    val sounds: Map<String, SoundState> = emptyMap(),
)

/** A sound the user added that has no built-in loops of its own. */
@Serializable
data class CustomSound(val id: String, val name: String)

/** A user-provided audio file attached to a sound type as an extra loop. */
@Serializable
data class CustomLoop(
    val id: String,
    val typeId: String,
    val name: String,
    val uri: String,
)

@Serializable
data class AppState(
    val masterVolume: Float = 1f,
    val presets: List<Preset> = listOf(Preset(DEFAULT_PRESET, "Default")),
    val activePresetId: String = DEFAULT_PRESET,
    val customSounds: List<CustomSound> = emptyList(),
    val customLoops: List<CustomLoop> = emptyList(),
    // Power saving mode
    val batterySaver: Boolean = false,
    val batteryThreshold: Int = 15,
    val stopOnSystemSaver: Boolean = false,
    // Playback
    val mixWithOthers: Boolean = false,
    val pauseOnNoisy: Boolean = true,
    val hideInactive: Boolean = false,
) {
    val activePreset: Preset
        get() = presets.firstOrNull { it.id == activePresetId } ?: presets.first()

    fun soundState(typeId: String): SoundState =
        activePreset.sounds[typeId] ?: SoundState()

    companion object {
        const val DEFAULT_PRESET = "default"
    }
}
