package com.shabydevelop.eattrack

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign

@Composable
fun EditableTableRow(enabled: Boolean, onEdit: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = UiSpacing.touch).clickable(enabled = enabled, role = Role.Button, onClickLabel = "עריכה", onClick = onEdit), verticalAlignment = Alignment.CenterVertically) {
        content()
        Text("‹", modifier = Modifier.width(UiSpacing.touch).clearAndSetSemantics {}, style = UiTypography.sectionTitle, textAlign = TextAlign.Center)
    }
}

@Composable
fun EditDialogActions(enabled: Boolean, onCancel: () -> Unit, onDelete: (() -> Unit)? = null) {
    Row {
        if (onDelete != null) AppTextButton(color = UiColors.unhealthy, enabled = enabled, onClick = onDelete) { Text("מחיקה", style = UiTypography.secondaryAction) }
        AppTextButton(enabled = enabled, onClick = onCancel) { Text("ביטול", style = UiTypography.secondaryAction) }
    }
}

@Composable
fun DeleteConfirmationDialog(title: String, message: String, enabled: Boolean, onCancel: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(onDismissRequest = onCancel,
        title = { Text(title, style = UiTypography.sectionTitle) },
        text = { Text(message, style = UiTypography.body) },
        confirmButton = { AppTextButton(color = UiColors.unhealthy, enabled = enabled, onClick = onDelete) { Text("מחיקה", style = UiTypography.secondaryAction) } },
        dismissButton = { AppTextButton(onClick = onCancel) { Text("ביטול", style = UiTypography.secondaryAction) } })
}
