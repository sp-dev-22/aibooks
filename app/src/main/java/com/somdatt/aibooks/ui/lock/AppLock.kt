package com.somdatt.aibooks.ui.lock

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.somdatt.aibooks.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the app is currently locked. Reset whenever the app leaves the
 * foreground, so coming back always asks again.
 */
object AppLock {
    private val _locked = MutableStateFlow(true)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    /**
     * Opening a system file picker pauses the activity, which would normally
     * re-arm the lock. The next lock is skipped so returning from the picker
     * does not demand a fresh unlock.
     */
    @Volatile
    private var skipNext = false

    fun skipNextLock() { skipNext = true }

    fun lock() {
        if (skipNext) {
            skipNext = false
            return
        }
        _locked.value = true
    }

    fun unlock() { _locked.value = false }
}

/**
 * Shows the lock screen instead of [content] until the device owner proves
 * who they are, using a fingerprint where one is enrolled and the device
 * PIN, password or pattern otherwise.
 */
@Composable
fun AppLockGate(enabled: Boolean, content: @Composable () -> Unit) {
    val locked by AppLock.locked.collectAsState()
    if (!enabled || !locked) content() else LockScreen()
}

@Composable
private fun LockScreen() {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val lifecycleOwner = LocalLifecycleOwner.current

    var message by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }

    val credentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        working = false
        if (result.resultCode == Activity.RESULT_OK) {
            AppLock.unlock()
        } else {
            message = context.getString(R.string.app_lock_cancelled)
        }
    }

    fun authenticate() {
        message = null
        if (activity == null) {
            message = context.getString(R.string.app_lock_unavailable)
            return
        }

        val allowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        }

        val canUseBiometric = BiometricManager.from(context).canAuthenticate(allowed) ==
            BiometricManager.BIOMETRIC_SUCCESS

        if (canUseBiometric) {
            working = true
            val prompt = BiometricPrompt(
                activity,
                ContextCompat.getMainExecutor(context),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult,
                    ) {
                        working = false
                        AppLock.unlock()
                    }

                    override fun onAuthenticationError(code: Int, errString: CharSequence) {
                        working = false
                        message = errString.toString()
                    }
                },
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(context.getString(R.string.app_lock_title))
                .setSubtitle(context.getString(R.string.app_lock_subtitle))
                .setAllowedAuthenticators(allowed)
                .build()
            prompt.authenticate(info)
            return
        }

        // No usable biometric: fall back to the device PIN / password / pattern.
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val intent = keyguard?.createConfirmDeviceCredentialIntent(
            context.getString(R.string.app_lock_title),
            context.getString(R.string.app_lock_subtitle),
        )
        if (intent != null) {
            working = true
            credentialLauncher.launch(intent)
        } else {
            message = context.getString(R.string.app_lock_unavailable)
        }
    }

    // Retry every time the screen comes back to us. Locking the phone while
    // the prompt is up cancels it without a callback, which used to leave the
    // screen stuck; re-running on resume fixes that.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && AppLock.locked.value) {
                working = false
                authenticate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(R.string.app_lock_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                text = message ?: stringResource(R.string.app_lock_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (working) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(top = 20.dp)
                        .size(24.dp),
                    strokeWidth = 2.dp,
                )
            }
            // Never disabled: a cancelled prompt must always be retryable.
            Button(
                onClick = { authenticate() },
                modifier = Modifier.padding(top = 24.dp),
            ) {
                Text(stringResource(R.string.app_lock_unlock))
            }
        }
    }
}
