package com.shabydevelop.eattrack

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign

@Composable
internal fun InsightCard(insight: PersonalInsight) {
    val symbol = when (insight.kind) {
        InsightKind.GENERAL -> HabitSymbol.INSIGHTS
        InsightKind.FOOD -> HabitSymbol.FOOD
        InsightKind.SNACK -> HabitSymbol.SNACK
        InsightKind.AVOIDED -> HabitSymbol.AVOIDED
        InsightKind.WEIGHT -> HabitSymbol.WEIGHT
    }
    OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = UiShapes.control,
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(UiSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(UiSpacing.normal)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UiSpacing.normal)) {
                HabitIcon(symbol, UiColors.primary, UiSpacing.habitActionIcon)
                Text(insight.title, Modifier.weight(1f).semantics { heading() },
                    style = UiTypography.sectionTitle, color = MaterialTheme.colorScheme.onSurface)
            }
            insight.value?.let { Text(it, style = UiTypography.counter, color = metricTextColor(it, UiColors.primary)) }
            if (insight.description.isNotBlank()) Text(insight.description, style = UiTypography.body)
            insight.trend?.let { series ->
                if (series.values.any { it != null }) TrendDetails(series)
                HorizontalDivider()
                Text("תובנה", style = UiTypography.sectionTitle, modifier = Modifier.semantics { heading() })
                Text(series.insight ?: when (series.insightStatus) {
                    InsightStatus.NO_PATTERN -> "לא זוהתה מגמה ברורה בתקופה שנבחרה."
                    else -> "אין מספיק דיווחים לזיהוי מגמה."
                }, style = UiTypography.body)
            }
            insight.recommendation?.let { HorizontalDivider(); Text("הצעה מעשית: " + it, style = UiTypography.body) }
        }
    }
}

@Composable
internal fun FoodInsightCard(insights: List<PersonalInsight>) {
    val snack = insights.first().kind == InsightKind.SNACK
    OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = UiShapes.control,
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(UiSpacing.screen), verticalArrangement = Arrangement.spacedBy(UiSpacing.normal)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(UiSpacing.normal)) {
                HabitIcon(if (snack) HabitSymbol.SNACK else HabitSymbol.FOOD, UiColors.primary, UiSpacing.habitActionIcon)
                Text(if (snack) "נשנושים" else "ארוחות", Modifier.weight(1f).semantics { heading() }, style = UiTypography.sectionTitle)
            }
            insights.forEach { item ->
                val series = item.trend
                if (series != null && series.values.any { it != null }) {
                    Text(item.title, Modifier.semantics { heading() }, style = UiTypography.sectionTitle)
                    item.value?.let { Text(it, style = UiTypography.counter, color = metricTextColor(it, UiColors.primary)) }
                    if (item.description.isNotBlank()) Text(item.description, style = UiTypography.body)
                    TrendDetails(series)
                }
            }
            HorizontalDivider()
            Text("תובנה", Modifier.semantics { heading() }, style = UiTypography.sectionTitle)
            Text(insights.firstNotNullOfOrNull { it.trend?.insight } ?: "לא זוהתה מגמה ברורה בתקופה שנבחרה.", style = UiTypography.body)
        }
    }
}

@Composable
internal fun InsightDisclaimer() {
    Text("התובנות אינן ייעוץ רפואי.", Modifier.fillMaxWidth(),
        style = UiTypography.tableCell, textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurface)
}
