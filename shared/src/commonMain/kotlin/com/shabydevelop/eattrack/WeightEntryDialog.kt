package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch

@Composable
fun WeightEntryDialog(entry: WeightEntry?, clock: AppClock, editKg: (Int) -> String, parseGrams: (String) -> Int?,
    dateTimeFields: @Composable (Long, (Long) -> Unit) -> Unit,
    mutate: suspend (ReportAction, (WeightDataSource) -> Long?) -> Unit, failure: () -> Unit, dismiss: () -> Unit) {
    var input by remember { mutableStateOf(entry?.let { editKg(it.grams) } ?: "") }
    var timestamp by remember { mutableLongStateOf(entry?.timestamp ?: clock.nowMillis()) }
    var busy by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun save(operation: ReportAction, action: (WeightDataSource) -> Long?) {
        busy = true
        scope.launch {
            try { mutate(operation, action); dismiss() }
            catch (e: RepositoryFailure) { failure() }
            finally { busy = false }
        }
    }
    val grams = parseGrams(input)
    AlertDialog(onDismissRequest = { if (!busy) dismiss() }, title = { Text(if (entry == null) "דיווח משקל" else "עריכת שקילה") },
        text = { Column(Modifier.visibleVerticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(UiSpacing.normal)) {
            OutlinedTextField(input, { input = it }, label = { Text("משקל בק״ג") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, enabled = !busy)
            if (entry != null) dateTimeFields(timestamp) { timestamp = it }
        } },
        confirmButton = { AppTextButton(enabled = !busy && grams != null && grams > 0 && timestamp <= clock.nowMillis(), onClick = {
            grams?.let { value -> save(if (entry == null) ReportAction.ADD else ReportAction.UPDATE) { repo -> if (entry == null) repo.add(value) else { repo.update(entry.copy(grams = value, timestamp = timestamp)); null } } }
        }) { Text("שמירה") } },
        dismissButton = { EditDialogActions(!busy, dismiss, entry?.let { { delete = true } }) })
    if (delete && entry != null) DeleteConfirmationDialog("מחיקת שקילה", "השקילה תימחק לצמיתות. להמשיך?", !busy, { delete = false }) {
        delete = false; save(ReportAction.DELETE) { it.delete(entry.id); null }
    }
}
