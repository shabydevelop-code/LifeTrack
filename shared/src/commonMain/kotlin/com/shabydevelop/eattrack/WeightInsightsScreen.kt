package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier

@Composable
fun WeightInsightsScreen(period: Int, onInsightFound: (Boolean) -> Unit, load: suspend (Int) -> List<PersonalInsight>) {
    var insights by remember(period) { mutableStateOf<List<PersonalInsight>>(emptyList()) }
    var loading by remember(period) { mutableStateOf(true) }
    var error by remember(period) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry, period) {
        loading = true
        error = false
        try { insights = load(period) }
        catch (e: RepositoryFailure) { error = true }
        finally { loading = false }
    }
    val found = !loading && !error && insights.any { it.trend?.insightStatus == InsightStatus.FOUND }
    LaunchedEffect(found) { onInsightFound(found) }
    ScreenLoading(loading, "מנתח מדידות...")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(UiSpacing.medium)) {
        if (!loading && error) {
            Text("לא ניתן לטעון תובנות משקל", style = UiTypography.body)
            AppOutlinedButton(onClick = { loading = true; error = false; retry++ }) { Text("נסה שוב") }
        } else if (!loading && insights.isEmpty()) { Text("אין דיווחי משקל בתקופה שנבחרה.", style = UiTypography.body) }
        else if (!loading) insights.forEach { insight ->
            InsightCard(insight)
        }
    }
}
