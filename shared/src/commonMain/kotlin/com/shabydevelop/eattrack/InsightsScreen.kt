package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*

@Composable
fun InsightsScreen(model: CounterViewModel, startOfDays: (Int) -> Long, hour: (Long) -> Int, openWeightInsights: () -> Unit) {
    var insights by remember { mutableStateOf<List<PersonalInsight>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(model.successSequence, retry) {
        loading = true
        error = false
        try {
            insights = model.personalInsights(startOfDays, hour)
        } catch (e: RepositoryFailure) { error = true }
        finally { loading = false }
    }
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().lazyScrollIndicator(scroll), state = scroll,
        contentPadding = PaddingValues(UiSpacing.screen), verticalArrangement = Arrangement.spacedBy(UiSpacing.medium)) {
        item { Text("ניתוח דינמי לפי הדיווחים הזמינים", style = UiTypography.body) }
        if (loading) item { Text("מנתח דיווחים", style = UiTypography.body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        else if (error) item {
            Text("לא ניתן לטעון תובנות", style = UiTypography.body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            AppOutlinedButton(onClick = { retry++ }) { Text("נסה שוב", style = UiTypography.secondaryAction) }
        } else if (insights.isEmpty()) item { Text("עדיין אין מספיק דיווחים או דפוסים בולטים להצגת תובנות.", style = UiTypography.body) }
        else insights.forEach { insight ->
            item {
                Column(verticalArrangement = Arrangement.spacedBy(UiSpacing.small)) {
                    SectionHeader(insight.title)
                    Text(insight.description, style = UiTypography.body)
                    HorizontalDivider()
                }
            }
        }
        item {
            AppOutlinedButton(onClick = openWeightInsights, modifier = Modifier.fillMaxWidth().heightIn(min = UiSpacing.touch)) {
                HabitIcon(HabitSymbol.LOCK, LocalContentColor.current)
                Spacer(Modifier.width(UiSpacing.small))
                Text("תובנות משקל — אזור מוגן", style = UiTypography.secondaryAction)
            }
        }
        item { Text("ניתוח מקומי של הדיווחים בלבד, כולל ההיסטוריה המצטברת. היעדר דיווח אינו מעיד על היעדר פעילות. אינו ייעוץ רפואי.", style = UiTypography.supporting) }
    }
}
