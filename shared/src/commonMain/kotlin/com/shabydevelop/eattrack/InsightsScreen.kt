package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*

@Composable
fun InsightsScreen(model: CounterViewModel, startOfDays: (Int) -> Long, hour: (Long) -> Int, period: Int, selectPeriod: (Int) -> Unit, weightUnlocked: Boolean, toggleWeight: () -> Unit, weightInsights: @Composable ((Boolean) -> Unit) -> Unit) {
    var type by remember { mutableIntStateOf(0) }
    val effectiveType = if (!weightUnlocked && type == 7) 0 else type
    LaunchedEffect(weightUnlocked) { if (!weightUnlocked && type == 7) type = 0 }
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
    val filtered = insights.filter { insight ->
        when (effectiveType) {
            0 -> true
            1 -> insight.kind == InsightKind.FOOD
            2 -> insight.kind == InsightKind.SNACK
            3 -> insight.kind == InsightKind.AVOIDED
            4 -> insight.trend?.unit == "דק׳"
            5 -> insight.trend?.unit == "מ״ל"
            else -> false
        }
    }
    val showWeight = weightUnlocked && (effectiveType == 0 || effectiveType == 7)
    var weightFound by remember(period, showWeight) { mutableStateOf(false) }
    ScreenLoading(loading, "מנתח דיווחים...")
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().lazyScrollIndicator(scroll), state = scroll,
        contentPadding = PaddingValues(UiSpacing.screen), verticalArrangement = Arrangement.spacedBy(UiSpacing.medium)) {
        item {
            AdaptiveActionPair(
                { PeriodSelector(period, select = selectPeriod) },
                { ReportTypeSelector(effectiveType, weightUnlocked) { type = it } }
            )
        }
        item { WeightVisibilityButton(weightUnlocked, toggleWeight, "הצגת משקל", "הסתרת משקל") }
        if (!loading && error) item {
            Text("לא ניתן לטעון תובנות", style = UiTypography.body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            AppOutlinedButton(onClick = { loading = true; error = false; retry++ }) { Text("נסה שוב", style = UiTypography.secondaryAction) }
        } else if (!loading && filtered.isEmpty() && !showWeight) item { Text("אין דיווחים בתקופה שנבחרה.", style = UiTypography.body) }
        else if (!loading) {
            val foodKinds = listOf(InsightKind.FOOD, InsightKind.SNACK)
            foodKinds.forEach { kind ->
                val group = filtered.filter { it.kind == kind }
                if (group.isNotEmpty()) item { FoodInsightCard(group) }
            }
            filtered.filter { it.kind !in foodKinds }.forEach { insight ->
                item { InsightCard(insight) }
            }
        }
        if (showWeight) item { weightInsights { weightFound = it } }
        if ((!loading && !error && filtered.any { it.trend?.insightStatus == InsightStatus.FOUND }) || (showWeight && weightFound)) item { InsightDisclaimer() }
    }
}

@Composable
internal fun WeightVisibilityButton(unlocked: Boolean, toggle: () -> Unit, showLabel: String, hideLabel: String) {
    AppOutlinedButton(onClick = toggle, modifier = Modifier.fillMaxWidth()) {
        PrivacyIcon(color = LocalContentColor.current, fingerprint = !unlocked)
        Spacer(Modifier.width(UiSpacing.small))
        Text(if (unlocked) hideLabel else showLabel)
    }
}
