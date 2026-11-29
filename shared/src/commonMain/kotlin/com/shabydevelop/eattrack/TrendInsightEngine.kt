package com.shabydevelop.eattrack

import kotlin.math.abs
import kotlin.math.roundToInt

data class TrendSeries(val values: List<Double?>, val labels: List<String>, val unit: String, val metric: String, val maximum: Double? = null)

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
                val displayUnit = if (!daily && metric.maximum == null) "${metric.unit} ליום" else metric.unit
                val unit = if (metric.maximum != null) "נקודות אחוז" else displayUnit
                result.add(PersonalInsight("$state — ${metric.label}", "$duration; ${points.size} מתוך $count מקטעים עם נתון מתאים. $confidence. ערך ראשון ${first.roundToInt()} וערך אחרון ${last.roundToInt()} $displayUnit. מקטע ללא דיווח מתאים אינו אפס.", "${if(change>0) "+" else ""}$change $unit", metric.kind, trend = TrendSeries(values, labels, displayUnit, metric.label, metric.maximum)))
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
