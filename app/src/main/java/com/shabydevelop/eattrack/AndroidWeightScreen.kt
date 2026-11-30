package com.shabydevelop.eattrack

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

@Composable
internal fun WeightOperations(model: CounterViewModel): Pair<suspend (Int, WeightEntry?) -> WeightPage, suspend ((WeightDataSource) -> Unit) -> Unit> {
    val context = LocalContext.current.applicationContext
    return Pair(
        { days, cursor -> withContext(Dispatchers.IO) { databaseOperation { WeightRepository(context).use { it.page(days, cursor) } } } },
        { action -> withContext(Dispatchers.IO) { databaseOperation { WeightRepository(context).use { action(it) } } }; model.publishFeedback("השקילה נשמרה", null) }
    )
}

@Composable
internal fun AndroidWeightDialog(model: CounterViewModel, entry: WeightEntry?, dismiss: () -> Unit) {
    val (_, mutate) = WeightOperations(model)
    WeightEntryDialog(entry, PlatformClock, ::editableWeightKg, ::parseWeightGrams,
        { timestamp, change -> DateTimeFields(timestamp, change = change) }, mutate, model::publishFailure, dismiss)
}
