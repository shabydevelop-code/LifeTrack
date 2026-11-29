package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.*

@Composable
fun ReportsScreen(report: EatingReport, error: Boolean, loadPage: suspend (Int?, Int) -> EatingReport) {
    var period by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(1) }
    val labels = listOf("יומי", "שבועי", "חודשי", "מצטבר")
    val limit = listOf<Int?>(1, 7, 30, null)[period]
    var pages by remember(period, report) { mutableStateOf(emptyList<EatingReport>()) }
    var loading by remember(period, report) { mutableStateOf(true) }
    var failed by remember(period, report) { mutableStateOf(false) }
    var more by remember(period, report) { mutableStateOf(true) }
    var request by remember(period, report) { mutableIntStateOf(0) }
    LaunchedEffect(period, report, request) {
        if (period == 0) { loading = false; more = false; return@LaunchedEffect }
        loading = true
        failed = false
        try {
            val page = loadPage(limit, pages.sumOf { it.days.size })
            pages = pages + page
            more = page.days.size == 30 && limit == null
        } catch (e: RepositoryFailure) { failed = true }
        finally { loading = false }
    }
    val scrollState = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().lazyScrollIndicator(scrollState), state = scrollState, contentPadding = PaddingValues(UiSpacing.medium),
        verticalArrangement = Arrangement.Top) {
        if (error) item { Text("לא ניתן לטעון נתונים", color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
                SectionHeader("תקופת הדיווח")
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                val ranges = if (maxWidth >= 420.dp * fontScale) listOf(0..3) else listOf(0..1, 2..3)
                Column(verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
                ranges.forEach { range ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
                        range.forEach { index ->
                            FilterChip(selected = period == index, onClick = { period = index },
                                label = { Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) { Text(labels[index], style = UiTypography.body) } },
                                modifier = Modifier.weight(1f).heightIn(min = UiSpacing.touch))
                        }
                    }
                }
                }
                }
            }
        }
        item { Spacer(Modifier.height(UiSpacing.normal)); SectionHeader("סיכום דפוסי אכילה"); Spacer(Modifier.height(UiSpacing.small)) }
        item { PeriodTable(report.periodRows(true).let { rows -> listOf(rows[period].copy(label = labels[period])) }, false) }
        item { Spacer(Modifier.height(UiSpacing.normal)); WaterSummary(report.water, period) }
        item { Spacer(Modifier.height(UiSpacing.normal)); ActivitySummary(report.activity, period) }
        val foodDays = pages.flatMap { it.days }
        val waterDays = pages.flatMap { it.water.days }
        val activityDays = pages.flatMap { it.activity.days }
        if (period != 0 && foodDays.isNotEmpty()) {
            item { Spacer(Modifier.height(UiSpacing.normal)); SectionHeader("דפוסי אכילה לפי תאריך"); Spacer(Modifier.height(UiSpacing.small)); PeriodTableHeading("תאריך", Modifier.tableSegment(top = true)) }
            itemsIndexed(foodDays, key = { _, day -> "food-" + day.label }) { index, day ->
                PeriodTableRow(PeriodRow(day.label, "", listOf(day.healthy, day.count, day.avoided), day.food), false, "תאריך", Modifier.tableSegment(bottom = index == foodDays.lastIndex))
            }
        }
        val weights = listOf(1.5f, 2.5f, 1f)
        if (period != 0 && waterDays.isNotEmpty()) {
            val max = waterDays.maxOf { it.stats.milliliters }.coerceAtLeast(1L)
            item { Spacer(Modifier.height(UiSpacing.normal)); SectionHeader("שתיית מים לפי תאריך", UiColors.water); Spacer(Modifier.height(UiSpacing.small)); Column(Modifier.tableSegment(top = true)) { TableHeading(listOf("תאריך", "כמות השתייה", "מ״ל"), weights) } }
            itemsIndexed(waterDays, key = { _, day -> "water-" + day.label }) { index, day ->
                Column(Modifier.tableSegment(bottom = index == waterDays.lastIndex)) {
                    HorizontalDivider()
                    TableLine(weights, Modifier.padding(vertical = UiSpacing.normal).clearAndSetSemantics { contentDescription = "${day.label}: ${day.stats.milliliters} מיליליטר" }) { i ->
                        when (i) {
                            0 -> Text(day.label, style = UiTypography.tableCell)
                            1 -> Box(Modifier.fillMaxWidth().height(UiSpacing.medium)) { Box(Modifier.fillMaxWidth(day.stats.milliliters.toFloat() / max.toFloat()).fillMaxHeight().background(UiColors.water)) }
                            else -> MetricValue(day.stats.milliliters.toString(), UiColors.water)
                        }
                    }
                }
            }
        }
        if (period != 0 && activityDays.isNotEmpty()) {
            item { Spacer(Modifier.height(UiSpacing.normal)); SectionHeader("פעילות אירובית לפי תאריך", UiColors.aerobic); Spacer(Modifier.height(UiSpacing.small)); Column(Modifier.tableSegment(top = true)) { TableHeading(listOf("תאריך", "סוג הפעילות", "דקות"), weights) } }
            itemsIndexed(activityDays, key = { _, day -> "activity-" + day.label }) { index, day ->
                Column(Modifier.tableSegment(bottom = index == activityDays.lastIndex)) {
                    HorizontalDivider()
                    day.durations.ifEmpty { listOf(ActivityDuration(ActivityKind.OTHER, day.stats.minutes)) }.forEachIndexed { j, entry ->
                        TableLine(weights, Modifier.padding(vertical = UiSpacing.small).clearAndSetSemantics { contentDescription = "${day.label}: " + (if (entry.minutes == 0L) "ללא פעילות" else entry.kind.label) + ", ${entry.minutes} דקות" }) { i ->
                            when (i) {
                                0 -> if (j == 0) Text(day.label, style = UiTypography.tableCell)
                                1 -> Text(if (entry.minutes == 0L) "—" else entry.kind.label, style = UiTypography.tableCell, color = UiColors.aerobic)
                                else -> MetricValue(entry.minutes.toString(), UiColors.aerobic)
                            }
                        }
                    }
                }
            }
        }
        if (period != 0 && !loading && !failed && pages.all { it.days.isEmpty() }) item { Text(if (report.totalLabel == "אין דיווחים") "טרם החלה תקופת המעקב" else "אין דיווחים לתקופה זו", style = UiTypography.body) }
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (period != 0 && (failed || (more && !loading))) item { AppTextButton(onClick = { request++ }) { Text(if (failed) "טעינה מחדש" else "טעינת דיווחים נוספים", style = UiTypography.body) } }
    }
}

