package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*

@Composable
fun ReportFilter(label: String, options: List<Pair<Int, String>>, selected: Int, enabled: Boolean = true, select: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) {
        AppOutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = UiSpacing.touch)) {
            Text(label + ": " + options.first { it.first == selected }.second, style = UiTypography.secondaryAction, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, title) ->
                DropdownMenuItem(text = { Text(title, style = UiTypography.body) }, onClick = { expanded = false; if (value != selected) select(value) },
                    modifier = Modifier.semantics { this.selected = value == selected })
            }
        }
    }
}


// Day counts are shared by all report and history queries; zero means unbounded.
enum class ReportPeriod(val days: Int, val label: String) {
    DAILY(1, "יומי"), WEEKLY(7, "שבועי"), MONTHLY(30, "חודשי"), TOTAL(0, "מצטבר");
    val dayLimit: Int? get() = days.takeIf { it > 0 }
    val pageDays: Int get() = if (this == TOTAL) 30 else days
    val moreLabel: String get() = if (this == WEEKLY) "טעינת שבוע נוסף" else "טעינת חודש נוסף"
    companion object {
        val options = entries.map { it.days to it.label }
        fun fromDays(days: Int): ReportPeriod = entries.first { it.days == days }
    }
}

@Composable
fun PeriodSelector(selected: Int, enabled: Boolean = true, select: (Int) -> Unit) =
    ReportFilter("תקופה", ReportPeriod.options, selected, enabled, select)

@Composable
internal fun ReportTypeSelector(selected: Int, weightUnlocked: Boolean, select: (Int) -> Unit) =
    ReportFilter("סוג", listOf(0 to "הכל", 1 to "ארוחות", 2 to "נשנושים", 3 to EventType.AVOIDED.label, 4 to EventType.AEROBIC.label, 5 to EventType.WATER.label) +
        if (weightUnlocked) listOf(7 to "משקל") else emptyList(), selected, select = select)
