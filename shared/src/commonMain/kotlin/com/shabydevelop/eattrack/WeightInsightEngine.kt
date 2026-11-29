package com.shabydevelop.eattrack

import kotlin.math.floor
import kotlin.math.ceil

object WeightInsightEngine {
    fun analyze(entries: List<WeightEntry>, day: (Long) -> String, kg: (Int) -> String): List<PersonalInsight> = analyze(entries, day, ReportPeriod.TOTAL, kg)

    fun analyze(entries: List<WeightEntry>, day: (Long) -> String, period: ReportPeriod, kg: (Int) -> String): List<PersonalInsight> {
        val ordered = entries.sortedWith(compareBy<WeightEntry> { it.timestamp }.thenBy { it.id })
        if (period == ReportPeriod.DAILY) {
            if (ordered.isEmpty()) return emptyList()
            val values = ordered.map { it.grams / 1000.0 }
            val positions = ordered.map { (it.timestamp - ordered.first().timestamp) / 86400000.0 }
            return listOf(PersonalInsight("משקל היום", "", kind = InsightKind.WEIGHT,
                trend = TrendSeries(values, ordered.map { insightDate(it.timestamp, true) }, "ק״ג", "משקל",
                    maximum = ceil(values.maxOrNull()!!) + 1,
                    positions = positions, minimum = (floor(values.minOrNull()!!) - 1).coerceAtLeast(0.0), weight = true)))
        }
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
        val chartGroups = when {
            period != ReportPeriod.TOTAL || elapsed < 31 -> daily.map { listOf(it) }
            elapsed < 90 -> ordered.groupBy { (it.timestamp - firstTime) / (7L * 86400000L) }.values.toList()
            else -> {
                val boundaries = calendarInsightBuckets(firstTime, ordered.last().timestamp).map { it.start }
                ordered.groupBy { entry ->
                    val index = boundaries.binarySearch(entry.timestamp)
                    if (index >= 0) index else -index - 2
                }.filterKeys { it >= 0 }.values.toList()
            }
        }
        val chartValues = chartGroups.map { group -> group.map { it.grams / 1000.0 }.average() }
        val chartPositions = chartGroups.map { group -> group.map { (it.timestamp-firstTime)/86400000.0 }.average() }
        val insight = if (daily.size < 5 || elapsed < 7) null else when (direction) {
            TrendDirection.UP -> "השקילות מצביעות על מגמת עלייה במשקל לאורך התקופה."
            TrendDirection.DOWN -> "השקילות מצביעות על מגמת ירידה במשקל לאורך התקופה."
            TrendDirection.STABLE -> "המשקל נשאר בטווח יציב יחסית לאורך התקופה."
            TrendDirection.VARIABLE -> "נרשמו תנודות במשקל ללא מגמת שינוי עקבית."
            else -> null
        }
        return listOf(PersonalInsight("מגמת משקל", "", kind = InsightKind.WEIGHT, trend = TrendSeries(chartValues, chartGroups.map { group ->
            val first = insightDate(group.first().timestamp)
            val last = insightDate(group.last().timestamp)
            if (first == last) first else "$first – $last (ממוצע)"
        }, "ק״ג", "משקל", maximum, summary, chartPositions, minimum, true, insight = insight)))
    }
}
