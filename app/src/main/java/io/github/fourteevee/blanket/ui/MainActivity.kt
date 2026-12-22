// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.fourteevee.blanket.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import io.github.fourteevee.blanket.BlanketApp

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as BlanketApp

        // The playback notification is how background play is controlled.
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            BlanketTheme {
                var screen by rememberSaveable { mutableStateOf(Screen.Main) }
                BackHandler(screen != Screen.Main) { screen = Screen.Main }
                when (screen) {
                    Screen.Main -> MainScreen(app, onOpenSettings = { screen = Screen.Settings })
                    Screen.Settings -> SettingsScreen(app, onBack = { screen = Screen.Main })
                }
            }
        }
    }

    enum class Screen { Main, Settings }
}

private val BlanketBlue = Color(0xFF1A5FB4)

@Composable
fun BlanketTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> darkColorScheme(
            primary = Color(0xFF99C1F1),
            primaryContainer = Color(0xFF1C3A5E),
            onPrimaryContainer = Color(0xFFD6E6FB),
            secondaryContainer = Color(0xFF2A3442),
        )
        else -> lightColorScheme(
            primary = BlanketBlue,
            primaryContainer = Color(0xFFD6E6FB),
            onPrimaryContainer = Color(0xFF0B2D57),
            secondaryContainer = Color(0xFFE3E9F2),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
