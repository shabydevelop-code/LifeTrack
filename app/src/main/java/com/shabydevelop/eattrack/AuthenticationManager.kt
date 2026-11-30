package com.shabydevelop.eattrack

import androidx.biometric.BiometricPrompt
import androidx.biometric.BiometricManager
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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

internal class ProtectedSessionViewModel : androidx.lifecycle.ViewModel() {
    var unlocked by mutableStateOf(false)
        private set
    fun unlock() { unlocked = true }
    fun lock() { unlocked = false }
    override fun onCleared() { lock() }
}

@Composable
internal fun ProtectedArea(inline: Boolean = false, content: @Composable () -> Unit) {
    val activity = LocalContext.current as FragmentActivity
    val manager = remember(activity) { AuthenticationManager(activity) }
    val lifecycle = remember(activity) { PlatformLifecycle(activity) }
    val session = remember { ProtectedSessionViewModel() }
    var pending by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf<AuthenticationRequest?>(null) }
    var active by remember { mutableStateOf(true) }
    DisposableEffect(activity) {
        val removeObserver = lifecycle.observeStop { session.lock() }
        onDispose {
            active = false
            session.lock()
            removeObserver()
            prompt?.cancel()
        }
    }
    if (session.unlocked) content() else Column((if (inline) Modifier.fillMaxWidth() else Modifier.fillMaxSize()).padding(UiSpacing.screen),
        verticalArrangement = Arrangement.spacedBy(UiSpacing.normal)) {
        Text(if (inline) "מגמות משקל — אזור מוגן" else "אזור אישי מוגן", style = UiTypography.sectionTitle)
        Text("יש לאמת את הזהות באמצעות נעילת המכשיר.")
        AppOutlinedButton(onClick = {
            pending = true
            prompt = manager.authenticate { success ->
                if (active) { pending = false; if (success && lifecycle.isStarted) session.unlock() else session.lock() }
            }
        }, enabled = !pending, modifier = Modifier.fillMaxWidth()) { PrivacyIcon(color = LocalContentColor.current, fingerprint = true); Spacer(Modifier.width(UiSpacing.small)); Text("אימות זהות") }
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
