package com.shabydevelop.eattrack

enum class InsightKind { GENERAL, FOOD, SNACK, AVOIDED, WEIGHT }

data class PersonalInsight(val title: String, val description: String, val value: String? = null, val kind: InsightKind = InsightKind.GENERAL)

object InsightEngine {
    fun forPeriod(events: List<EatingEvent>, period: ReportPeriod, now: Long, startOfDays: (Int) -> Long, hour: (Long) -> Int): List<PersonalInsight> {
        val start = period.dayLimit?.let(startOfDays) ?: Long.MIN_VALUE
        val selected = events.filter { it.timestamp in start..now }
        if (selected.isEmpty()) return emptyList()
        val result = mutableListOf<PersonalInsight>()
        val food = selected.filter { it.type.isFood }
        val parts = mutableListOf<String>()
        if (food.isNotEmpty()) parts.add("${food.count { it.classifiedType == EventType.HEALTHY }} מתוך ${food.size} דיווחי אכילה בריאה")
        val activity = selected.filter { it.type == EventType.AEROBIC }
        val water = selected.filter { it.type == EventType.WATER }
        if (activity.isNotEmpty()) parts.add("${activity.sumOf { it.minutes }} דקות פעילות")
        if (water.isNotEmpty()) parts.add("${water.sumOf { it.milliliters }} מ״ל מים")
        val avoided = selected.count { it.type == EventType.AVOIDED }
        if (avoided > 0) parts.add("$avoided דיווחי ויתור על פיתוי")
        if (parts.isNotEmpty()) result.add(0, PersonalInsight("הדיווחים בתקופה שנבחרה", parts.joinToString("\n")))
        val snacks = selected.filter { it.foodKind == FoodKind.SNACK && it.classifiedType == EventType.UNHEALTHY }
        val evening = snacks.count { hour(it.timestamp) in 20..23 }
        if (snacks.size >= 3 && evening * 2 > snacks.size) result.add(PersonalInsight(if (snacks.size < 10) "דפוס ראשוני בשעות הערב" else "נשנושים בשעות הערב", "נשנושים לא בריאים דווחו בין 20:00 לחצות.", "$evening מתוך ${snacks.size}", InsightKind.SNACK))
        for (type in listOf(EventType.UNHEALTHY, EventType.AVOIDED)) {
            val reports = selected.filter { it.classifiedType == type && it.reasons.isNotEmpty() }
            val counts = reports.flatMap { it.reasons.distinct() }.groupingBy { it }.eachCount()
            val top = counts.values.maxOrNull() ?: continue
            val leaders = counts.filterValues { it == top }.keys
            if (top >= 2 && leaders.size == 1) result.add(PersonalInsight(if (type == EventType.AVOIDED) "התמודדות עם פיתויים" else "סיבה חוזרת לאכילה לא בריאה", "$top מתוך ${reports.size} דיווחים עם סיבות." + if (reports.size < 5) " תצפית ראשונית." else "", leaders.first().label, if (type == EventType.AVOIDED) InsightKind.AVOIDED else InsightKind.FOOD))
        }
        // Comparisons stay inside the selected period.
        result.addAll(adaptive(selected, now, startOfDays, hour).filter { it.title.startsWith("שינוי") || it.title.startsWith("מבט מצטבר") || it.title == "השוואה ראשונית לאתמול" })
        return result
    }

    fun adaptive(events: List<EatingEvent>, now: Long, startOfDays: (Int) -> Long, hour: (Long) -> Int): List<PersonalInsight> {
        val valid = events.filter { it.timestamp <= now }
        if (valid.isEmpty()) return emptyList()
        val oldest = valid.minOf { it.timestamp }
        val days = (1..60).firstOrNull { oldest >= startOfDays(it) } ?: 60
        val result = mutableListOf<PersonalInsight>()
        val today = valid.filter { it.timestamp >= startOfDays(1) }
        if (today.isNotEmpty()) {
            val food = today.filter { it.type.isFood }
            val activity = today.filter { it.type == EventType.AEROBIC }
            val water = today.filter { it.type == EventType.WATER }
            val parts = mutableListOf<String>()
            if (food.isNotEmpty()) parts.add("${food.count { it.classifiedType == EventType.HEALTHY }} מתוך ${food.size} דיווחי אכילה בריאה")
            if (activity.isNotEmpty()) parts.add("${activity.sumOf { it.minutes }} דקות פעילות")
            if (water.isNotEmpty()) parts.add("${water.sumOf { it.milliliters }} מ״ל מים")
            val avoided = today.count { it.type == EventType.AVOIDED }
            if (avoided > 0) parts.add("$avoided דיווחי ויתור על פיתוי")
            if (parts.isNotEmpty()) result.add(PersonalInsight("הדיווחים היום עד כה", parts.joinToString("\n")))
        }
        val yesterday = valid.filter { it.timestamp >= startOfDays(2) && it.timestamp < startOfDays(1) }
        val cutoff = startOfDays(2) + (now - startOfDays(1))
        val comparable = yesterday.filter { it.timestamp <= cutoff }
        if (today.isNotEmpty() && comparable.isNotEmpty()) {
            val a = comparable.filter { it.type.isFood }
            val b = today.filter { it.type.isFood }
            if (a.isNotEmpty() && b.isNotEmpty()) result.add(PersonalInsight("השוואה ראשונית לאתמול", "עד שעה מקבילה: היום ${b.count { it.classifiedType == EventType.HEALTHY }} מתוך ${b.size} דיווחי אכילה בריאה, לעומת ${a.count { it.classifiedType == EventType.HEALTHY }} מתוך ${a.size} אתמול."))
        }
        val window = when { days >= 60 -> 30; days >= 14 -> 7; days >= 6 -> 3; else -> 0 }
        if (window > 0) result.addAll(analyze(valid, startOfDays(window), startOfDays(window * 2), now, hour).filter { it.title.startsWith("שינוי") }.map { it.copy(description = "השוואת $window ימים ל־$window הימים הקודמים (היום טרם הסתיים): " + it.description) })
        if (oldest < startOfDays(60)) {
            for (kind in FoodKind.entries) {
                val all = valid.filter { it.foodKind == kind && it.type.isFood }
                val initial = all.filter { it.timestamp < startOfDays(30) }
                val latest = all.filter { it.timestamp >= startOfDays(30) }
                if (initial.size >= 10 && latest.size >= 10) {
                    val a = (100L * initial.count { it.classifiedType == EventType.HEALTHY } / initial.size).toInt()
                    val b = (100L * latest.count { it.classifiedType == EventType.HEALTHY } / latest.size).toInt()
                    val label = if (kind == FoodKind.MEAL) "ארוחות" else "נשנושים"
                    result.add(PersonalInsight("מבט מצטבר — $label", "דיווחים בריאים ב־30 הימים האחרונים לעומת ההיסטוריה הקודמת (${latest.size} לעומת ${initial.size} דיווחים).", "$b% לעומת $a%", InsightKind.FOOD))
                }
            }
        }
        val recent = valid.filter { it.timestamp >= startOfDays(minOf(days, 30)) }
        val snacks = recent.filter { it.foodKind == FoodKind.SNACK && it.classifiedType == EventType.UNHEALTHY }
        val evening = snacks.count { hour(it.timestamp) in 20..23 }
        if (snacks.size >= 3 && evening * 2 > snacks.size) result.add(PersonalInsight(if (snacks.size < 10) "דפוס ראשוני בשעות הערב" else "נשנושים בשעות הערב", "נשנושים לא בריאים דווחו בין 20:00 לחצות.", "$evening מתוך ${snacks.size}", InsightKind.SNACK))
        for (type in listOf(EventType.UNHEALTHY, EventType.AVOIDED)) {
            val reports = recent.filter { it.classifiedType == type && it.reasons.isNotEmpty() }
            val counts = reports.flatMap { it.reasons.distinct() }.groupingBy { it }.eachCount()
            val top = counts.values.maxOrNull() ?: continue
            val leaders = counts.filterValues { it == top }.keys
            if (top >= 2 && leaders.size == 1) result.add(PersonalInsight(if (type == EventType.AVOIDED) "התמודדות עם פיתויים" else "סיבה חוזרת לאכילה לא בריאה", "$top מתוך ${reports.size} דיווחים עם סיבות." + if (reports.size < 5) " תצפית ראשונית." else "", leaders.first().label, if (type == EventType.AVOIDED) InsightKind.AVOIDED else InsightKind.FOOD))
        }
        return result
    }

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
                    result.add(PersonalInsight("שינוי בדפוסי $label", "שיעור הדיווחים הבריאים לעומת התקופה הקודמת (מתוך ${recent.size} לעומת ${earlier.size} דיווחים).", "$b% לעומת $a%", InsightKind.FOOD))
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
