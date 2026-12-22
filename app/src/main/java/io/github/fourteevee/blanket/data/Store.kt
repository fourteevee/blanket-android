// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.fourteevee.blanket.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** App state persisted as a single JSON file. */
class Store(context: Context, scope: CoroutineScope) {
    private val file = File(context.filesDir, "state.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppState> = _state.asStateFlow()

    init {
        @OptIn(FlowPreview::class)
        scope.launch(Dispatchers.IO) {
            _state.drop(1).debounce(400).collect { save(it) }
        }
    }

    private fun load(): AppState = try {
        if (file.exists()) json.decodeFromString<AppState>(file.readText()) else AppState()
    } catch (e: Exception) {
        Log.w(TAG, "Could not read saved state, starting fresh", e)
        AppState()
    }

    private fun save(state: AppState) {
        try {
            val tmp = File(file.parentFile, "state.json.tmp")
            tmp.writeText(json.encodeToString(AppState.serializer(), state))
            tmp.renameTo(file)
        } catch (e: Exception) {
            Log.w(TAG, "Could not save state", e)
        }
    }

    fun update(block: (AppState) -> AppState) = _state.update(block)

    // Sound edits always apply to the active preset.
    fun updateSound(typeId: String, block: (SoundState) -> SoundState) = update { s ->
        val preset = s.activePreset
        val current = preset.sounds[typeId] ?: SoundState()
        val next = preset.copy(sounds = preset.sounds + (typeId to block(current)))
        s.copy(presets = s.presets.map { if (it.id == preset.id) next else it })
    }

    fun addPreset(name: String) = update { s ->
        val p = Preset(UUID.randomUUID().toString(), name)
        s.copy(presets = s.presets + p, activePresetId = p.id)
    }

    fun renamePreset(id: String, name: String) = update { s ->
        s.copy(presets = s.presets.map { if (it.id == id) it.copy(name = name) else it })
    }

    fun deletePreset(id: String) = update { s ->
        if (s.presets.size <= 1) return@update s
        val rest = s.presets.filterNot { it.id == id }
        s.copy(presets = rest, activePresetId = if (s.activePresetId == id) rest.first().id else s.activePresetId)
    }

    fun addCustomSound(name: String, loopName: String, uri: String): String {
        val soundId = "custom-" + UUID.randomUUID()
        val loop = CustomLoop("custom:" + UUID.randomUUID(), soundId, loopName, uri)
        update { it.copy(customSounds = it.customSounds + CustomSound(soundId, name), customLoops = it.customLoops + loop) }
        updateSound(soundId) { it.copy(active = true, variant = loop.id) }
        return soundId
    }

    fun renameCustomSound(id: String, name: String) = update { s ->
        s.copy(customSounds = s.customSounds.map { if (it.id == id) it.copy(name = name) else it })
    }

    fun deleteCustomSound(id: String) = update { s ->
        s.copy(
            customSounds = s.customSounds.filterNot { it.id == id },
            customLoops = s.customLoops.filterNot { it.typeId == id },
            presets = s.presets.map { it.copy(sounds = it.sounds - id) },
        )
    }

    fun addLoop(typeId: String, name: String, uri: String): String {
        val loop = CustomLoop("custom:" + UUID.randomUUID(), typeId, name, uri)
        update { it.copy(customLoops = it.customLoops + loop) }
        updateSound(typeId) { it.copy(variant = loop.id, active = true) }
        return loop.id
    }

    fun deleteLoop(loopId: String) = update { s ->
        s.copy(customLoops = s.customLoops.filterNot { it.id == loopId })
    }

    private companion object {
        const val TAG = "BlanketStore"
    }
}
