package com.shabydevelop.eattrack

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType

@Composable
fun WaterAmountField(value: String, change: (String) -> Unit, enabled: Boolean) {
    OutlinedTextField(value = value, onValueChange = { change(it.filter(Char::isDigit)) }, enabled = enabled, singleLine = true,
        label = { Text("כמות במ״ל") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = (value.toIntOrNull() ?: 0) <= 0, modifier = Modifier.fillMaxWidth())
}

@Composable
fun WaterDialog(busy: Boolean, dismiss: () -> Unit, save: (Int) -> Unit) {
    var amount by rememberSaveable { mutableStateOf("250") }
    AlertDialog(onDismissRequest = { if (!busy) dismiss() },
        title = { Text("שתיית מים", color = UiColors.water, style = UiTypography.sectionTitle) },
        text = {
            Column(Modifier.visibleVerticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
                listOf(250, 500, 1000).forEach { ml ->
                    AppOutlinedButton(onClick = { amount = ml.toString() }, enabled = !busy, color = UiColors.water, modifier = Modifier.fillMaxWidth()) {
                        Text("$ml מ״ל", style = UiTypography.secondaryAction)
                    }
                }
                WaterAmountField(amount, { amount = it }, !busy)
            }
        },
        confirmButton = { AppTextButton(enabled = !busy && (amount.toIntOrNull() ?: 0) > 0, onClick = { save(amount.toInt()) }) { Text("שמירה") } },
        dismissButton = { AppTextButton(enabled = !busy, onClick = dismiss) { Text("ביטול") } })
}

