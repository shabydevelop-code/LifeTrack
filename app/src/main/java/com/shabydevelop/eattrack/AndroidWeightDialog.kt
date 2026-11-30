package com.shabydevelop.eattrack

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun WeightOperations(model: CounterViewModel): Pair<suspend (Int, WeightEntry?) -> WeightPage, suspend (ReportAction, (WeightDataSource) -> Long?) -> Unit> {
    val context = LocalContext.current.applicationContext
    return Pair(
        { days, cursor -> withContext(Dispatchers.IO) { databaseOperation { WeightRepository(context).use { it.page(days, cursor) } } } },
        { operation, action ->
            val id = withContext(Dispatchers.IO) { databaseOperation { WeightRepository(context).use { action(it) } } }
            val undo: (() -> Unit)? = if (operation == ReportAction.ADD && id != null) {
                { model.undoExternal { withContext(Dispatchers.IO) { databaseOperation { WeightRepository(context).use { it.delete(id) } } } } }
            } else null
            model.publishFeedback(operation.message, undo)
        }
    )
}

@Composable
internal fun AndroidWeightDialog(model: CounterViewModel, entry: WeightEntry?, dismiss: () -> Unit) {
    val (_, mutate) = WeightOperations(model)
    WeightEntryDialog(entry, PlatformClock, ::editableWeightKg, ::parseWeightGrams,
        { timestamp, change -> DateTimeFields(timestamp, change = change) }, mutate, model::publishFailure, dismiss)
}
