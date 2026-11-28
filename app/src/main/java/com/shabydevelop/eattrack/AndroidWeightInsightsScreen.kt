package com.shabydevelop.eattrack

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun AndroidWeightInsightsScreen() {
    val context = LocalContext.current.applicationContext
    WeightInsightsScreen {
        withContext(Dispatchers.IO) {
            databaseOperation {
                WeightRepository(context).use { repo ->
                    val entries = mutableListOf<WeightEntry>()
                    var cursor: WeightEntry? = null
                    do {
                        val page = repo.page(60, cursor)
                        entries.addAll(page.entries)
                        cursor = page.entries.lastOrNull()
                    } while (page.hasMore && cursor != null)
                    WeightInsightEngine.analyze(entries, PlatformDateTime::date) { grams ->
                        String.format(Locale.getDefault(), "%.1f", grams / 1000.0)
                    }
                }
            }
        }
    }
}
