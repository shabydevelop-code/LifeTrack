package com.shabydevelop.eattrack

import kotlin.math.abs
import kotlin.math.roundToInt

data class TrendSeries(val values: List<Double?>, val labels: List<String>, val unit: String, val metric: String, val maximum: Double? = null)

internal object TrendInsightEngine {
    private data class Metric(val label: String, val unit: String, val kind: InsightKind, val maximum: Double?, val read: (List<EatingEvent>) -> Double?)
    fun analyze(events: List<EatingEvent>, period: ReportPeriod, now: Long, startOfDays: (Int) -> Long, hour: (Long) -> Int): List<PersonalInsight> {
        val selected = events.filter { it.timestamp <= now && it.timestamp >= (period.dayLimit?.let(startOfDays) ?: Long.MIN_VALUE) }
        if (selected.isEmpty()) return emptyList()
        val metrics = listOf(
            Metric("ארוחות בריאות", "%", InsightKind.FOOD, 100.0) { foodRate(it, FoodKind.MEAL) },
            Metric("נשנושים בריאים", "%", InsightKind.SNACK, 100.0) { foodRate(it, FoodKind.SNACK) },
            Metric("פעילות אירובית", "דק׳", InsightKind.GENERAL, null) { e -> e.filter { it.type == EventType.AEROBIC }.takeIf { it.isNotEmpty() }?.sumOf { it.minutes }?.toDouble() },
            Metric("שתיית מים", "מ״ל", InsightKind.GENERAL, null) { e -> e.filter { it.type == EventType.WATER }.takeIf { it.isNotEmpty() }?.sumOf { it.milliliters }?.toDouble() },
            Metric("דיווחי ויתור", "דיווחים", InsightKind.AVOIDED, null) { e -> e.count { it.type == EventType.AVOIDED }.takeIf { it > 0 }?.toDouble() }
        )
        val windows = when (period) {
            ReportPeriod.DAILY -> listOf(1)
            ReportPeriod.WEEKLY -> listOf(6)
            ReportPeriod.MONTHLY -> listOf(28, 6)
            ReportPeriod.TOTAL -> listOf(84, 28, 6)
        }
        val result = mutableListOf<PersonalInsight>()
        for (window in windows) {
            val width = when { window == 84 -> 14; window == 28 -> 7; else -> 1 }
            val count = if (window == 1) 6 else window / width
            val buckets = List(count) { mutableListOf<EatingEvent>() }
            val boundaries = if (window == 1) emptyList() else List(count + 1) { startOfDays(window + 1 - it * width) }
            for (event in selected) {
                val index = if (window == 1) hour(event.timestamp) / 4 else (0 until count).firstOrNull { event.timestamp >= boundaries[it] && event.timestamp < boundaries[it+1] } ?: -1
                if (index in buckets.indices) buckets[index].add(event)
            }
            val labels = List(count) { i -> if (window == 1) "${i*4}:00" else if (width == 1) "לפני ${window-i} ימים" else "תקופה ${i+1}" }
            for (metric in metrics) {
                val values = buckets.map(metric.read)
                val points = values.mapIndexedNotNull { i, v -> v?.let { i to it } }
                if (points.size < 3 || points.size * 2 < count) continue
                val first = points.first().second
                val last = points.last().second
                val range = points.maxOf { it.second } - points.minOf { it.second }
                val scale = metric.maximum ?: points.map { it.second }.average().coerceAtLeast(1.0)
                val threshold = if (metric.maximum != null) 10.0 else scale * .20
                val xMean = points.map { it.first }.average()
                val yMean = points.map { it.second }.average()
                val slope = points.sumOf { (it.first-xMean)*(it.second-yMean) } / points.sumOf { (it.first-xMean)*(it.first-xMean) }
                val fittedChange = slope * (points.last().first-points.first().first)
                val steps = points.zipWithNext { a,b -> b.second-a.second }
                val agreement = steps.count { if (slope > 0) it >= 0 else it <= 0 }.toDouble()/steps.size
                val state = when {
                    range <= threshold -> "יציבות"
                    abs(fittedChange) >= threshold && agreement >= .67 && abs(last-first) >= threshold && (last-first)*slope > 0 -> if (slope > 0) "מגמת עלייה" else "מגמת ירידה"
                    else -> "תנודתיות"
                }
                val duration = if (window == 1) "היום" else "$window ימים שהסתיימו"
                val confidence = if (points.size >= 5 && buckets.sumOf { it.size } >= 20) "תצפית עם כיסוי רחב יותר" else "תצפית ראשונית"
                val change = (last-first).roundToInt()
                val unit = if (metric.maximum != null) "נקודות אחוז" else metric.unit
                result.add(PersonalInsight("$state — ${metric.label}", "$duration; ${points.size} מתוך $count מקטעים עם נתון מתאים. $confidence. ערך ראשון ${first.roundToInt()} וערך אחרון ${last.roundToInt()} ${metric.unit}. מקטע ללא דיווח מתאים אינו אפס.", "${if(change>0) "+" else ""}$change $unit", metric.kind, trend = TrendSeries(values, labels, metric.unit, metric.label, metric.maximum)))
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
