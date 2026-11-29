package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.*

@Composable
fun ReportsScreen(report: EatingReport, error: Boolean) {
    var period by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(1) }
    val labels = listOf("יומי", "שבועי", "חודשי", "מצטבר")
    val limit = listOf(1, 7, 30, Int.MAX_VALUE)[period]
    val scrollState = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().lazyScrollIndicator(scrollState), state = scrollState, contentPadding = PaddingValues(UiSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(UiSpacing.normal)) {
        if (error) item { Text("לא ניתן לטעון נתונים", color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
                SectionHeader("תקופת הדיווח")
                listOf(0..1, 2..3).forEach { range ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
                        range.forEach { index ->
                            FilterChip(selected = period == index, onClick = { period = index },
                                label = { Text(labels[index], style = UiTypography.body) },
                                modifier = Modifier.weight(1f).heightIn(min = UiSpacing.touch))
                        }
                    }
                }
            }
        }
        item { SectionHeader("סיכום דפוסי אכילה") }
        item { PeriodTable(report.periodRows(true).let { rows -> listOf(rows[period].copy(label = labels[period])) }, false) }
        item { EatingChart(report.days.take(limit)) }
        item { WaterSummary(report.water, period) }
        item { WaterChart(report.water.days.take(limit)) }
        item { ActivitySummary(report.activity, period) }
        item { ActivityChart(report.activity.days.take(limit)) }
    }
}

@Composable
private fun EatingChart(days: List<DayCount>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
        SectionHeader("דפוסי אכילה לפי תאריך")
        PeriodTable(days.map { PeriodRow(it.label, "", listOf(it.healthy, it.count, it.avoided), it.food) }, false, "תאריך")
    }
}
