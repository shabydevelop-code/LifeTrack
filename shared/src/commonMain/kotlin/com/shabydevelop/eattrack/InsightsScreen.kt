package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*

@Composable
fun InsightsScreen(model: CounterViewModel, startOfDays: (Int) -> Long, hour: (Long) -> Int, period: Int, selectPeriod: (Int) -> Unit, weightUnlocked: Boolean, toggleWeight: () -> Unit, weightInsights: @Composable () -> Unit) {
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
    ScreenLoading(loading, "מנתח דיווחים...")
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().lazyScrollIndicator(scroll), state = scroll,
        contentPadding = PaddingValues(UiSpacing.screen), verticalArrangement = Arrangement.spacedBy(UiSpacing.medium)) {
        item { PeriodSelector(period, select = selectPeriod) }
        item { WeightVisibilityButton(weightUnlocked, toggleWeight, "הצגת מגמות משקל", "הסתרת מגמות משקל") }
        if (!loading && error) item {
            Text("לא ניתן לטעון תובנות", style = UiTypography.body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            AppOutlinedButton(onClick = { loading = true; error = false; retry++ }) { Text("נסה שוב", style = UiTypography.secondaryAction) }
        } else if (!loading && insights.isEmpty()) item { Text("לא נמצאה מגמה מבוססת בתקופה שנבחרה. ייתכן שחסרים דיווחים לאורך זמן.", style = UiTypography.body) }
        else if (!loading) insights.forEach { insight ->
            item { InsightCard(insight) }
        }
        if (weightUnlocked) item { weightInsights() }
        item { InsightDisclaimer() }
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
