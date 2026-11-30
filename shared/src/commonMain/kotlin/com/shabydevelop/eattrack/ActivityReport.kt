package com.shabydevelop.eattrack

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable
fun ActivityDialog(busy: Boolean, dismiss: () -> Unit, save: (ActivityKind, Int) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(ActivityKind.WALK.name) }
    var minutes by rememberSaveable { mutableStateOf("30") }
    val duration = minutes.toIntOrNull()?.takeIf { it > 0 }
    AlertDialog(onDismissRequest = dismiss,
        title = { Text("פעילות אירובית", color = UiColors.aerobic, style = UiTypography.sectionTitle) },
        text = {
            Column(Modifier.visibleVerticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(UiSpacing.normal)) {
                Text("סוג הפעילות", color = UiColors.aerobic, style = UiTypography.body)
                Column(Modifier.selectableGroup()) {
                    ActivityKind.entries.forEach { item ->
                        Row(Modifier.fillMaxWidth().heightIn(min = UiSpacing.touch).selectable(kind == item.name, role = Role.RadioButton, onClick = { kind = item.name }), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = kind == item.name, onClick = null)
                            Text(item.label, style = UiTypography.body)
                        }
                    }
                }
                Text("משך הפעילות בדקות", color = UiColors.aerobic, style = UiTypography.body)
                Column(Modifier.selectableGroup()) {
                    (10..60 step 10).toList().chunked(3).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
                            pair.forEach { value ->
                                Row(Modifier.weight(1f).heightIn(min = UiSpacing.touch).selectable(duration == value, enabled = !busy, role = Role.RadioButton, onClick = { minutes = value.toString() }), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = duration == value, onClick = null, enabled = !busy)
                                    Text(value.toString(), style = UiTypography.body)
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(value = minutes, onValueChange = { minutes = it.filter(Char::isDigit) }, enabled = !busy, singleLine = true,
                    label = { Text("משך הפעילות בדקות") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = minutes.isNotEmpty() && duration == null, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { AppTextButton(enabled = !busy && duration != null, onClick = { duration?.let { save(ActivityKind.valueOf(kind), it) } }) { Text("שמירה", style = UiTypography.secondaryAction) } },
        dismissButton = { AppTextButton(onClick = dismiss) { Text("ביטול", style = UiTypography.secondaryAction) } })
}

