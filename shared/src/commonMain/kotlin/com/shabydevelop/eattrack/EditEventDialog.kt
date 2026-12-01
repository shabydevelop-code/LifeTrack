package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType

@Composable
fun EditEventDialog(event: EatingEvent, model: CounterViewModel, clock: AppClock, dateTimeFields: @Composable (Long, Boolean, (Long) -> Unit) -> Unit, dismiss: () -> Unit) {
    var timestamp by remember(event.id) { mutableLongStateOf(event.timestamp) }
    val type = event.classifiedType
    var foodKind by remember(event.id) { mutableStateOf(event.foodKind) }
    var reasons by remember(event.id) { mutableStateOf(if (event.classifiedType.supportsReasons) event.reasons.toSet() else emptySet()) }
    var activity by remember(event.id) { mutableStateOf(event.activity) }
    var minutes by remember(event.id) { mutableStateOf(if (event.minutes > 0) event.minutes.toString() else "30") }
    var water by remember(event.id) { mutableStateOf(if (event.milliliters > 0) event.milliliters.toString() else "250") }
    var failed by remember { mutableStateOf(false) }
    var confirmDelete by remember(event.id) { mutableStateOf(false) }
    val valid = timestamp <= clock.nowMillis() && (!type.isFood || foodKind != null) && (type != EventType.AEROBIC || (activity != null && (minutes.toIntOrNull() ?: 0) > 0)) && (type != EventType.WATER || (water.toIntOrNull() ?: 0) > 0)
    val reportLabel = type.label
    AlertDialog(onDismissRequest = { if (!model.busy) dismiss() },
        title = { Text("עריכת $reportLabel") },
        text = {
            Column(Modifier.visibleVerticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(UiSpacing.normal)) {
                if (type.isFood) {
                    EditSubtypeSelector("סוג אכילה", FoodKind.entries, foodKind, { it.label }, !model.busy) { foodKind = it }
                }
                if (type.supportsReasons) {
                    Text("סיבת הדיווח", style = UiTypography.sectionTitle, modifier = Modifier.semantics { heading() })
                    Column(Modifier.selectableGroup()) {
                        EditChoice("ללא סיבה", reasons.isEmpty(), !model.busy) { reasons = emptySet() }
                        (reasonOptions(type) + reasons).distinct().forEach { reason ->
                            EditChoice(reason.label, reason in reasons, !model.busy) { reasons = setOf(reason) }
                        }
                    }
                }
                if (type == EventType.AEROBIC) {
                    EditSubtypeSelector("סוג הפעילות", ActivityKind.entries, activity, { it.label }, !model.busy) { activity = it }
                    OutlinedTextField(value = minutes, onValueChange = { minutes = it.filter(Char::isDigit) }, enabled = !model.busy, singleLine = true,
                        label = { Text("משך הפעילות בדקות") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = (minutes.toIntOrNull() ?: 0) <= 0)
                }
                if (type == EventType.WATER) WaterAmountField(water, { water = it }, !model.busy)
                dateTimeFields(timestamp, !model.busy) { timestamp = it }
                if (timestamp > clock.nowMillis()) Text("לא ניתן לבחור מועד עתידי", color = MaterialTheme.colorScheme.error)
                if (failed) Text("לא ניתן לשמור את הדיווח. ניתן לנסות שוב.", color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        },
        confirmButton = { AppTextButton(enabled = valid && !model.busy, onClick = {
            failed = false
            model.updateEvent(event.copy(timestamp = timestamp, foodKind = foodKind, activity = activity, reasons = if (type.supportsReasons) reasons.toList() else emptyList(), minutes = if (type == EventType.AEROBIC) minutes.toInt() else 0, milliliters = if (type == EventType.WATER) water.toInt() else 0)) { ok -> if (ok) dismiss() else failed = true }
        }) { Text("שמירה") } },
        dismissButton = { EditDialogActions(!model.busy, dismiss) { confirmDelete = true } })
    if (confirmDelete) {
        DeleteConfirmationDialog("מחיקת דיווח", "הדיווח יימחק לצמיתות. להמשיך?", !model.busy, { confirmDelete = false }) {
            confirmDelete = false
            model.deleteEvent(event.id)
            dismiss()
        }
    }
}

@Composable
private fun EditChoice(label: String, selected: Boolean, enabled: Boolean, choose: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = UiSpacing.touch).selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = choose), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(label, style = UiTypography.body)
    }
}

@Composable
private fun <T> EditSubtypeSelector(label: String, options: List<T>, selected: T?, labelOf: (T) -> String, enabled: Boolean, select: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text("$label: ${selected?.let(labelOf) ?: "בחירה"}")
        }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(labelOf(option)) }, onClick = { expanded = false; select(option) })
            }
        }
    }
}
