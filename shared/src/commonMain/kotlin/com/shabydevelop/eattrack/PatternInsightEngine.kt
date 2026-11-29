package com.shabydevelop.eattrack

import kotlin.math.abs
import kotlin.math.roundToInt

internal object PatternInsightEngine {
    private data class Candidate(val score: Double, val group: String, val insight: PersonalInsight)
    private fun rate(events: List<EatingEvent>) = events.count { it.classifiedType == EventType.UNHEALTHY }.toDouble() / events.size
    private fun pct(value: Double) = (value * 100).roundToInt()
    fun analyze(events: List<EatingEvent>, period: ReportPeriod, now: Long, startOfDays: (Int) -> Long, hour: (Long) -> Int): List<PersonalInsight> {
        val start = period.dayLimit?.let(startOfDays) ?: Long.MIN_VALUE
        val selected = events.filter { it.timestamp in start..now }
        if (selected.isEmpty()) return emptyList()
        val candidates = mutableListOf<Candidate>()
        fun add(group: String, strength: Double, support: Int, title: String, description: String, value: String, kind: InsightKind, advice: String) {
            candidates.add(Candidate(strength * minOf(1.0, support / 40.0), group, PersonalInsight(title, description, value, kind, advice)))
        }
        val food = selected.filter { it.type.isFood }
        val snacks = food.filter { it.foodKind == FoodKind.SNACK }
        for (band in 0..5) {
            val inside = snacks.filter { hour(it.timestamp) / 4 == band }
            val outside = snacks.filter { hour(it.timestamp) / 4 != band }
            if (inside.size < 10 || outside.size < 10) continue
            val delta = rate(inside) - rate(outside)
            if (delta >= .20) {
                val from = (band * 4).toString().padStart(2, '0')
                val to = ((band + 1) * 4).toString().padStart(2, '0')
                add("hours", delta, minOf(inside.size, outside.size) * 2, "חלון זמן רגיש לנשנושים",
                    "בשעות $from:00–$to:00 שיעור הנשנושים הלא בריאים מתוך הדיווחים היה ${pct(rate(inside))}% לעומת ${pct(rate(outside))}% בשאר השעות (${inside.size} מול ${outside.size} דיווחים).",
                    "+${pct(delta)} נקודות אחוז", InsightKind.SNACK, "אפשר להכין חלופה מתאימה מראש לשעות אלו.")
            }
        }
        val ordered = selected.sortedByDescending { it.timestamp }
        val days = mutableListOf<List<EatingEvent>>()
        var cursor = 0
        var day = 1
        while (cursor < ordered.size && (period.dayLimit == null || day <= period.days)) {
            val lower = startOfDays(day++)
            val bucket = mutableListOf<EatingEvent>()
            while (cursor < ordered.size && ordered[cursor].timestamp >= lower) bucket.add(ordered[cursor++])
            days.add(bucket)
        }
        val completed = days.drop(1)
        val observed = completed.filter { bucket -> bucket.any { it.type.isFood } }
        for (type in listOf(EventType.AEROBIC, EventType.WATER)) {
            val yes = observed.filter { bucket -> bucket.any { it.type == type } }
            val no = observed.filter { bucket -> bucket.none { it.type == type } }
            if (yes.size < 4 || no.size < 4) continue
            val a = yes.flatten().filter { it.type.isFood }
            val b = no.flatten().filter { it.type.isFood }
            if (a.size < 12 || b.size < 12) continue
            val delta = rate(b) - rate(a)
            if (abs(delta) >= .20) {
                val label = if (type == EventType.AEROBIC) "פעילות אירובית" else "שתיית מים"
                add("association-$type", abs(delta), minOf(a.size,b.size)*2, "קשר בין דיווחי $label לאכילה",
                    "שיעור דיווחי האכילה הבריאה היה ${100-pct(rate(a))}% ב־${yes.size} ימים עם דיווחי $label, לעומת ${100-pct(rate(b))}% ב־${no.size} ימים ללא דיווח כזה. אין בכך הוכחה לסיבתיות או להיעדר פעילות.",
                    "${pct(abs(delta))} נקודות אחוז", InsightKind.FOOD, "כדאי לבדוק אם סדר היום בימים אלו שונה ולשמור על דיווח עקבי.")
            }
        }
        val half = completed.size / 2
        if (half >= 3) for (kind in FoodKind.entries) {
            val recent = completed.take(half).flatten().filter { it.type.isFood && it.foodKind == kind }
            val earlier = completed.takeLast(half).flatten().filter { it.type.isFood && it.foodKind == kind }
            if (recent.size < 12 || earlier.size < 12) continue
            val delta = rate(recent) - rate(earlier)
            if (abs(delta) >= .20) {
                val label = if (kind == FoodKind.MEAL) "ארוחות" else "נשנושים"
                add("trend-$kind", abs(delta), minOf(recent.size, earlier.size)*2,
                    if (delta > 0) "עלייה בשיעור $label לא בריאים" else "שיפור בדפוסי $label",
                    "ב־$half הימים האחרונים שהסתיימו: ${pct(rate(recent))}% דיווחים לא בריאים לעומת ${pct(rate(earlier))}% בתחילת התקופה (${recent.size} מול ${earlier.size} דיווחים).",
                    "${pct(abs(delta))} נקודות אחוז", InsightKind.FOOD,
                    if (delta > 0) "כדאי לבדוק מה השתנה בשגרה לאחרונה." else "כדאי לזהות מה עזר לשינוי ולשמר אותו.")
            }
        }
        for (type in listOf(EventType.UNHEALTHY, EventType.AVOIDED)) {
            val reports = selected.filter { it.classifiedType == type && it.reasons.isNotEmpty() }
            if (reports.size < 10) continue
            val counts = reports.flatMap { it.reasons.distinct() }.groupingBy { it }.eachCount()
            val top = counts.maxByOrNull { it.value } ?: continue
            val share = top.value.toDouble()/reports.size
            if (share >= .60 && counts.count { it.value == top.value } == 1)
                add("reason-$type", share-.3, reports.size, if (type == EventType.AVOIDED) "דפוס חוזר בוויתור על פיתוי" else "גורם חוזר בדיווחי אכילה לא בריאה",
                    "${top.key.label}: ${top.value} מתוך ${reports.size} דיווחים שכללו סיבה.", "${pct(share)}%",
                    if (type == EventType.AVOIDED) InsightKind.AVOIDED else InsightKind.FOOD, "כדאי לשים לב למצבים שבהם הסיבה הזו חוזרת.")
        }
        return candidates.sortedByDescending { it.score }.distinctBy { it.group }.take(3).map { it.insight }
    }
}
