package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*

@Composable
fun WeightInsightsScreen(load: suspend () -> List<PersonalInsight>) {
    var insights by remember { mutableStateOf<List<PersonalInsight>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry) {
        loading = true
        error = false
        try { insights = load() }
        catch (e: RepositoryFailure) { error = true }
        finally { loading = false }
    }
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().lazyScrollIndicator(scroll), state = scroll,
        contentPadding = PaddingValues(UiSpacing.screen), verticalArrangement = Arrangement.spacedBy(UiSpacing.medium)) {
        if (loading) item { Text("מנתח מדידות", style = UiTypography.body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        else if (error) item {
            Text("לא ניתן לטעון תובנות משקל", style = UiTypography.body)
            AppOutlinedButton(onClick = { retry++ }) { Text("נסה שוב") }
        } else if (insights.isEmpty()) item { Text("אין מדידות משקל בתקופה", style = UiTypography.body) }
        else insights.forEach { insight ->
            item {
                SectionHeader(insight.title)
                Text(insight.description, style = UiTypography.body)
                HorizontalDivider()
            }
        }
        item { Text("ניתוח מקומי של כל ההיסטוריה, לפי המדידה האחרונה בכל יום. אינו ייעוץ רפואי.", style = UiTypography.supporting) }
    }
}
