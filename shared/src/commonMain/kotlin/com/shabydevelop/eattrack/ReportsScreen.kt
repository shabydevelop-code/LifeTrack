package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
        verticalArrangement = Arrangement.spacedBy(UiSpacing.normal)) {
        if (error) item { Text("לא ניתן לטעון נתונים", color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
                SectionHeader("תקופת הדיווח")
                listOf(0..3).forEach { range ->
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
        item { SectionHeader("סיכום דפוסי אכילה") }
        item { PeriodTable(report.periodRows(true).let { rows -> listOf(rows[period].copy(label = labels[period])) }, false) }
        if (period != 0 && pages.any { it.days.isNotEmpty() }) {
            item { SectionHeader("דפוסי אכילה לפי תאריך") }
            items(pages.flatMap { it.days }, key = { "food-" + it.label }) { day -> EatingChart(listOf(day)) }
        }
        item { WaterSummary(report.water, period) }
        if (period != 0 && pages.any { it.water.days.isNotEmpty() }) {
            item { SectionHeader("שתיית מים לפי תאריך", UiColors.water) }
            items(pages.flatMap { it.water.days }, key = { "water-" + it.label }) { day -> WaterChart(listOf(day), false) }
        }
        item { ActivitySummary(report.activity, period) }
        if (period != 0 && pages.any { it.activity.days.isNotEmpty() }) {
            item { SectionHeader("פעילות אירובית לפי תאריך", UiColors.aerobic) }
            items(pages.flatMap { it.activity.days }, key = { "activity-" + it.label }) { day -> ActivityChart(listOf(day), false) }
        }
        if (period != 0 && !loading && !failed && pages.all { it.days.isEmpty() }) item { Text("אין דיווחים לתקופה זו", style = UiTypography.body) }
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (period != 0 && (failed || (more && !loading))) item { AppTextButton(onClick = { request++ }) { Text(if (failed) "טעינה מחדש" else "טעינת דיווחים נוספים", style = UiTypography.body) } }
    }
}

@Composable
private fun EatingChart(days: List<DayCount>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
        PeriodTable(days.map { PeriodRow(it.label, "", listOf(it.healthy, it.count, it.avoided), it.food) }, false, "תאריך")
    }
}
