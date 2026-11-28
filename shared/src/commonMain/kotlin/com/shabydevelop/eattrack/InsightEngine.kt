package com.shabydevelop.eattrack

data class PersonalInsight(val title: String, val description: String)

object InsightEngine {
    fun analyze(events: List<EatingEvent>, currentStart: Long, previousStart: Long, now: Long, hour: (Long) -> Int): List<PersonalInsight> {
        val current = events.filter { it.timestamp in currentStart..now }
        val previous = events.filter { it.timestamp >= previousStart && it.timestamp < currentStart }
        val result = mutableListOf<PersonalInsight>()
        fun percent(n: Int, total: Int) = (100L * n / total).toInt()
        for (kind in FoodKind.entries) {
            val recent = current.filter { it.foodKind == kind && it.type.isFood }
            val earlier = previous.filter { it.foodKind == kind && it.type.isFood }
            if (recent.size >= 10 && earlier.size >= 10) {
                val a = percent(earlier.count { it.classifiedType == EventType.HEALTHY }, earlier.size)
                val b = percent(recent.count { it.classifiedType == EventType.HEALTHY }, recent.size)
                if (kotlin.math.abs(b - a) >= 10) {
                    val label = if (kind == FoodKind.MEAL) "ארוחות" else "נשנושים"
                    result.add(PersonalInsight("שינוי בדפוסי $label", "שיעור הדיווחים הבריאים: $b% לעומת $a% בתקופה הקודמת (מתוך ${recent.size} לעומת ${earlier.size} דיווחים)."))
                }
            }
        }
        val snacks = current.filter { it.foodKind == FoodKind.SNACK && it.classifiedType == EventType.UNHEALTHY }
        if (snacks.size >= 10) {
            val evening = snacks.count { hour(it.timestamp) in 20..23 }
            if (evening * 2 > snacks.size) result.add(PersonalInsight("נשנושים בשעות הערב", "${percent(evening, snacks.size)}% מהנשנושים הלא בריאים שדווחו היו בין 20:00 לחצות ($evening מתוך ${snacks.size})."))
        }
        fun reasons(type: EventType, title: String) {
            val reports = current.filter { it.classifiedType == type && it.reasons.isNotEmpty() }
            if (reports.size < 5) return
            val counts = reports.flatMap { it.reasons.distinct() }.groupingBy { it }.eachCount()
            val top = counts.values.maxOrNull() ?: return
            val leaders = counts.filterValues { it == top }.keys
            if (top >= 3 && leaders.size == 1) result.add(PersonalInsight(title, "${leaders.first().label} — הופיע ב־$top מתוך ${reports.size} דיווחים שכללו סיבות."))
        }
        reasons(EventType.UNHEALTHY, "סיבה חוזרת לאכילה לא בריאה")
        reasons(EventType.AVOIDED, "התמודדות עם פיתויים")
        return result
    }
}
