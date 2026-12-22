// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.fourteevee.blanket.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.fourteevee.blanket.BlanketApp
import io.github.fourteevee.blanket.BuildConfig
import io.github.fourteevee.blanket.data.Catalog

const val SOURCE_URL = "https://github.com/fourteevee/blanket-android"
const val UPSTREAM_URL = "https://github.com/rafaelmardojai/blanket"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(app: BlanketApp, onBack: () -> Unit) {
    val store = app.store
    val state by store.state.collectAsStateWithLifecycle()
    val battery by app.engine.powerGuard.battery.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun open(url: String) = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    LaunchedEffect(Unit) { app.engine.powerGuard.refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
      // Keep lines readable on wide screens such as an unfolded Pixel Fold.
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(modifier = Modifier.widthIn(max = 720.dp), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp)) {
            item { Header("Power saving mode") }
            item {
                ListItem(
                    headlineContent = { Text("Stop at low battery") },
                    supportingContent = {
                        Text("Stop playback automatically when the battery drops to ${state.batteryThreshold}% and the phone isn't charging")
                    },
                    trailingContent = {
                        Switch(state.batterySaver, { on -> store.update { it.copy(batterySaver = on) } })
                    },
                    modifier = Modifier.clickable { store.update { it.copy(batterySaver = !it.batterySaver) } },
                )
            }
            if (state.batterySaver) {
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            "Stop at ${state.batteryThreshold}%",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Slider(
                            value = state.batteryThreshold.toFloat(),
                            onValueChange = { v -> store.update { it.copy(batteryThreshold = v.toInt()) } },
                            valueRange = 5f..50f,
                            steps = 8,
                        )
                        Text(
                            "Battery now: ${battery.percent}%" + if (battery.charging) " (charging)" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                ListItem(
                    headlineContent = { Text("Stop when Battery Saver turns on") },
                    supportingContent = { Text("Also stop playback when Android's own Battery Saver is switched on") },
                    trailingContent = {
                        Switch(state.stopOnSystemSaver, { on -> store.update { it.copy(stopOnSystemSaver = on) } })
                    },
                    modifier = Modifier.clickable { store.update { it.copy(stopOnSystemSaver = !it.stopOnSystemSaver) } },
                )
            }

            item { Header("Playback") }
            item {
                ListItem(
                    headlineContent = { Text("Play alongside other apps") },
                    supportingContent = { Text("Keep playing when music, podcasts or videos start in another app") },
                    trailingContent = {
                        Switch(state.mixWithOthers, { on -> store.update { it.copy(mixWithOthers = on) } })
                    },
                    modifier = Modifier.clickable { store.update { it.copy(mixWithOthers = !it.mixWithOthers) } },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Pause when headphones disconnect") },
                    trailingContent = {
                        Switch(state.pauseOnNoisy, { on -> store.update { it.copy(pauseOnNoisy = on) } })
                    },
                    modifier = Modifier.clickable { store.update { it.copy(pauseOnNoisy = !it.pauseOnNoisy) } },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Background playback") },
                    supportingContent = {
                        Text(
                            "Blanket keeps playing with the screen off or the app closed, controlled from its notification. " +
                                "If your phone still stops it, tap here and allow Blanket to run unrestricted."
                        )
                    },
                    modifier = Modifier.clickable {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    },
                )
            }

            item { Header("About") }
            item {
                ListItem(
                    headlineContent = { Text("Blanket for Android ${BuildConfig.VERSION_NAME}") },
                    supportingContent = {
                        Text(
                            "An unofficial Android port of Blanket by Rafael Mardojai CM. " +
                                "Free software under the GNU GPL v3 or later."
                        )
                    },
                    modifier = Modifier.clickable { open(UPSTREAM_URL) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Source code") },
                    supportingContent = { Text(SOURCE_URL.removePrefix("https://")) },
                    modifier = Modifier.clickable { open(SOURCE_URL) },
                )
            }

            item { Header("Sound credits") }
            item {
                Text(
                    "\"Distant\", \"Behind a window\" and the other built-in variants are edited from these recordings " +
                        "and keep their licenses. The generated noises (brown, blue, grey…) are CC0.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            items(Catalog.credits) { c ->
                ListItem(
                    headlineContent = { Text("${c.sound} — ${c.author}") },
                    supportingContent = {
                        Text(c.license + (c.editor?.let { " · edited by $it" } ?: ""))
                    },
                    modifier = Modifier.clickable { open(c.url) },
                )
            }
        }
      }
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
    )
}
