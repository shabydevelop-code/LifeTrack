package com.shabydevelop.eattrack

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class ReportAction(val message: String) {
    ADD("הדיווח נשמר"), UPDATE("הדיווח עודכן"), DELETE("הדיווח נמחק"), UNDO("הדיווח בוטל")
}

class CounterViewModel(private val repository: EatingDataSource, private val clock: AppClock, private val ioDispatcher: kotlinx.coroutines.CoroutineDispatcher) : ViewModel() {
    private val mutex = Mutex()
    var report by mutableStateOf(EatingReport())
        private set
    val count: Long get() = report.total + report.healthyTotal + report.avoidedTotal + report.activity.total.count + report.water.total.count
    var error by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var feedback by mutableStateOf("")
        private set
    var feedbackType by mutableStateOf<EventType?>(null)
        private set
    var feedbackUndoId by mutableStateOf<Long?>(null)
        private set
    private var addedEventId: Long? = null
    var externalUndo: (() -> Unit)? = null
        private set
    fun publishFeedback(message: String, undo: (() -> Unit)? = null) {
        feedbackUndoId = null
        externalUndo = undo
        feedbackType = null
        feedback = message
        successSequence++
    }
    fun undoExternal(action: suspend () -> Unit) {
        externalUndo = null
        viewModelScope.launch {
            try { action(); publishFeedback(ReportAction.UNDO.message) }
            catch (e: RepositoryFailure) { publishFailure() }
        }
    }
    fun publishFailure() { externalUndo = null; feedbackUndoId = null; failureSequence++ }
    var failureSequence by mutableLongStateOf(0L)
        private set
    var successSequence by mutableLongStateOf(0L)
        private set
    var pendingReasonId by mutableStateOf<Long?>(null)
        private set
    var pendingReasonType by mutableStateOf(EventType.UNHEALTHY)
        private set
    var reasonError by mutableStateOf(false)
        private set
    var celebrationSequence by mutableLongStateOf(0L)
        private set
    var celebrationType by mutableStateOf(EventType.AVOIDED)
        private set
    private fun celebrate(type: EventType) {
        celebrationType = type
        celebrationSequence++
    }
    private var pendingFeedback: String? = null
    private fun closeReasons() {
        val message = pendingFeedback
        pendingFeedback = null
        if (message != null) {
            externalUndo = null
            feedbackUndoId = pendingReasonId
            feedbackType = pendingReasonType
            feedback = message
            successSequence++
        }
        if (pendingReasonId != null && pendingReasonType == EventType.AVOIDED) celebrate(EventType.AVOIDED)
        pendingReasonId = null
        reasonError = false
    }
    fun dismissReasons() { if (!busy) closeReasons() }
    fun saveReasons(reasons: Set<EatingReason>) {
        val id = pendingReasonId ?: return
        if (busy) return
        busy = true
        reasonError = false
        viewModelScope.launch {
            try {
                mutex.withLock { withContext(ioDispatcher) { repository.saveReasons(id, reasons, pendingReasonType) } }
                closeReasons()
            } catch (e: RepositoryFailure) { reasonError = true }
            finally { busy = false }
        }
    }
    private var lastTap: Long? = null

    init { reload() }
    fun reload() = refresh()
    fun addActivity(kind: ActivityKind, minutes: Int) = mutate(EventType.AEROBIC) {
        addedEventId = repository.addEvent(EventType.AEROBIC, kind, minutes)
        withContext(Dispatchers.Main) { celebrate(EventType.AEROBIC) }
        ReportAction.ADD.message
    }
    fun addWater(milliliters: Int) = mutate(EventType.WATER) {
        addedEventId = repository.addEvent(EventType.WATER, milliliters = milliliters)
        withContext(Dispatchers.Main) { celebrate(EventType.WATER) }
        ReportAction.ADD.message
    }
    fun addFood(kind: FoodKind, percent: Int) = mutate(if (percent == 100) EventType.HEALTHY else EventType.UNHEALTHY) {
        val id = repository.addFood(kind, percent)
        addedEventId = id
        withContext(Dispatchers.Main) {
            if (percent == 100) celebrate(EventType.HEALTHY)
            else { pendingReasonType = EventType.UNHEALTHY; pendingReasonId = id; reasonError = false }
        }
        ReportAction.ADD.message
    }
    fun increment(type: EventType) {
        if (type == EventType.AEROBIC || type == EventType.WATER) return
        val now = clock.monotonicMillis()
        if (busy || lastTap?.let { now - it < 700L } == true) return
        lastTap = now
        mutate(type) {
            val id = repository.addEvent(type)
            addedEventId = id
            withContext(Dispatchers.Main) {
                if (type == EventType.HEALTHY) celebrate(type)
                else { pendingReasonType = type; pendingReasonId = id; reasonError = false }
            }
            ReportAction.ADD.message
        }
    }
    fun updateEvent(event: EatingEvent, completed: (Boolean) -> Unit) {
        if (busy) return
        busy = true
        externalUndo = null
        feedbackUndoId = null
        viewModelScope.launch {
            try {
                mutex.withLock {
                    withContext(ioDispatcher) { repository.updateEvent(event) }
                    feedbackType = event.type
                    feedback = ReportAction.UPDATE.message
                    successSequence++
                    try {
                        report = withContext(ioDispatcher) { repository.report() }
                        error = false
                    } catch (e: RepositoryFailure) { error = true }
                }
                completed(true)
            } catch (e: RepositoryFailure) { completed(false) }
            finally { busy = false }
        }
    }
    fun deleteEvent(id: Long) = mutate {
        if (!repository.deleteEvent(id)) throw RepositoryFailure("Report not found")
        ReportAction.DELETE.message
    }
    fun undoFeedback(id: Long) {
        if (busy || feedbackUndoId != id) return
        mutate {
            if (!repository.deleteEvent(id)) throw RepositoryFailure("Report not found")
            ReportAction.UNDO.message
        }
    }
    fun undo() = mutate {
        if (repository.undoLast()) ReportAction.UNDO.message else "אין דיווח לביטול"
    }
    fun reset() = mutate { repository.reset(); "ההיסטוריה נמחקה" }

    suspend fun historyPage(days: Int?, type: EventType?, before: EatingEvent?): HistoryPage =
        withContext(ioDispatcher) { repository.historyPage(days, type, before) }

    suspend fun foodHistoryPage(days: Int?, kind: FoodKind?, before: EatingEvent?): HistoryPage =
        withContext(ioDispatcher) { repository.foodHistoryPage(days, kind, before) }

    suspend fun personalInsights(startOfDays: (Int) -> Long, hour: (Long) -> Int, period: ReportPeriod = ReportPeriod.TOTAL): List<PersonalInsight> =
        mutex.withLock {
            withContext(ioDispatcher) {
                val events = mutableListOf<EatingEvent>()
                var cursor: EatingEvent? = null
                do {
                    val page = repository.historyPage(period.dayLimit, null, cursor)
                    events.addAll(page.events)
                    cursor = page.events.lastOrNull()
                } while (page.hasMore && cursor != null)
                InsightEngine.forPeriod(events, period, clock.nowMillis(), startOfDays, hour)
            }
        }

    private fun mutate(type: EventType? = null, action: suspend () -> String) {
        if (busy) return
        busy = true
        feedback = ""
        externalUndo = null
        feedbackUndoId = null
        addedEventId = null
        viewModelScope.launch {
            try {
                mutex.withLock {
                    val message = withContext(ioDispatcher) { action() }
                    if (pendingReasonId != null && type == pendingReasonType) {
                        pendingFeedback = message
                    } else {
                        feedbackUndoId = addedEventId
                        feedbackType = type
                        feedback = message
                        successSequence++
                    }
                    report = withContext(ioDispatcher) { repository.report() }
                    error = false
                }
            } catch (e: RepositoryFailure) {
                error = true
                failureSequence++
            } finally {
                busy = false
            }
        }
    }

    private fun refresh() {
        viewModelScope.launch {
            mutex.withLock {
                try {
                    report = withContext(ioDispatcher) { repository.report() }
                    error = false
                } catch (e: RepositoryFailure) {
                    error = true
                }
            }
        }
    }
}
