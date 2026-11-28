package com.shabydevelop.eattrack

object WeightInsightEngine {
    fun analyze(entries: List<WeightEntry>, day: (Long) -> String, kg: (Int) -> String): List<PersonalInsight> {
        val ordered = entries.sortedWith(compareBy<WeightEntry> { it.timestamp }.thenBy { it.id })
        val daily = ordered.groupBy { day(it.timestamp) }.values.map { it.last() }
        if (daily.isEmpty()) return emptyList()
        val result = mutableListOf(PersonalInsight("מדידה אחרונה", "${kg(ordered.last().grams)} ק״ג"))
        if (daily.size < 2) return result
        val change = daily.last().grams - daily.first().grams
        val label = when { change < 0 -> "ירידה של ${kg(-change)} ק״ג"; change > 0 -> "עלייה של ${kg(change)} ק״ג"; else -> "ללא שינוי" }
        result.add(PersonalInsight("שינוי בין מדידות", "$label בין ${day(daily.first().timestamp)} ל־${day(daily.last().timestamp)}. מבוסס על ${daily.size} ימי מדידה."))
        if (daily.size >= 3) {
            val low = daily.minOf { it.grams }
            val high = daily.maxOf { it.grams }
            result.add(PersonalInsight("טווח המדידות", "${kg(low)}–${kg(high)} ק״ג. תנודות קצרות אינן בהכרח שינוי מתמשך."))
        }
        return result
    }
}
