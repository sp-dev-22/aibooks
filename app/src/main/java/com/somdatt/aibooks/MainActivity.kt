package com.somdatt.aibooks

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.ui.AppRoot
import com.somdatt.aibooks.ui.theme.AiBooksTheme
import com.somdatt.aibooks.util.Locales

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as AiBooksApp).container

        setContent {
            val settings by container.settings.settings.collectAsState(initial = AppSettings())

            LaunchedEffect(settings.uiLanguage) {
                Locales.apply(settings.uiLanguage)
            }

            AiBooksTheme {
                AppRoot(container)
            }
            NotificationPermission()
        }
    }
}

@Composable
private fun NotificationPermission() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { }
        LaunchedEffect(Unit) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
