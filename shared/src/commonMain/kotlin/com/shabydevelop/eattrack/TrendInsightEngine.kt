package com.shabydevelop.eattrack

import kotlin.math.abs
import kotlin.math.roundToInt

data class TrendSeries(val values: List<Double?>, val labels: List<String>, val unit: String, val metric: String, val maximum: Double? = null, val summary: TrendSummary? = null, val positions: List<Double>? = null, val minimum: Double = 0.0, val weight: Boolean = false, val bars: Boolean = false)

enum class TrendDirection { STABLE, UP, DOWN, VARIABLE, INSUFFICIENT }

internal fun classifyTrend(points: List<Pair<Double, Double>>, threshold: Double): Pair<TrendDirection, Double> {
    if (points.size < 3) return TrendDirection.INSUFFICIENT to 0.0
    val first = points.first().second
    val last = points.last().second
    val range = points.maxOf { it.second } - points.minOf { it.second }
    val xMean = points.map { it.first }.average()
    val yMean = points.map { it.second }.average()
    val denominator = points.sumOf { (it.first-xMean)*(it.first-xMean) }
    if (denominator == 0.0) return TrendDirection.INSUFFICIENT to 0.0
    val slope = points.sumOf { (it.first-xMean)*(it.second-yMean) } / denominator
    val fittedChange = slope * (points.last().first-points.first().first)
    val steps = points.zipWithNext { a,b -> b.second-a.second }
    val agreement = steps.count { if (slope > 0) it >= 0 else it <= 0 }.toDouble()/steps.size
    val state = when {
        range <= threshold -> TrendDirection.STABLE
        abs(fittedChange) >= threshold && agreement >= .67 && abs(last-first) >= threshold && (last-first)*slope > 0 -> if (slope > 0) TrendDirection.UP else TrendDirection.DOWN
        else -> TrendDirection.VARIABLE
    }
    return state to agreement
}
data class TrendSummary(val direction: TrendDirection, val first: Double, val last: Double, val days: Int, val daily: Boolean, val observed: Int, val segments: Int, val agreement: Double, val broaderCoverage: Boolean, val elapsedDays: Double? = null)

internal data class InsightBucket(val start: Long, val label: String)
internal expect fun calendarInsightBuckets(start: Long, now: Long): List<InsightBucket>

internal object TrendInsightEngine {
    private data class Metric(val label: String, val unit: String, val kind: InsightKind, val matches: (EatingEvent) -> Boolean, val amount: (EatingEvent) -> Double = { 1.0 })
    fun analyze(events: List<EatingEvent>, period: ReportPeriod, now: Long, startOfDays: (Int) -> Long, hour: (Long) -> Int): List<PersonalInsight> {
        val selected = events.filter { it.timestamp in (period.dayLimit?.let(startOfDays) ?: Long.MIN_VALUE)..now }.sortedBy { it.timestamp }
        if (selected.isEmpty()) return emptyList()
        val metrics = listOf(
            Metric("ארוחות בריאות", "דיווחים", InsightKind.FOOD, { it.type.isFood && it.foodKind == FoodKind.MEAL && it.classifiedType == EventType.HEALTHY }),
            Metric("נשנושים בריאים", "דיווחים", InsightKind.SNACK, { it.type.isFood && it.foodKind == FoodKind.SNACK && it.classifiedType == EventType.HEALTHY }),
            Metric("נשנושים לא בריאים", "דיווחים", InsightKind.SNACK, { it.type.isFood && it.foodKind == FoodKind.SNACK && it.classifiedType == EventType.UNHEALTHY }),
            Metric("פעילות אירובית", "דק׳", InsightKind.GENERAL, { it.type == EventType.AEROBIC }, { it.minutes.toDouble() }),
            Metric("שתיית מים", "מ״ל", InsightKind.GENERAL, { it.type == EventType.WATER }, { it.milliliters.toDouble() }),
            Metric("דיווחי ויתור", "דיווחים", InsightKind.AVOIDED, { it.type == EventType.AVOIDED })
        )
        val daily = period == ReportPeriod.DAILY
        val span = period.dayLimit ?: run {
            val oldest = selected.first().timestamp
            var low = 1
            var high = 1
            while (startOfDays(high) > oldest) high *= 2
            while (low < high) {
                val mid = low + (high-low)/2
                if (startOfDays(mid) <= oldest) high = mid else low = mid+1
            }
            low
        }
        val width = if (span <= 31) 1 else 7
        val count = (span+width-1)/width
        val calendar = if (span > 90) calendarInsightBuckets(startOfDays(span), now) else emptyList()
        val boundaries = if (calendar.isNotEmpty()) calendar.map { it.start } else List(count) { startOfDays(span-it*width) }
        return metrics.mapNotNull { metric ->
            val reports = selected.filter(metric.matches)
            if (reports.isEmpty()) return@mapNotNull null
            val values = if (daily) reports.map(metric.amount) else {
                val totals = MutableList(boundaries.size) { 0.0 }
                for (event in reports) {
                    val found = boundaries.binarySearch(event.timestamp)
                    val index = if (found >= 0) found else -found-2
                    if (index in totals.indices) totals[index] += metric.amount(event)
                }
                totals
            }
            val labels = values.indices.map { i -> if (daily) "דיווח ${i+1}" else if (calendar.isNotEmpty()) calendar[i].label else "ימים ${i*width+1}–${minOf(span,(i+1)*width)}" }
            val bucket = when {
                daily -> "כל עמודה: דיווח"
                calendar.isNotEmpty() -> "כל עמודה: ${if (span <= 366) "חודש" else if (span <= 1096) "רבעון" else "שנה או מספר שנים"} (התקופה האחרונה חלקית)"
                width == 1 -> "כל עמודה: יום"
                else -> "כל עמודה: עד $width ימים"
            }
            PersonalInsight(metric.label, bucket, value = "${reports.sumOf(metric.amount).roundToInt()} ${metric.unit}", kind = metric.kind,
                trend = TrendSeries(values, labels, metric.unit, metric.label, bars = true))
        }
    }
}
