package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable
fun HistoryScreen(model: CounterViewModel, formatDate: (Long) -> String, formatTime: (Long) -> String, weightUnlocked: Boolean, toggleWeight: () -> Unit, loadWeight: suspend (Int, WeightEntry?) -> WeightPage, formatWeight: (Int) -> String, weightDialog: @Composable (WeightEntry, () -> Unit) -> Unit, editDialog: @Composable (EatingEvent, () -> Unit) -> Unit) {
    var period by rememberSaveable { mutableIntStateOf(ReportPeriod.WEEKLY.days) }
    var type by rememberSaveable { mutableIntStateOf(0) }
    var weights by remember { mutableStateOf(emptyList<WeightEntry>()) }
    var pendingWeight by remember { mutableStateOf<WeightEntry?>(null) }
    var weightMore by remember { mutableStateOf(false) }
    val effectiveType = if (!weightUnlocked && type == 7) 0 else type
    LaunchedEffect(weightUnlocked) { if (!weightUnlocked) { weights = emptyList(); pendingWeight = null; weightMore = false; if (type == 7) type = 0 } }
    var pageCount by remember { mutableIntStateOf(1) }
    var rows by remember { mutableStateOf(emptyList<EatingEvent>()) }
    var more by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var pendingEdit by remember { mutableStateOf<EatingEvent?>(null) }
    var loadedSequence by remember { mutableLongStateOf(model.successSequence) }
    val selectedPeriod = ReportPeriod.fromDays(period)
    val days = selectedPeriod.pageDays * pageCount
    val eventType = when (type) { 3 -> EventType.AVOIDED; 4 -> EventType.AEROBIC; 5 -> EventType.WATER; else -> null }
    LaunchedEffect(period, type, model.successSequence, pageCount, retry) {
        if (loadedSequence != model.successSequence) {
            loadedSequence = model.successSequence
            if (pageCount != 1) { pageCount = 1; return@LaunchedEffect }
        }
        loading = true
        error = false
        try {
            suspend fun fetch(limit: Int?, before: EatingEvent?): HistoryPage = when (type) {
                1 -> model.foodHistoryPage(limit, FoodKind.MEAL, before)
                2 -> model.foodHistoryPage(limit, FoodKind.SNACK, before)
                6 -> model.foodHistoryPage(limit, null, before)
                else -> model.historyPage(limit, eventType, before)
            }
            val collected = mutableListOf<EatingEvent>()
            var cursor = collected.lastOrNull()
            do {
                val page = fetch(days, cursor)
                collected.addAll(page.events)
                cursor = page.events.lastOrNull() ?: cursor
            } while (page.hasMore)
            val hasOlder = selectedPeriod != ReportPeriod.DAILY && fetch(null, cursor).events.isNotEmpty()
            rows = collected
            more = hasOlder
        } catch (e: RepositoryFailure) { error = true }
        finally { loading = false }
    }
    LaunchedEffect(weightUnlocked, period, effectiveType, pageCount, model.successSequence, retry) {
        weights = emptyList(); weightMore = false
        if (weightUnlocked && effectiveType in listOf(0, 7)) {
            try {
                val collected = mutableListOf<WeightEntry>()
                var cursor: WeightEntry? = null
                do {
                    val page = loadWeight(days, cursor)
                    collected.addAll(page.entries)
                    cursor = page.entries.lastOrNull() ?: cursor
                } while (page.hasMore)
                weights = collected
                weightMore = selectedPeriod != ReportPeriod.DAILY && loadWeight(0, cursor).entries.isNotEmpty()
            } catch (e: RepositoryFailure) { error = true }
        }
    }
    val combined = (if (effectiveType == 7) emptyList() else rows.map { HistoryItem(it.timestamp, it, null) }) +
        (if (weightUnlocked && effectiveType in listOf(0, 7)) weights.map { HistoryItem(it.timestamp, null, it) } else emptyList())
    val ordered = combined.groupBy { formatDate(it.timestamp) }.values.sortedByDescending { group -> group.maxOf { it.timestamp } }.flatMap { group -> group.sortedBy { it.timestamp } }
    ScreenLoading(loading)
    val scrollState = androidx.compose.foundation.lazy.rememberLazyListState()
    val measurer = rememberTextMeasurer()
    val timeWidth = with(LocalDensity.current) {
        measurer.measure("88:88", style = UiTypography.tableCell).size.width.toDp() + UiSpacing.normal
    }.coerceAtLeast(UiSpacing.touch)
    LazyColumn(Modifier.fillMaxSize().lazyScrollIndicator(scrollState), state = scrollState,
        contentPadding = PaddingValues(UiSpacing.screen)) {
        item(key = "filters") {
        val filters: @Composable () -> Unit = {
            PeriodSelector(period) {
                period = it; pageCount = 1; rows = emptyList(); more = false; loading = true
            }
        }
        val types: @Composable () -> Unit = {
            ReportFilter("סוג", listOf(0 to "הכל", 1 to "ארוחות", 2 to "נשנושים", 3 to "ויתור", 4 to "אירובית", 5 to "מים") + if (weightUnlocked) listOf(7 to "משקל") else emptyList(), effectiveType) {
                type = it; pageCount = 1; rows = emptyList(); more = false; loading = true
            }
        }
        AdaptiveActionPair(filters, types)
        Spacer(Modifier.height(UiSpacing.normal))
        AppOutlinedButton(onClick = toggleWeight, modifier = Modifier.fillMaxWidth()) {
            PrivacyIcon(color = LocalContentColor.current, fingerprint = !weightUnlocked)
            Spacer(Modifier.width(UiSpacing.small))
            Text(if (weightUnlocked) "הסתרת מדידות משקל" else "הצגת מדידות משקל")
        }
        Spacer(Modifier.height(UiSpacing.normal))
        if (model.error) Text("לא ניתן להשלים את הפעולה או לרענן את הנתונים", color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        item(key = "table-header") {
            Row(Modifier.fillMaxWidth().tableSegment(top = true).tableHeaderBackground().padding(vertical = UiSpacing.normal).semantics { heading() }, verticalAlignment = Alignment.CenterVertically) {
                HistoryCells(timeWidth, "שעה", "סוג דיווח", "פרטים", heading = true, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(UiSpacing.touch))
            }
        }
            itemsIndexed(ordered, key = { _, item -> item.event?.let { "event-${it.id}" } ?: "weight-${item.weight!!.id}" }) { index, item ->
                val event = item.event
                val weight = item.weight
                Column(Modifier.fillMaxWidth().tableSegment(bottom = index == ordered.lastIndex)) {
                val date = formatDate(item.timestamp)
                if (index == 0 || date != formatDate(ordered[index - 1].timestamp)) {
                    Text(date, style = UiTypography.dateHeading, modifier = Modifier.fillMaxWidth().tableHeaderBackground().padding(horizontal = UiSpacing.normal, vertical = UiSpacing.small).semantics { heading() })
                }
                val time = formatTime(item.timestamp)
                if (weight != null) {
                    EditableTableRow(enabled = !model.busy, onEdit = { pendingWeight = weight }) {
                        HistoryCells(timeWidth, time, "משקל", formatWeight(weight.grams) + " ק״ג", modifier = Modifier.weight(1f))
                    }
                } else if (event != null) {
                val displayType = when {
                    event.type.isFood -> event.foodKind?.label ?: "אכילה"
                    event.type == EventType.AVOIDED -> "ויתור"
                    else -> event.type.label
                }
                val details = when {
                    event.type.isFood -> event.foodKind.healthLabel(event.classifiedType == EventType.HEALTHY)
                    event.type == EventType.AEROBIC -> "${event.activity?.label ?: ""} · ${event.minutes} דקות"
                    event.type == EventType.WATER -> "${event.milliliters} מ״ל"
                    else -> ""
                }
                EditableTableRow(enabled = !model.busy, onEdit = { pendingEdit = event }) {
                HistoryCells(timeWidth, time, displayType, details.ifEmpty { "—" },
                    typeColor = when (event.classifiedType) { EventType.HEALTHY -> UiColors.healthy; EventType.UNHEALTHY -> UiColors.unhealthy; EventType.AVOIDED -> UiColors.avoided; EventType.AEROBIC -> UiColors.aerobic; EventType.WATER -> UiColors.water },
                    modifier = Modifier.weight(1f).clearAndSetSemantics {
                        contentDescription = "$date, שעה $time, $displayType, " + if (details.isEmpty()) "ללא פרטים נוספים" else "פרטים: $details"
                    })

                }
                }
                if (index != ordered.lastIndex) HorizontalDivider()
                }
            }
            if (ordered.isEmpty()) item(key = "table-bottom") { Box(Modifier.fillMaxWidth().height(UiSpacing.large).tableSegment(bottom = true)) }
            item(key = "table-gap") { Spacer(Modifier.height(UiSpacing.normal)) }

            if (error && !loading) item { Text("לא ניתן לטעון דיווחים", Modifier.semantics { liveRegion = LiveRegionMode.Polite }); AppOutlinedButton(onClick = { loading = true; error = false; retry++ }) { Text("נסה שוב") } }
            if (!loading && !error && ordered.isEmpty()) item { Text("אין דיווחים בתקופה שנבחרה") }
            if ((more && effectiveType != 7 || weightMore) && !loading && !error) item { AppOutlinedButton(onClick = { loading = true; pageCount++ }, modifier = Modifier.fillMaxWidth().heightIn(min = UiSpacing.touch)) { Text(selectedPeriod.moreLabel) } }
    }
    if (weightUnlocked) pendingWeight?.let { entry -> weightDialog(entry) { pendingWeight = null } }
    pendingEdit?.let { event -> editDialog(event) { pendingEdit = null } }
}

@Composable
private fun HistoryCells(timeWidth: androidx.compose.ui.unit.Dp, time: String, type: String, details: String,
    modifier: Modifier = Modifier, heading: Boolean = false, typeColor: Color = if (heading) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface) {
    val style = if (heading) UiTypography.tableHeading else UiTypography.tableCell
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(time, modifier = Modifier.width(timeWidth), style = if (heading) style else style.copy(textDirection = TextDirection.Ltr),
            color = if (heading) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, softWrap = false, maxLines = 1)
        Text(type, modifier = Modifier.weight(1f).padding(horizontal = UiSpacing.cell), style = style, color = typeColor, textAlign = TextAlign.Center)
        Text(details, modifier = Modifier.weight(1.4f).padding(horizontal = UiSpacing.cell), style = style, color = typeColor, textAlign = TextAlign.Center)
    }
}

private data class HistoryItem(val timestamp: Long, val event: EatingEvent?, val weight: WeightEntry?)
