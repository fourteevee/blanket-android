// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.fourteevee.blanket.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.fourteevee.blanket.BlanketApp
import io.github.fourteevee.blanket.data.Catalog
import io.github.fourteevee.blanket.data.SoundState
import io.github.fourteevee.blanket.data.SoundType
import kotlinx.coroutines.delay

private const val NEW_SOUND = "__new__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(app: BlanketApp, onOpenSettings: () -> Unit) {
    val store = app.store
    val engine = app.engine
    val state by store.state.collectAsStateWithLifecycle()
    val playing by engine.playing.collectAsStateWithLifecycle()
    val sleepAt by engine.sleepAt.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        engine.messages.collect { snackbar.showSnackbar(it) }
    }

    var sheetFor by rememberSaveable { mutableStateOf<String?>(null) }
    var showPresets by rememberSaveable { mutableStateOf(false) }
    var showTimer by rememberSaveable { mutableStateOf(false) }
    var pickTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var newSoundUri by rememberSaveable { mutableStateOf<String?>(null) }
    var renameSound by rememberSaveable { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pickTarget
        pickTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (target == NEW_SOUND) {
            newSoundUri = uri.toString()
        } else {
            store.addLoop(target, displayName(context, uri).substringBeforeLast('.'), uri.toString())
            engine.clearFailures()
        }
    }
    fun pickFile(target: String) {
        pickTarget = target
        picker.launch(arrayOf("audio/*", "application/ogg"))
    }

    val types = Catalog.soundTypes(state)
    val visible = if (state.hideInactive) types.filter { state.soundState(it.id).active } else types

    // Short windows (e.g. a folded phone held sideways): move the player
    // controls into the top bar so more of the screen is left for sounds.
    val compactHeight = LocalConfiguration.current.screenHeightDp < 480

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    var open by remember { mutableStateOf(false) }
                    Row(
                        Modifier.clickable { open = true }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(state.activePreset.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose preset")
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        state.presets.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.name) },
                                leadingIcon = {
                                    if (p.id == state.activePresetId) Icon(Icons.Default.Check, null)
                                    else Spacer(Modifier.size(24.dp))
                                },
                                onClick = {
                                    store.update { it.copy(activePresetId = p.id) }
                                    open = false
                                },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Manage presets…") },
                            leadingIcon = { Icon(Icons.Default.Edit, null) },
                            onClick = { open = false; showPresets = true },
                        )
                    }
                },
                actions = {
                    if (compactHeight) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Volume")
                        Slider(
                            value = state.masterVolume,
                            onValueChange = { v -> store.update { it.copy(masterVolume = v) } },
                            modifier = Modifier.width(220.dp).padding(horizontal = 8.dp),
                        )
                        FilledIconToggleButton(checked = playing, onCheckedChange = { engine.toggle() }) {
                            Icon(
                                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                            )
                        }
                    }
                    TimerAction(sleepAt) { showTimer = true }
                    var menu by remember { mutableStateOf(false) }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Hide inactive sounds") },
                            trailingIcon = { if (state.hideInactive) Icon(Icons.Default.Check, null) },
                            onClick = { store.update { it.copy(hideInactive = !it.hideInactive) }; menu = false },
                        )
                        DropdownMenuItem(
                            text = { Text("Reset volumes") },
                            onClick = {
                                store.update { s ->
                                    val p = s.activePreset
                                    val reset = p.copy(sounds = p.sounds.mapValues { (_, v) -> v.copy(volume = 0.5f) })
                                    s.copy(presets = s.presets.map { if (it.id == p.id) reset else it })
                                }
                                menu = false
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            leadingIcon = { Icon(Icons.Default.Settings, null) },
                            onClick = { menu = false; onOpenSettings() },
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (!compactHeight) BottomAppBar(
                actions = {
                    Icon(
                        Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Volume",
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                    )
                    Slider(
                        value = state.masterVolume,
                        onValueChange = { v -> store.update { it.copy(masterVolume = v) } },
                        modifier = Modifier.weight(1f).padding(end = 16.dp),
                    )
                },
                floatingActionButton = {
                    FloatingActionButton(onClick = { engine.toggle() }) {
                        Icon(
                            if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 300.dp),
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(visible, key = { it.id }) { type ->
                SoundCard(
                    type = type,
                    st = state.soundState(type.id),
                    onToggle = { on -> store.updateSound(type.id) { it.copy(active = on) } },
                    onVolume = { v -> store.updateSound(type.id) { it.copy(volume = v, active = true) } },
                    onOpenVariants = { sheetFor = type.id },
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedCard(
                    onClick = { pickFile(NEW_SOUND) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Add custom sound", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Use any audio file on your device as a new looping sound",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }

    sheetFor?.let { id ->
        val type = types.firstOrNull { it.id == id }
        if (type == null) {
            sheetFor = null
        } else {
            VariantSheet(
                type = type,
                selected = type.resolve(state.soundState(id).variant)?.id,
                onSelect = { vid ->
                    store.updateSound(id) { it.copy(variant = vid, active = true) }
                    engine.clearFailures()
                },
                onAddLoop = { pickFile(id) },
                onDeleteLoop = { store.deleteLoop(it) },
                onRename = { renameSound = id },
                onDeleteSound = { store.deleteCustomSound(id); sheetFor = null },
                onDismiss = { sheetFor = null },
            )
        }
    }

    newSoundUri?.let { uriString ->
        val fileName = remember(uriString) { displayName(context, Uri.parse(uriString)) }
        TextInputDialog(
            title = "New custom sound",
            label = "Name",
            initial = fileName.substringBeforeLast('.'),
            confirm = "Add",
            onConfirm = { name ->
                store.addCustomSound(name.ifBlank { fileName }, fileName, uriString)
                engine.clearFailures()
                newSoundUri = null
            },
            onDismiss = { newSoundUri = null },
        )
    }

    renameSound?.let { id ->
        val current = state.customSounds.firstOrNull { it.id == id }?.name.orEmpty()
        TextInputDialog(
            title = "Rename sound", label = "Name", initial = current, confirm = "Rename",
            onConfirm = { store.renameCustomSound(id, it.ifBlank { current }); renameSound = null },
            onDismiss = { renameSound = null },
        )
    }

    if (showPresets) PresetsDialog(app, onDismiss = { showPresets = false })

    if (showTimer) {
        TimerDialog(
            active = sleepAt != null,
            onPick = { engine.setSleepTimer(it); showTimer = false },
            onCancelTimer = { engine.cancelSleepTimer(); showTimer = false },
            onDismiss = { showTimer = false },
        )
    }
}

@Composable
private fun TimerAction(sleepAt: Long?, onClick: () -> Unit) {
    val remaining by produceState<Long?>(null, sleepAt) {
        while (sleepAt != null) {
            value = (sleepAt - SystemClock.elapsedRealtime()).coerceAtLeast(0)
            delay(1_000)
        }
        value = null
    }
    if (remaining == null) {
        IconButton(onClick = onClick) { Icon(Icons.Outlined.Timer, "Sleep timer") }
    } else {
        TextButton(onClick = onClick) {
            Icon(Icons.Default.Timer, null, Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            val m = (remaining!! + 59_999) / 60_000
            Text(if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m")
        }
    }
}

@Composable
private fun SoundCard(
    type: SoundType,
    st: SoundState,
    onToggle: (Boolean) -> Unit,
    onVolume: (Float) -> Unit,
    onOpenVariants: () -> Unit,
) {
    val active = st.active
    val variant = type.resolve(st.variant)
    ElevatedCard(
        colors = if (active) CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) else CardDefaults.elevatedCardColors(),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledIconToggleButton(
                checked = active,
                onCheckedChange = onToggle,
                modifier = Modifier.size(52.dp),
                colors = IconButtonDefaults.filledIconToggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Icon(painterResource(type.icon), contentDescription = type.name, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        type.name, style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Row(
                    Modifier
                        .clickable(onClick = onOpenVariants)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.LibraryMusic, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        (variant?.label ?: "No loop") +
                            if (type.variants.size > 1) "  ·  ${type.variants.size} loops" else "",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Default.ArrowDropDown, "Choose loop", Modifier.size(18.dp))
                }
                Slider(
                    value = st.volume,
                    onValueChange = onVolume,
                    modifier = Modifier.height(32.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VariantSheet(
    type: SoundType,
    selected: String?,
    onSelect: (String) -> Unit,
    onAddLoop: () -> Unit,
    onDeleteLoop: (String) -> Unit,
    onRename: () -> Unit,
    onDeleteSound: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
      // Scrollable so it fits a folded phone held sideways.
      Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(
            type.name, style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        Text(
            "Choose which loop plays for this sound",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(8.dp))
        type.variants.forEach { v ->
            ListItem(
                headlineContent = { Text(v.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = if (v.custom) ({ Text("Your file") }) else null,
                leadingContent = { RadioButton(selected = v.id == selected, onClick = { onSelect(v.id) }) },
                trailingContent = if (v.custom) ({
                    IconButton(onClick = { onDeleteLoop(v.id) }) { Icon(Icons.Default.Delete, "Remove loop") }
                }) else null,
                modifier = Modifier.clickable { onSelect(v.id) },
            )
        }
        ListItem(
            headlineContent = { Text("Add your own loop…") },
            supportingContent = { Text("Pick an audio file to use as another ${type.name.lowercase()} loop") },
            leadingContent = { Icon(Icons.Default.Add, null, Modifier.padding(horizontal = 12.dp)) },
            modifier = Modifier.clickable(onClick = onAddLoop),
        )
        if (type.custom) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            ListItem(
                headlineContent = { Text("Rename sound") },
                leadingContent = { Icon(Icons.Default.Edit, null, Modifier.padding(horizontal = 12.dp)) },
                modifier = Modifier.clickable(onClick = onRename),
            )
            ListItem(
                headlineContent = { Text("Delete sound") },
                leadingContent = { Icon(Icons.Default.Delete, null, Modifier.padding(horizontal = 12.dp)) },
                modifier = Modifier.clickable(onClick = onDeleteSound),
            )
        }
        Spacer(Modifier.height(24.dp))
      }
    }
}

@Composable
private fun PresetsDialog(app: BlanketApp, onDismiss: () -> Unit) {
    val store = app.store
    val state by store.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<String?>(null) } // preset id, or NEW_SOUND for new
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Presets") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                state.presets.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = p.id == state.activePresetId,
                            onClick = { store.update { it.copy(activePresetId = p.id) } },
                        )
                        Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { editing = p.id }) { Icon(Icons.Default.Edit, "Rename") }
                        if (state.presets.size > 1) {
                            IconButton(onClick = { store.deletePreset(p.id) }) { Icon(Icons.Default.Delete, "Delete") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { editing = NEW_SOUND }) { Text("New preset") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
    editing?.let { id ->
        val isNew = id == NEW_SOUND
        val current = state.presets.firstOrNull { it.id == id }?.name.orEmpty()
        TextInputDialog(
            title = if (isNew) "New preset" else "Rename preset",
            label = "Name",
            initial = if (isNew) "" else current,
            confirm = if (isNew) "Create" else "Rename",
            onConfirm = { name ->
                val n = name.trim().ifEmpty { if (isNew) "Preset ${state.presets.size + 1}" else current }
                if (isNew) store.addPreset(n) else store.renamePreset(id, n)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun TimerDialog(active: Boolean, onPick: (Int) -> Unit, onCancelTimer: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sleep timer") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Fade out and stop playback after:",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                (if (io.github.fourteevee.blanket.BuildConfig.DEBUG) listOf(1) else emptyList<Int>())
                    .plus(listOf(15, 30, 45, 60, 90, 120, 180)).forEach { m ->
                    Text(
                        if (m == 1) "1 minute" else if (m < 60) "$m minutes" else if (m % 60 == 0) "${m / 60} hour${if (m > 60) "s" else ""}" else "${m / 60}h ${m % 60}m",
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(m) }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        },
        confirmButton = {
            if (active) TextButton(onClick = onCancelTimer) { Text("Turn off timer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initial: String,
    confirm: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(label) }, singleLine = true)
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun displayName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "Custom loop"
