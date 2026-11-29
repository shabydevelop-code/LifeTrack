package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*

@Composable
fun InsightsScreen(model: CounterViewModel, startOfDays: (Int) -> Long, hour: (Long) -> Int, openWeightInsights: () -> Unit) {
    var period by rememberSaveable { mutableIntStateOf(ReportPeriod.WEEKLY.days) }
    var insights by remember(period) { mutableStateOf<List<PersonalInsight>>(emptyList()) }
    var loading by remember(period) { mutableStateOf(true) }
    var error by remember(period) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(model.successSequence, retry, period) {
        loading = true
        error = false
        try {
            insights = model.personalInsights(startOfDays, hour, ReportPeriod.fromDays(period))
        } catch (e: RepositoryFailure) { error = true }
        finally { loading = false }
    }
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().lazyScrollIndicator(scroll), state = scroll,
        contentPadding = PaddingValues(UiSpacing.screen), verticalArrangement = Arrangement.spacedBy(UiSpacing.medium)) {
        item { PeriodSelector(period) { period = it } }
        if (loading) item { Text("מנתח דיווחים", style = UiTypography.body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        else if (error) item {
            Text("לא ניתן לטעון תובנות", style = UiTypography.body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            AppOutlinedButton(onClick = { retry++ }) { Text("נסה שוב", style = UiTypography.secondaryAction) }
        } else if (insights.isEmpty()) item { Text("אין מספיק דיווחים או דפוסים בולטים בתקופה שנבחרה.", style = UiTypography.body) }
        else insights.forEach { insight ->
            item { InsightCard(insight) }
        }
        item {
            HabitActions(listOf(
                HabitActionSpec("תובנות משקל", UiColors.primary, HabitSymbol.WEIGHT,
                    enabled = true, protected = true, onClick = openWeightInsights)
            ))
        }
        item { InsightDisclaimer() }
    }
}
