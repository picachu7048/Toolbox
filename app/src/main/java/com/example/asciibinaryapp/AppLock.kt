package com.example.asciibinaryapp

import android.view.WindowManager
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

// This is an access gate. It does not encrypt the SQLite file or exported reports.
internal class AppLock(private val host: FragmentActivity) {
    private val prefs = host.getSharedPreferences("appearance", 0)
    private val methods = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    var enabled by mutableStateOf(prefs.getBoolean("app_lock", false))
        private set
    var locked by mutableStateOf(enabled)
        private set
    private var requestedSetting: Boolean? = null

    private fun message(text: String) = Toast.makeText(host, text, Toast.LENGTH_LONG).show()

    private val prompt = BiometricPrompt(host, ContextCompat.getMainExecutor(host),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                requestedSetting?.let {
                    enabled = it
                    prefs.edit().putBoolean("app_lock", it).apply()
                    protectWindow()
                }
                requestedSetting = null
                locked = false
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                requestedSetting = null
                message(errString.toString())
            }
        })

    init { protectWindow() }

    private fun protectWindow() {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        if (enabled) host.window.addFlags(flag) else host.window.clearFlags(flag)
    }

    fun lock() { if (enabled) locked = true }

    fun authenticate(changeSetting: Boolean = false) {
        if (BiometricManager.from(host).canAuthenticate(methods) != BiometricManager.BIOMETRIC_SUCCESS) {
            message("Set up a supported biometric or screen lock in Android settings first.")
            return
        }
        requestedSetting = if (changeSetting && !locked) !enabled else null
        val title = when (requestedSetting) {
            true -> "Enable Toolbox lock"
            false -> "Disable Toolbox lock"
            null -> "Unlock Toolbox"
        }
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle(title).setAllowedAuthenticators(methods).build())
    }
}

@Composable
internal fun LockScreen(lock: AppLock, exit: () -> Unit) {
    // A modal window also blocks input to the underlying form while returning from a picker.
    if (lock.locked) {
        Dialog(onDismissRequest = exit, properties = DialogProperties(
            dismissOnClickOutside = false, usePlatformDefaultWidth = false
        )) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text("Toolbox is locked", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(12.dp))
                    Text("Use your biometric or Android screen lock.")
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = { lock.authenticate() }) { Text("Unlock") }
                }
            }
        }
    }
}
