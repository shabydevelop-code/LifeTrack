package com.shabydevelop.eattrack

import kotlin.math.abs
import kotlin.math.roundToInt

data class TrendSeries(val values: List<Double?>, val labels: List<String>, val unit: String, val metric: String, val maximum: Double? = null, val summary: TrendSummary? = null, val positions: List<Double>? = null, val minimum: Double = 0.0, val weight: Boolean = false)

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

internal object TrendInsightEngine {
    private data class Metric(val label: String, val unit: String, val kind: InsightKind, val maximum: Double?, val read: (List<EatingEvent>) -> Double?)
    fun analyze(events: List<EatingEvent>, period: ReportPeriod, now: Long, startOfDays: (Int) -> Long, hour: (Long) -> Int): List<PersonalInsight> {
        val start = period.dayLimit?.let(startOfDays) ?: Long.MIN_VALUE
        val selected = events.filter { it.timestamp in start..now }
        if (selected.isEmpty()) return emptyList()
        val metrics = listOf(
            Metric("ארוחות בריאות", "%", InsightKind.FOOD, 100.0) { foodRate(it, FoodKind.MEAL) },
            Metric("נשנושים בריאים", "%", InsightKind.SNACK, 100.0) { foodRate(it, FoodKind.SNACK) },
            Metric("פעילות אירובית", "דק׳", InsightKind.GENERAL, null) { e -> e.filter { it.type == EventType.AEROBIC }.takeIf { it.isNotEmpty() }?.sumOf { it.minutes }?.toDouble() },
            Metric("שתיית מים", "מ״ל", InsightKind.GENERAL, null) { e -> e.filter { it.type == EventType.WATER }.takeIf { it.isNotEmpty() }?.sumOf { it.milliliters }?.toDouble() },
            Metric("דיווחי ויתור", "דיווחים", InsightKind.AVOIDED, null) { e -> e.count { it.type == EventType.AVOIDED }.takeIf { it > 0 }?.toDouble() }
        )
        // Determine the full calendar span from the selected period or oldest report.
        val daily = period == ReportPeriod.DAILY
        val span = period.dayLimit ?: run {
            val oldest = selected.minOf { it.timestamp }
            var low = 1
            var high = 1
            while (startOfDays(high) > oldest) high *= 2
            while (low < high) {
                val mid = low + (high-low)/2
                if (startOfDays(mid) <= oldest) high = mid else low = mid+1
            }
            low
        }
        // Today is incomplete: keep it out of multi-day comparisons.
        val window = if (daily) 1 else span-1
        if (!daily && window < 3) return emptyList()
        val width = if (daily) 1 else ((window+11)/12).coerceAtLeast(1)
        val count = if (daily) 6 else (window+width-1)/width
        val result = mutableListOf<PersonalInsight>()
        run {
            val buckets = List(count) { mutableListOf<EatingEvent>() }
            val boundaries = if (daily) emptyList() else List(count+1) { startOfDays(1 + (window-it*width).coerceAtLeast(0)) }
            for (event in selected) {
                val index = if (daily) hour(event.timestamp)/4 else (0 until count).firstOrNull { event.timestamp >= boundaries[it] && event.timestamp < boundaries[it+1] } ?: -1
                if (index in buckets.indices) buckets[index].add(event)
            }
            val labels = List(count) { i -> if (daily) "${i*4}:00" else "לפני ${window-i*width}–${(window-(i+1)*width+1).coerceAtLeast(1)} ימים" }
            for (metric in metrics) {
                val values = buckets.mapIndexed { i, bucket ->
                    val value = metric.read(bucket)
                    // Normalize totals to daily averages so a shorter final bucket is comparable.
                    if (value != null && !daily && metric.maximum == null) value / minOf(width, window-i*width) else value
                }
                val points = values.mapIndexedNotNull { i, v -> v?.let { i to it } }
                if (points.size < 3 || points.size * 2 < count) continue
                val first = points.first().second
                val last = points.last().second
                val scale = metric.maximum ?: points.map { it.second }.average().coerceAtLeast(1.0)
                val threshold = if (metric.maximum != null) 10.0 else scale * .20
                val (state, agreement) = classifyTrend(points.map { it.first.toDouble() to it.second }, threshold)
                val displayUnit = if (!daily && metric.maximum == null) "${metric.unit} ליום" else metric.unit
                val summary = TrendSummary(state, first, last, window, daily, points.size, count, agreement, points.size >= 5 && buckets.sumOf { it.size } >= 20)
                result.add(PersonalInsight(metric.label, "", kind = metric.kind, trend = TrendSeries(values, labels, displayUnit, metric.label, metric.maximum, summary)))
            }
        }
        return result
    }
    private fun foodRate(events: List<EatingEvent>, kind: FoodKind): Double? {
        val food = events.filter { it.type.isFood && it.foodKind == kind }
        if (food.size < 2) return null
        return 100.0 * food.count { it.classifiedType == EventType.HEALTHY } / food.size
    }
}
