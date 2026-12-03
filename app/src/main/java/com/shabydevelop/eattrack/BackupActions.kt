package com.shabydevelop.eattrack

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import android.net.Uri

@Composable
internal fun BackupActions(model: CounterViewModel, authenticator: IdentityAuthenticator, content: @Composable (() -> Unit, () -> Unit, Boolean) -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { BackupStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var warning by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var active by remember { mutableStateOf(true) }
    var request by remember { mutableStateOf<AuthenticationRequest?>(null) }
    DisposableEffect(authenticator) {
        active = true
        onDispose { active = false; request?.cancel() }
    }
    fun execute(uri: Uri, restore: Boolean) {
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { if (restore) store.restore(uri) else store.export(uri) }
                if (restore) model.reload()
                message = if (restore) "הנתונים שוחזרו בהצלחה" else "הגיבוי נשמר בהצלחה"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = if (restore) "השחזור נכשל. הנתונים הקיימים לא הוחלפו." else "לא ניתן לשמור את הגיבוי." }
            finally { busy = false }
        }
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) execute(uri,false) else busy = false
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            busy = false
        } else {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull()
            if (name?.endsWith(".ltb", ignoreCase = true) == true) {
                restoreUri = uri
            } else {
                busy = false
                message = "יש לבחור קובץ גיבוי של LifeTrack בסיומת .ltb."
            }
        }
    }
    fun launchPicker(action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            android.util.Log.e("LifeTrackBackup", "Document picker launch failed: " + e.javaClass.simpleName)
            busy = false
            message = "לא ניתן לפתוח את בורר הקבצים."
        }
    }
    fun authenticate(restore: Boolean) {
        if (busy || model.busy) return
        busy = true
        request = authenticator.authenticate { success ->
            if (active) {
                if (!success) busy = false
                else if (restore) launchPicker { open.launch(arrayOf("application/octet-stream")) }
                else warning = true
            }
        }
    }
    content({ authenticate(false) }, { authenticate(true) }, busy)
    if (warning) AlertDialog(onDismissRequest = { warning = false; busy = false },
        title = { Text("יצירת גיבוי", style = UiTypography.sectionTitle) },
        text = { Text("קובץ הגיבוי מכיל מידע אישי ואינו מוצפן. מומלץ לשמור אותו במקום מאובטח.", style = UiTypography.body) },
        confirmButton = { TextButton(onClick = {
            warning = false
            val date = java.text.SimpleDateFormat("yyyy-MM-dd_HHmmss",java.util.Locale.ROOT).format(java.util.Date())
            launchPicker { create.launch("LifeTrack_Backup_$date.ltb") }
        }) { Text("המשך") } },
        dismissButton = { TextButton(onClick = { warning = false; busy = false }) { Text("ביטול") } })
    restoreUri?.let { uri ->
        AlertDialog(onDismissRequest = { restoreUri = null; busy = false },
            title = { Text("שחזור מגיבוי", style = UiTypography.sectionTitle) },
            text = { Text("השחזור יחליף את כל הדיווחים ומדידות המשקל הקיימים. להמשיך?", style = UiTypography.body) },
            confirmButton = { TextButton(onClick = { restoreUri = null; execute(uri,true) }) { Text("שחזור") } },
            dismissButton = { TextButton(onClick = { restoreUri = null; busy = false }) { Text("ביטול") } })
    }
    message?.let { result ->
        AlertDialog(onDismissRequest = { message = null }, text = { Text(result, style = UiTypography.body) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("אישור") } })
    }
}
