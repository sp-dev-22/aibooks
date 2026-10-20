package com.somdatt.aibooks

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import com.somdatt.aibooks.data.model.AppSettings
import com.somdatt.aibooks.playback.TtsEngine
import com.somdatt.aibooks.ui.AppRoot
import com.somdatt.aibooks.ui.lock.AppLock
import com.somdatt.aibooks.ui.lock.AppLockGate
import com.somdatt.aibooks.ui.theme.AiBooksTheme
import com.somdatt.aibooks.util.Locales
import kotlinx.coroutines.flow.map

/**
 * A FragmentActivity because the biometric prompt needs one.
 */
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as AiBooksApp).container

        setContent {
            // Null until the stored settings have actually arrived, so the app
            // never flashes its content before the lock decision is known.
            val settings by container.settings.settings
                .map { it as AppSettings? }
                .collectAsState(initial = null)

            LaunchedEffect(settings?.uiLanguage) {
                settings?.uiLanguage?.let { Locales.apply(it) }
            }

            AiBooksTheme {
                val loaded = settings
                if (loaded == null) {
                    Box(Modifier.fillMaxSize())
                } else {
                    AppLockGate(enabled = loaded.appLock) {
                        AppRoot(container)
                    }
                }
            }

            // Warm the speech engine once the first frame is up, so tapping
            // Read aloud later does not pay for binding to it.
            LaunchedEffect(Unit) { TtsEngine.warmUp(applicationContext) }

            NotificationPermission()
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app always re-arms the lock.
        AppLock.lock()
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
