package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.semantics.*

@Composable
fun SettingsScreen(model: CounterViewModel, appearance: AppearanceMode, changeAppearance: (AppearanceMode) -> Unit, authenticator: IdentityAuthenticator, createBackup: () -> Unit = {}, restoreBackup: () -> Unit = {}, backupBusy: Boolean = false) {
    var confirm by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf(true) }
    var request by remember { mutableStateOf<AuthenticationRequest?>(null) }
    DisposableEffect(authenticator) {
        active = true
        onDispose { active = false; request?.cancel() }
    }
    Column(Modifier.fillMaxSize().visibleVerticalScroll(rememberScrollState()).padding(UiSpacing.screen), verticalArrangement = Arrangement.spacedBy(UiSpacing.normal)) {
        SectionHeader("מראה המערכת")
        Column(Modifier.selectableGroup()) {
            AppearanceMode.entries.forEach { mode ->
                Row(Modifier.fillMaxWidth().heightIn(min = UiSpacing.touch)
                    .selectable(selected = appearance == mode, role = Role.RadioButton, onClick = { changeAppearance(mode) }),
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = appearance == mode, onClick = null)
                    Spacer(Modifier.width(UiSpacing.normal))
                    Text(mode.label, style = UiTypography.body)
                }
            }
        }
        HorizontalDivider()
        AppOutlinedButton(color = UiColors.unhealthy, onClick = {
            pending = true
            request = authenticator.authenticate { success ->
                if (active) { pending = false; confirm = success }
            }
        }, enabled = !pending && !backupBusy && !model.busy && model.count > 0,
            modifier = Modifier.fillMaxWidth().heightIn(min = UiSpacing.touch)) { PrivacyIcon(LocalContentColor.current, fingerprint = true); Spacer(Modifier.width(UiSpacing.small)); Text("מחיקת היסטוריית דיווחים", style = UiTypography.primaryAction) }
        HorizontalDivider()
        SectionHeader("גיבוי ושחזור נתונים")
        AppOutlinedButton(color = UiColors.primary, onClick = createBackup, enabled = !pending && !backupBusy && !model.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = UiSpacing.touch)) { PrivacyIcon(LocalContentColor.current, fingerprint = true); Spacer(Modifier.width(UiSpacing.small)); Text("יצירת גיבוי", style = UiTypography.primaryAction) }
        AppOutlinedButton(color = UiColors.primary, onClick = restoreBackup, enabled = !pending && !backupBusy && !model.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = UiSpacing.touch)) { PrivacyIcon(LocalContentColor.current, fingerprint = true); Spacer(Modifier.width(UiSpacing.small)); Text("שחזור מגיבוי", style = UiTypography.primaryAction) }
        if (backupBusy) Text("פעולת גיבוי או שחזור בתהליך", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = UiTypography.body)
        if (model.error) Text("לא ניתן לעדכן את הנתונים", color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("מחיקת היסטוריית דיווחים", style = UiTypography.sectionTitle) },
        text = { Text("כל הדיווחים יימחקו לצמיתות. להמשיך?") },
        confirmButton = { AppTextButton(color = UiColors.unhealthy, onClick = { confirm = false; model.reset() }) { Text("מחיקה", style = UiTypography.secondaryAction) } },
        dismissButton = { AppTextButton(onClick = { confirm = false }) { Text("ביטול", style = UiTypography.secondaryAction) } })
}
