package com.shabydevelop.eattrack

object WeightInsightEngine {
    fun analyze(entries: List<WeightEntry>, day: (Long) -> String, kg: (Int) -> String): List<PersonalInsight> = analyze(entries, day, ReportPeriod.TOTAL, kg)

    fun analyze(entries: List<WeightEntry>, day: (Long) -> String, period: ReportPeriod, kg: (Int) -> String): List<PersonalInsight> {
        val ordered = entries.sortedWith(compareBy<WeightEntry> { it.timestamp }.thenBy { it.id })
        val daily = ordered.groupBy { day(it.timestamp) }.values.map { it.last() }
        if (daily.isEmpty()) return emptyList()
        val result = mutableListOf(PersonalInsight("מדידה אחרונה", "", "${kg(ordered.last().grams)} ק״ג", InsightKind.WEIGHT))
        if (daily.size < 2) return result
        val change = daily.last().grams - daily.first().grams
        val label = when { change < 0 -> "ירידה של ${kg(-change)} ק״ג"; change > 0 -> "עלייה של ${kg(change)} ק״ג"; else -> "ללא שינוי" }
        result.add(PersonalInsight(if (period == ReportPeriod.TOTAL) "שינוי מצטבר מתחילת המעקב" else "שינוי במשקל בתקופה", "$label בין ${day(daily.first().timestamp)} ל־${day(daily.last().timestamp)}. מבוסס על ${daily.size} ימי מדידה.", kind = InsightKind.WEIGHT))
        if (daily.size >= 3) {
            val low = daily.minOf { it.grams }
            val high = daily.maxOf { it.grams }
            result.add(PersonalInsight("טווח המדידות", "תנודות קצרות אינן בהכרח שינוי מתמשך.", "${kg(low)}–${kg(high)} ק״ג", InsightKind.WEIGHT))
        }
        if (daily.size >= 4) {
            val recent = daily.takeLast(3)
            val difference = recent.last().grams - recent.first().grams
            val recentLabel = when { difference < 0 -> "ירידה של ${kg(-difference)} ק״ג"; difference > 0 -> "עלייה של ${kg(difference)} ק״ג"; else -> "ללא שינוי" }
            result.add(PersonalInsight("שינוי במדידות האחרונות", "בין ${day(recent.first().timestamp)} ל־${day(recent.last().timestamp)} (שלושה ימי מדידה אחרונים).", recentLabel, InsightKind.WEIGHT))
        }
        return result
    }
}
