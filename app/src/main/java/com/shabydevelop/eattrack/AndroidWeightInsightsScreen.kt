package com.shabydevelop.eattrack

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun AndroidWeightInsightsScreen(period: Int, onInsightFound: (Boolean) -> Unit) {
    val context = LocalContext.current.applicationContext
    WeightInsightsScreen(period, onInsightFound) { days ->
        withContext(Dispatchers.IO) {
            databaseOperation {
                WeightRepository(context).use { repo ->
                    val entries = mutableListOf<WeightEntry>()
                    var cursor: WeightEntry? = null
                    do {
                        val page = repo.page(days, cursor)
                        entries.addAll(page.entries)
                        cursor = page.entries.lastOrNull()
                    } while (page.hasMore && cursor != null)
                    WeightInsightEngine.analyze(entries.filter { it.timestamp <= PlatformClock.nowMillis() }, PlatformDateTime::date, ReportPeriod.fromDays(days)) { grams ->
                        String.format(Locale.getDefault(), "%.1f", grams / 1000.0)
                    }
                }
            }
        }
    }
}
