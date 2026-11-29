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
        val bands = snacks.groupingBy { hour(it.timestamp) / 4 }.eachCount()
        val peak = bands.maxByOrNull { it.value }
        if (snacks.size >= 5 && peak != null && peak.value * 2 > snacks.size) {
            val from = (peak.key * 4).toString().padStart(2, '0')
            val to = ((peak.key + 1) * 4).toString().padStart(2, '0')
            result.add(PersonalInsight("דפוס נשנושים לפי שעות", "בין $from:00 ל־$to:00 דווחו ${peak.value} מתוך ${snacks.size} נשנושים לא בריאים. מדובר בדיווחים בלבד.", "${100L * peak.value / snacks.size}%", InsightKind.SNACK))
        }
        for (type in listOf(EventType.UNHEALTHY, EventType.AVOIDED)) {
            val reports = selected.filter { it.classifiedType == type && it.reasons.isNotEmpty() }
            val counts = reports.flatMap { it.reasons.distinct() }.groupingBy { it }.eachCount()
            val top = counts.values.maxOrNull() ?: continue
            val leaders = counts.filterValues { it == top }.keys
            if (top >= 2 && leaders.size == 1) result.add(PersonalInsight(if (type == EventType.AVOIDED) "התמודדות עם פיתויים" else "סיבה חוזרת לאכילה לא בריאה", "$top מתוך ${reports.size} דיווחים עם סיבות." + if (reports.size < 5) " תצפית ראשונית." else "", leaders.first().label, if (type == EventType.AVOIDED) InsightKind.AVOIDED else InsightKind.FOOD))
        }
        // Calendar-day boundaries use the same local calendar as the reports.
        val oldest = selected.minOf { it.timestamp }
        var upper = now
        var day = 1
        val daily = mutableListOf<List<EatingEvent>>()
        val ordered = selected.sortedByDescending { it.timestamp }
        var cursor = 0
        while (upper >= oldest && (period.dayLimit == null || day <= period.days)) {
            val lower = startOfDays(day)
            val bucket = mutableListOf<EatingEvent>()
            while (cursor < ordered.size && ordered[cursor].timestamp >= lower) {
                bucket.add(ordered[cursor++])
            }
            daily.add(bucket)
            if (lower <= oldest) break
            upper = lower - 1
            day++
        }
        // Exclude the unfinished current day from consistency and trend comparisons.
        val completed = daily.drop(1)
        if (completed.size >= 3) {
            for (type in listOf(EventType.WATER, EventType.AEROBIC)) {
                val flags = completed.map { bucket -> bucket.any { it.type == type } }
                val count = flags.count { it }
                var run = 0
                var longest = 0
                for (flag in flags) {
                    run = if (flag) run + 1 else 0
                    longest = maxOf(longest, run)
                }
                val label = if (type == EventType.WATER) "שתיית מים" else "פעילות אירובית"
                if (count >= 2) result.add(PersonalInsight("עקביות בדיווחי $label", "דיווחים ב־$count מתוך ${completed.size} ימים שהסתיימו. רצף דיווחים ארוך ביותר: $longest ימים. יום ללא דיווח אינו מעיד על היעדר פעילות."))
                val half = flags.size / 2
                if (half >= 3) {
                    val recent = flags.take(half).count { it }
                    val earlier = flags.takeLast(half).count { it }
                    if (recent != earlier && recent + earlier >= 3) result.add(PersonalInsight("שינוי בתדירות דיווחי $label", "$recent ימי דיווח ב־$half הימים האחרונים שהסתיימו, לעומת $earlier ב־$half הימים הראשונים."))
                }
            }
            // Compare equal-length portions within the selected period.
            val half = completed.size / 2
            if (half >= 2) {
                val recent = completed.take(half).flatten()
                val earlier = completed.takeLast(half).flatten()
                result.addAll(analyze(recent + earlier, startOfDays(half + 1), startOfDays(completed.size + 1), now, hour)
                    .filter { it.title.startsWith("שינוי") }
                    .map { it.copy(description = "השוואת $half ימים בתחילת התקופה ל־$half ימים בסופה (ללא היום הנוכחי). " + it.description.replace("התקופה הקודמת", "תחילת התקופה")) })
            }
            // Seven-day cycle, relative to today; compare only observed reporting days.
            if (completed.size >= 14) {
                val groups = completed.withIndex().groupBy { (it.index + 1) % 7 }
                val rates = groups.mapNotNull { (offset, days) ->
                    val observed = days.map { it.value }.filter { bucket -> bucket.any { it.classifiedType == EventType.UNHEALTHY || it.type == EventType.AVOIDED } }
                    val bad = observed.sumOf { bucket -> bucket.count { it.classifiedType == EventType.UNHEALTHY } }
                    val avoidedCount = observed.sumOf { bucket -> bucket.count { it.type == EventType.AVOIDED } }
                    if (observed.size >= 2 && bad + avoidedCount >= 5) Triple(offset, bad, avoidedCount) else null
                }
                val peakDay = rates.maxByOrNull { it.second.toDouble() / (it.second + it.third) }
                if (peakDay != null && rates.size >= 2 && peakDay.second > peakDay.third && rates.any { it.first != peakDay.first && peakDay.second.toDouble() / (peakDay.second + peakDay.third) - it.second.toDouble() / (it.second + it.third) >= 0.2 }) {
                    val label = if (peakDay.first == 0) "יום השבוע של היום" else "יום השבוע שלפני ${peakDay.first} ימים"
                    result.add(PersonalInsight("דפוס שבועי בהתמודדות עם פיתויים", "$label: ${peakDay.second} דיווחי אכילה לא בריאה מול ${peakDay.third} דיווחי ויתור. אין בכך מדידה של מספר הפיתויים בפועל.", kind = InsightKind.AVOIDED))
                }
            }
        }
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
