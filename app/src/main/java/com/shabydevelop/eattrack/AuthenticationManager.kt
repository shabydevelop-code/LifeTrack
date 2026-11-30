package com.shabydevelop.eattrack

import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

internal class AuthenticationManager(private val activity: FragmentActivity) : IdentityAuthenticator {
    override fun authenticate(result: (Boolean) -> Unit): AuthenticationRequest {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(value: BiometricPrompt.AuthenticationResult) { result(true) }
                override fun onAuthenticationError(code: Int, message: CharSequence) { result(false) }
            })
        val info = BiometricPrompt.PromptInfo.Builder().setTitle("אימות זהות")
            .setSubtitle("כניסה לאזור אישי")
            .setDeviceCredentialAllowed(true).build()
        prompt.authenticate(info)
        return AuthenticationRequest { prompt.cancelAuthentication() }
    }
}

@Composable
internal fun WeightAccess(): Pair<Boolean, () -> Unit> {
    val activity = LocalContext.current as FragmentActivity
    val manager = remember(activity) { AuthenticationManager(activity) }
    val lifecycle = remember(activity) { PlatformLifecycle(activity) }
    var unlocked by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf(true) }
    var pending by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf<AuthenticationRequest?>(null) }
    DisposableEffect(activity) {
        val remove = lifecycle.observeStop { unlocked = false; pending = false; request?.cancel() }
        onDispose { active = false; unlocked = false; request?.cancel(); remove() }
    }
    return unlocked to {
        if (unlocked) unlocked = false
        else if (!pending) {
            pending = true
            request = manager.authenticate { success ->
                if (active && pending) { pending = false; unlocked = success && lifecycle.isStarted }
            }
        }
    }
}
