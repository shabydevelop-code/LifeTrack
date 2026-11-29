package com.shabydevelop.eattrack

import kotlin.math.floor
import kotlin.math.ceil

object WeightInsightEngine {
    fun analyze(entries: List<WeightEntry>, day: (Long) -> String, kg: (Int) -> String): List<PersonalInsight> = analyze(entries, day, ReportPeriod.TOTAL, kg)

    fun analyze(entries: List<WeightEntry>, day: (Long) -> String, period: ReportPeriod, kg: (Int) -> String): List<PersonalInsight> {
        val ordered = entries.sortedWith(compareBy<WeightEntry> { it.timestamp }.thenBy { it.id })
        val daily = ordered.groupBy { day(it.timestamp) }.values.map { it.last() }
        if (daily.isEmpty()) return emptyList()
        if (daily.size == 1) return listOf(PersonalInsight("מדידה אחרונה", "", "${kg(daily.last().grams)} ק״ג", InsightKind.WEIGHT))
        val firstTime = daily.first().timestamp
        val positions = daily.map { (it.timestamp-firstTime)/86400000.0 }
        val values = daily.map { it.grams/1000.0 }
        val elapsed = positions.last()
        val (direction, agreement) = if (elapsed >= 2.0) classifyTrend(positions.zip(values), 0.5) else TrendDirection.INSUFFICIENT to 0.0
        val summary = TrendSummary(direction, values.first(), values.last(), ceil(elapsed).toInt(), period == ReportPeriod.DAILY, daily.size, daily.size, agreement, daily.size >= 5 && elapsed >= 7, elapsed)
        val minimum = (floor(values.minOrNull()!!)-1).coerceAtLeast(0.0)
        val maximum = ceil(values.maxOrNull()!!)+1
        return listOf(PersonalInsight("מגמת משקל", "", kind = InsightKind.WEIGHT, trend = TrendSeries(values, daily.map { day(it.timestamp) }, "ק״ג", "משקל", maximum, summary, positions, minimum, true)))
    }
}
