package com.shabydevelop.eattrack

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Composable
fun EditableTableRow(enabled: Boolean, onEdit: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = UiSpacing.touch).clickable(enabled = enabled, role = Role.Button, onClickLabel = "עריכה", onClick = onEdit), verticalAlignment = Alignment.CenterVertically) {
        content()
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val tint = MaterialTheme.colorScheme.onSurfaceVariant
        Box(Modifier.width(UiSpacing.touch), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(14.dp).clearAndSetSemantics {}) {
                val startX = size.width * if (rtl) 0.65f else 0.35f
                val tipX = size.width * if (rtl) 0.35f else 0.65f
                val tip = Offset(tipX, size.height * 0.5f)
                drawLine(tint, Offset(startX, size.height * 0.2f), tip, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, tip, Offset(startX, size.height * 0.8f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
            }
        }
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

@Composable
fun EditOrDeleteDialog(
    confirmingDelete: Boolean,
    deleteTitle: String,
    deleteMessage: String,
    enabled: Boolean,
    onCancelDelete: () -> Unit,
    onDelete: () -> Unit,
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (confirmingDelete) onCancelDelete() else onDismissRequest() },
        title = { if (confirmingDelete) Text(deleteTitle, style = UiTypography.sectionTitle) else title() },
        text = { if (confirmingDelete) Text(deleteMessage, style = UiTypography.body) else text() },
        confirmButton = {
            if (confirmingDelete) AppTextButton(color = UiColors.unhealthy, enabled = enabled, onClick = onDelete) { Text("מחיקה", style = UiTypography.secondaryAction) }
            else confirmButton()
        },
        dismissButton = {
            if (confirmingDelete) AppTextButton(onClick = onCancelDelete) { Text("ביטול", style = UiTypography.secondaryAction) }
            else dismissButton()
        }
    )
}
