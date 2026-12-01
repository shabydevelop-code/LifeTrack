package com.shabydevelop.eattrack

import kotlin.math.floor
import kotlin.math.ceil

object WeightInsightEngine {
    private fun measuredChange(entries: List<WeightEntry>, kg: (Int) -> String): String? {
        if (entries.size < 2) return null
        val delta = entries.last().grams - entries.first().grams
        return if (delta == 0) "לא נרשם שינוי בין המדידה הראשונה לאחרונה."
        else "נרשמה ${if (delta < 0) "ירידה" else "עלייה"} של ${kg(kotlin.math.abs(delta))} ק״ג בין המדידה הראשונה לאחרונה. עדיין לא ניתן לקבוע מגמה מתמשכת."
    }

    fun analyze(entries: List<WeightEntry>, day: (Long) -> String, kg: (Int) -> String): List<PersonalInsight> = analyze(entries, day, ReportPeriod.TOTAL, kg)

    fun analyze(entries: List<WeightEntry>, day: (Long) -> String, period: ReportPeriod, kg: (Int) -> String): List<PersonalInsight> {
        val ordered = entries.sortedWith(compareBy<WeightEntry> { it.timestamp }.thenBy { it.id })
        if (period == ReportPeriod.DAILY || ordered.map { day(it.timestamp) }.distinct().size == 1) {
            if (ordered.isEmpty()) return emptyList()
            val values = ordered.map { it.grams / 1000.0 }
            val positions = ordered.map { (it.timestamp - ordered.first().timestamp) / 86400000.0 }
            return listOf(PersonalInsight("משקל", "", kind = InsightKind.WEIGHT,
                trend = TrendSeries(values, ordered.map { insightDate(it.timestamp, true) }, "ק״ג", "משקל",
                    maximum = ceil(values.maxOrNull()!!) + 1,
                    positions = positions, minimum = (floor(values.minOrNull()!!) - 1).coerceAtLeast(0.0), weight = true, insight = measuredChange(ordered, kg),
                    startLabel = insightDate(ordered.first().timestamp, period == ReportPeriod.DAILY),
                    endLabel = insightDate(ordered.last().timestamp, period == ReportPeriod.DAILY))))
        }
        val daily = ordered.groupBy { day(it.timestamp) }.values.map { it.last() }
        if (daily.isEmpty()) return emptyList()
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
        val established = daily.size >= 5 && elapsed >= 7
        val insight = when (direction) {
            TrendDirection.UP -> if (established) "השקילות מצביעות על מגמת עלייה במשקל לאורך התקופה." else "מסתמנת מגמת עלייה ראשונית במשקל."
            TrendDirection.DOWN -> if (established) "השקילות מצביעות על מגמת ירידה במשקל לאורך התקופה." else "מסתמנת מגמת ירידה ראשונית במשקל."
            TrendDirection.STABLE -> if (established) "המשקל נשאר בטווח יציב יחסית לאורך התקופה." else "במדידות עד כה נרשמו שינויים קטנים במשקל."
            TrendDirection.VARIABLE -> "נרשמו תנודות במשקל ללא מגמת שינוי עקבית."
            else -> measuredChange(daily, kg)
        }
        return listOf(PersonalInsight("משקל", "", kind = InsightKind.WEIGHT, trend = TrendSeries(chartValues, chartGroups.map { group ->
            val first = insightDate(group.first().timestamp)
            val last = insightDate(group.last().timestamp)
            if (first == last) first else "$first – $last (ממוצע)"
        }, "ק״ג", "משקל", maximum, summary, chartPositions, minimum, true, insight = insight,
            startLabel = insightDate(ordered.first().timestamp), endLabel = insightDate(ordered.last().timestamp))))
    }
}
