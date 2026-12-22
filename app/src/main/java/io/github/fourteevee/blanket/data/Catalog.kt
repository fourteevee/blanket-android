// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.fourteevee.blanket.data

import androidx.annotation.DrawableRes
import io.github.fourteevee.blanket.R

/** One loop a sound can play. */
data class Variant(
    val id: String,
    val label: String,
    val uri: String,
    val custom: Boolean = false,
)

data class SoundType(
    val id: String,
    val name: String,
    @param:DrawableRes val icon: Int,
    val variants: List<Variant>,
    val custom: Boolean = false,
) {
    /** The selected loop, falling back to the first one if it is gone. */
    fun resolve(variantId: String): Variant? =
        variants.firstOrNull { it.id == variantId } ?: variants.firstOrNull()
}

data class Credit(
    val sound: String,
    val author: String,
    val editor: String?,
    val license: String,
    val url: String,
)

object Catalog {
    private val labels = mapOf(
        "original" to "Original",
        "distant" to "Distant",
        "window" to "Behind a window",
        "below-deck" to "Below deck",
        "busy" to "Busy",
        "soft" to "Soft",
        "roaring" to "Roaring",
        "roof" to "On the roof",
        "heavy" to "Heavy",
        "indoors" to "Indoors",
        "inside" to "Inside the carriage",
        "rough" to "Rough sea",
        "gusty" to "Gusty",
        "generated" to "Seamless white",
        "blue" to "Blue noise",
        "violet" to "Violet noise",
        "brown" to "Brown noise",
        "deep-brown" to "Deep brown noise",
        "grey" to "Grey noise",
    )

    private fun builtin(id: String, name: String, icon: Int, vararg variants: String) =
        SoundType(
            id = id,
            name = name,
            icon = icon,
            variants = variants.map {
                Variant(it, labels.getValue(it), "asset:///sounds/$id/$it.ogg")
            },
        )

    /** Built-in sounds, in Blanket's order. Must match tools/make_assets.py. */
    val builtins: List<SoundType> = listOf(
        builtin("rain", "Rain", R.drawable.ic_sound_rain, "original", "roof", "heavy", "distant"),
        builtin("storm", "Storm", R.drawable.ic_sound_storm, "original", "indoors", "distant"),
        builtin("wind", "Wind", R.drawable.ic_sound_wind, "original", "indoors", "gusty"),
        builtin("waves", "Waves", R.drawable.ic_sound_waves, "original", "distant", "rough"),
        builtin("stream", "Stream", R.drawable.ic_sound_stream, "original", "distant"),
        builtin("birds", "Birds", R.drawable.ic_sound_birds, "original", "distant"),
        builtin("summer-night", "Summer Night", R.drawable.ic_sound_summer_night, "original", "window"),
        builtin("train", "Train", R.drawable.ic_sound_train, "original", "inside"),
        builtin("boat", "Boat", R.drawable.ic_sound_boat, "original", "below-deck"),
        builtin("city", "City", R.drawable.ic_sound_city, "original", "window", "distant"),
        builtin("coffee-shop", "Coffee Shop", R.drawable.ic_sound_coffee_shop, "original", "window", "busy"),
        builtin("fireplace", "Fireplace", R.drawable.ic_sound_fireplace, "original", "soft", "roaring"),
        builtin("pink-noise", "Pink Noise", R.drawable.ic_sound_pink_noise, "original", "brown", "deep-brown", "grey"),
        builtin("white-noise", "White Noise", R.drawable.ic_sound_white_noise, "original", "generated", "blue", "violet"),
    )

    /** Built-in sounds plus everything the user added. */
    fun soundTypes(state: AppState): List<SoundType> {
        fun loopsFor(typeId: String) = state.customLoops
            .filter { it.typeId == typeId }
            .map { Variant(it.id, it.name, it.uri, custom = true) }

        val base = builtins.map { it.copy(variants = it.variants + loopsFor(it.id)) }
        val custom = state.customSounds.map {
            SoundType(it.id, it.name, R.drawable.ic_sound_sound_wave, loopsFor(it.id), custom = true)
        }
        return base + custom
    }

    /** From upstream SOUNDS_LICENSING.md. */
    val credits = listOf(
        Credit("Birds", "kvgarlic", "Porrumentzio", "CC0", "https://freesound.org/people/kvgarlic/sounds/156826/"),
        Credit("Boat", "Falcet", "Porrumentzio", "CC0", "https://freesound.org/people/Falcet/sounds/439365/"),
        Credit("City", "gezortenplotz", "Porrumentzio", "CC BY", "https://freesound.org/people/gezortenplotz/sounds/44796/"),
        Credit("Coffee Shop", "stephan", null, "Public Domain", "https://soundbible.com/1664-Restaurant-Ambiance.html"),
        Credit("Fireplace", "ezwa", null, "Public Domain", "https://soundbible.com/1543-Fireplace.html"),
        Credit("Pink noise", "Omegatron", null, "CC BY-SA", "https://es.wikipedia.org/wiki/Archivo:Pink_noise.ogg"),
        Credit("Rain", "alex36917", "Porrumentzio", "CC BY", "https://freesound.org/people/alex36917/sounds/524605/"),
        Credit("Summer night", "Lisa Redfern", null, "Public Domain", "https://soundbible.com/2083-Crickets-Chirping-At-Night.html"),
        Credit("Storm", "Digifish music", "Porrumentzio", "CC BY", "https://freesound.org/people/digifishmusic/sounds/41739/"),
        Credit("Stream", "gluckose", null, "CC0", "https://freesound.org/people/gluckose/sounds/333987/"),
        Credit("Train", "SDLx", null, "CC BY 3.0", "https://freesound.org/people/SDLx/sounds/259988/"),
        Credit("Waves", "Luftrum", "Porrumentzio", "CC BY", "https://freesound.org/people/Luftrum/sounds/48412/"),
        Credit("White noise", "Jorge Stolfi", null, "CC BY-SA", "https://commons.wikimedia.org/w/index.php?title=File%3AWhite-noise-sound-20sec-mono-44100Hz.ogg"),
        Credit("Wind", "felix.blume", "Porrumentzio", "CC0", "https://freesound.org/people/felix.blume/sounds/217506/"),
    )
}
