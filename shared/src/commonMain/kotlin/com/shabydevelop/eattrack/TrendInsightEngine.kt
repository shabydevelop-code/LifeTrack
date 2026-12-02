package com.shabydevelop.eattrack

import kotlin.math.abs
import kotlin.math.roundToInt

enum class InsightStatus { INSUFFICIENT, NO_PATTERN, FOUND }

data class TrendSeries(val values: List<Double?>, val labels: List<String>, val unit: String, val metric: String, val maximum: Double? = null, val summary: TrendSummary? = null, val positions: List<Double>? = null, val minimum: Double = 0.0, val weight: Boolean = false, val bars: Boolean = false, val insight: String? = null, val insightStatus: InsightStatus = if (insight == null) InsightStatus.INSUFFICIENT else InsightStatus.FOUND, val startLabel: String? = null, val endLabel: String? = null)

enum class TrendDirection { STABLE, UP, DOWN, VARIABLE, INSUFFICIENT }

internal fun classifyTrend(points: List<Pair<Double, Double>>, threshold: Double): Pair<TrendDirection, Double> {
    if (points.size < 3) return TrendDirection.INSUFFICIENT to 0.0
    val first = points.first().second
    val last = points.last().second
    val range = points.maxOf { it.second } - points.minOf { it.second }
    val xMean = points.map { it.first }.average()
    val yMean = points.map { it.second }.average()
    val denominator = points.sumOf { (it.first-xMean)*(it.first-xMean) }
    if (denominator == 0.0) return TrendDirection.INSUFFICIENT to 0.0
    val slope = points.sumOf { (it.first-xMean)*(it.second-yMean) } / denominator
    val fittedChange = slope * (points.last().first-points.first().first)
    val steps = points.zipWithNext { a,b -> b.second-a.second }
    val agreement = steps.count { if (slope > 0) it >= 0 else it <= 0 }.toDouble()/steps.size
    val state = when {
        range <= threshold -> TrendDirection.STABLE
        abs(fittedChange) >= threshold && agreement >= .67 && abs(last-first) >= threshold && (last-first)*slope > 0 -> if (slope > 0) TrendDirection.UP else TrendDirection.DOWN
        else -> TrendDirection.VARIABLE
    }
    return state to agreement
}
data class TrendSummary(val direction: TrendDirection, val first: Double, val last: Double, val days: Int, val daily: Boolean, val observed: Int, val segments: Int, val agreement: Double, val broaderCoverage: Boolean, val elapsedDays: Double? = null)

internal data class InsightBucket(val start: Long, val label: String)
internal expect fun insightDate(timestamp: Long, withTime: Boolean = false): String
internal expect fun calendarInsightBuckets(start: Long, now: Long): List<InsightBucket>

internal object TrendInsightEngine {
    private data class Metric(val label: String, val unit: String, val kind: InsightKind, val matches: (EatingEvent) -> Boolean, val amount: (EatingEvent) -> Double = { 1.0 })
    private fun describeFood(context: List<EatingEvent>, allFood: List<EatingEvent>, snack: Boolean, daily: Boolean, startOfDays: (Int) -> Long, hour: (Long) -> Int): Pair<InsightStatus, String?> {
        val subject = if (snack) "נשנושים" else "ארוחות"
        val adverse = if (snack) "נשנושים לא בריאים" else "ארוחות לא בריאות"
        val bad = context.count { it.classifiedType == EventType.UNHEALTHY }
        val good = context.size - bad
        val parts = mutableListOf<String>()
        val days = allFood.filter { it.timestamp < startOfDays(1) }.groupBy { insightDate(it.timestamp) }.values.toList()
        var qualityChanged = false
        if (!daily && days.size >= 2) {
            val split = days.size / 2
            val before = days.take(split)
            val after = days.drop(split)
            fun rate(groups: List<List<EatingEvent>>, matches: (EatingEvent) -> Boolean) =
                groups.map { day -> day.count(matches) }.average()
            fun change(a: Double, b: Double): Int = when {
                b > a && b - a >= 0.5 && (a == 0.0 || b >= a * 1.2) -> 1
                a > b && a - b >= 0.5 && b <= a * 0.8 -> -1
                else -> 0
            }
            val matches: (EatingEvent) -> Boolean = { it.foodKind == if (snack) FoodKind.SNACK else FoodKind.MEAL }
            val a = rate(before, matches)
            val b = rate(after, matches)
            val frequency = change(a, b)
            val healthy = change(rate(before) { matches(it) && it.classifiedType == EventType.HEALTHY }, rate(after) { matches(it) && it.classifiedType == EventType.HEALTHY })
            val unhealthy = change(rate(before) { matches(it) && it.classifiedType == EventType.UNHEALTHY }, rate(after) { matches(it) && it.classifiedType == EventType.UNHEALTHY })
            if (frequency != 0) parts += "מסתמנת ${if (frequency > 0) "עלייה" else "ירידה"} בתדירות הדיווחים על $subject בימי האכילה המתועדים."
            if (snack && healthy > 0) parts += "נרשמה עלייה בתדירות הנשנושים הבריאים; סיווג בריא אינו מעיד בהכרח על תדירות אכילה רצויה."
            if (healthy > 0 && unhealthy < 0) parts += "מסתמן מעבר לבחירות בריאות יותר${if (frequency >= 0) ", ללא ירידה ברורה בתדירות האכילה מסוג זה" else ""}."
            if (a > 0 && b > 0) {
                val shareBefore = rate(before) { matches(it) && it.classifiedType == EventType.UNHEALTHY } / a
                val shareAfter = rate(after) { matches(it) && it.classifiedType == EventType.UNHEALTHY } / b
                if (abs(shareAfter - shareBefore) >= 0.10) {
                    qualityChanged = true
                    parts += "מסתמנת ${if (shareAfter < shareBefore) "ירידה" else "עלייה"} בשיעור האכילה הלא בריאה מתוך כלל הדיווחים על $subject."
                }
            }
            if (snack) {
                val mealChange = change(rate(before) { it.foodKind == FoodKind.MEAL }, rate(after) { it.foodKind == FoodKind.MEAL })
                if (frequency > 0 && mealChange < 0) parts += "נרשמו יותר נשנושים ופחות ארוחות; מסתמן שינוי בדפוס האכילה."
                else if (frequency > 0 && mealChange > 0) parts += "נרשמה עלייה בתדירות הארוחות והנשנושים במקביל."
            }
        }
        if (bad == 0) parts += "לא דווחו $adverse בתקופה שנבחרה. כל הדיווחים מסוג זה סווגו כבריאים."
        else if (good == 0) parts += "כל הדיווחים על $subject בתקופה סווגו כלא בריאים."
        else if (!qualityChanged) parts += "${(100.0 * good / context.size).roundToInt()}% מהדיווחים על $subject סווגו כבריאים."
        val peak = context.groupBy { hour(it.timestamp) / 6 }.maxByOrNull { it.value.size }
        if (peak != null && peak.value.size >= 2 && peak.value.size * 3 >= context.size * 2) {
            val label = listOf("בלילה", "בבוקר", "בצהריים", "בערב").getOrNull(peak.key)
            if (label != null) parts += "מרבית הדיווחים על $subject היו $label."
        }
        return InsightStatus.FOUND to parts.joinToString(" ")
    }

    private fun describeReports(reports: List<EatingEvent>, metric: Metric, daily: Boolean, startOfDays: (Int) -> Long, hour: (Long) -> Int, periodStart: Long): Pair<InsightStatus, String?> {
        val days = reports.groupBy { insightDate(it.timestamp) }.values.toList()
        val aerobic = metric.unit == "דק׳"
        val avoided = metric.kind == InsightKind.AVOIDED
        val subject = if (aerobic) "הפעילות האירובית" else "שתיית המים"
        val parts = mutableListOf<String>()
        val dayMillis = 86400000.0
        val gaps = days.zipWithNext { first, second -> (second.first().timestamp - first.last().timestamp) / dayMillis }
        val leadingGap = (reports.first().timestamp - periodStart) / dayMillis
        val trailingGap = (startOfDays(1) - reports.last().timestamp).coerceAtLeast(0L) / dayMillis
        val edgeGap = !daily && (leadingGap >= 3 || trailingGap >= 3)
        val irregular = !daily && (edgeGap || gaps.any { it >= 3 })
        if (avoided) {
            parts += if (irregular) "תיעוד הוויתורים אינו רציף לאורך התקופה שנבחרה." else if (days.size >= 2) "הוויתור על פיתויים תועד בימים שונים, סימן ראשוני להתמדה." else "תועד ויתור על פיתוי; עדיין לא ניתן לזהות התמדה לאורך ימים."
            val peak = reports.groupBy { hour(it.timestamp) / 6 }.maxByOrNull { it.value.size }
            if (peak != null && peak.value.size >= 2 && peak.value.size * 3 >= reports.size * 2) {
                val label = listOf("בלילה", "בבוקר", "בצהריים", "בערב").getOrNull(peak.key)
                if (label != null) parts += "מרבית הוויתורים שתועדו היו $label."
            }
        } else {
            val completed = reports.filter { it.timestamp < startOfDays(1) }.groupBy { insightDate(it.timestamp) }.values.toList()
            if (days.size == 1) {
                parts += if (daily) "תועדה $subject היום; לא ניתן להעריך עקביות לאורך ימים." else "תועדה $subject ביום אחד בלבד בתקופה; עדיין לא ניתן לזהות שגרה."
            } else {
                if (gaps.any { it >= 7 }) parts += "תועדה חזרה לאחר מרווח של שבוע לפחות ללא דיווחים."
                else if (irregular) parts += "התיעוד של $subject אינו רציף לאורך התקופה."
                else parts += "תועדה $subject בימים סמוכים, סימן ראשוני לעקביות."
            }
            if (edgeGap && gaps.any { it >= 7 }) parts += "גם בתחילת התקופה או בסופה קיימים מרווחים ללא דיווחים."
            if (completed.size >= 2) {
                val split = completed.size / 2
                val before = completed.take(split).map { it.sumOf(metric.amount) }.average()
                val after = completed.drop(split).map { it.sumOf(metric.amount) }.average()
                val quantity = if (aerobic) "משך הפעילות" else "כמות השתייה"
                if (before > 0 && abs(after / before - 1) >= 0.20) parts += "מסתמנת ${if (after > before) "עלייה" else "ירידה"} בממוצע $quantity בימים המתועדים."
                else parts += "$quantity דומה יחסית בימים המתועדים."
                val totals = completed.map { it.sumOf(metric.amount) }
                if (totals.minOrNull()!! < totals.maxOrNull()!! * 0.5) parts += "ניכרים הבדלים בכמות בין הימים."
            }
            if (aerobic && reports.mapNotNull { it.activity }.distinct().size > 1) parts += "הפעילות משלבת מספר סוגי פעילות."
        }
        return InsightStatus.FOUND to parts.joinToString(" ")
    }
    fun analyze(events: List<EatingEvent>, period: ReportPeriod, now: Long, startOfDays: (Int) -> Long, hour: (Long) -> Int): List<PersonalInsight> {
        val selected = events.filter { it.timestamp in (period.dayLimit?.let(startOfDays) ?: Long.MIN_VALUE)..now }.sortedBy { it.timestamp }
        if (selected.isEmpty()) return emptyList()
        val metrics = listOf(
            Metric("ארוחות בריאות", "דיווחים", InsightKind.FOOD, { it.type.isFood && it.foodKind == FoodKind.MEAL && it.classifiedType == EventType.HEALTHY }),
            Metric("ארוחות לא בריאות", "דיווחים", InsightKind.FOOD, { it.type.isFood && it.foodKind == FoodKind.MEAL && it.classifiedType == EventType.UNHEALTHY }),
            Metric("נשנושים בריאים", "דיווחים", InsightKind.SNACK, { it.type.isFood && it.foodKind == FoodKind.SNACK && it.classifiedType == EventType.HEALTHY }),
            Metric("נשנושים לא בריאים", "דיווחים", InsightKind.SNACK, { it.type.isFood && it.foodKind == FoodKind.SNACK && it.classifiedType == EventType.UNHEALTHY }),
            Metric(EventType.AVOIDED.label, "דיווחים", InsightKind.AVOIDED, { it.type == EventType.AVOIDED }),
            Metric(EventType.WATER.label, "מ״ל", InsightKind.GENERAL, { it.type == EventType.WATER }, { it.milliliters.toDouble() }),
            Metric(EventType.AEROBIC.label, "דק׳", InsightKind.GENERAL, { it.type == EventType.AEROBIC }, { it.minutes.toDouble() })
        )
        val daily = period == ReportPeriod.DAILY
        val observedSpan = run {
            val oldest = selected.first().timestamp
            var low = 1
            var high = 1
            while (startOfDays(high) > oldest) high *= 2
            while (low < high) {
                val mid = low + (high-low)/2
                if (startOfDays(mid) <= oldest) high = mid else low = mid+1
            }
            low
        }
        val span = minOf(period.dayLimit ?: observedSpan, observedSpan)
        val width = if (span <= 31) 1 else 7
        val count = (span+width-1)/width
        val calendar = if (span > 90) calendarInsightBuckets(startOfDays(span), now) else emptyList()
        val boundaries = if (calendar.isNotEmpty()) calendar.map { it.start } else List(count) { startOfDays(span-it*width) }
        return metrics.mapNotNull { metric ->
            val reports = selected.filter(metric.matches)
            val food = metric.kind == InsightKind.FOOD || metric.kind == InsightKind.SNACK
            val snack = metric.kind == InsightKind.SNACK
            val context = if (food) selected.filter { it.type.isFood && it.foodKind == (if (snack) FoodKind.SNACK else FoodKind.MEAL) } else emptyList()
            val unhealthy = metric.label.contains("לא בריא")
            if (reports.isEmpty()) {
                if (!food || !unhealthy || context.isEmpty()) return@mapNotNull null
                val (status, insight) = describeFood(context, selected.filter { it.type.isFood }, snack, daily, startOfDays, hour)
                return@mapNotNull PersonalInsight(metric.label, "", value = "0 דיווחים", kind = metric.kind,
                    trend = TrendSeries(emptyList(), emptyList(), metric.unit, metric.label, insight = insight, insightStatus = status))
            }
            val values = if (daily) reports.map(metric.amount) else {
                val totals = MutableList<Double?>(boundaries.size) { null }
                for (event in reports) {
                    val found = boundaries.binarySearch(event.timestamp)
                    val index = if (found >= 0) found else -found-2
                    if (index in totals.indices) totals[index] = (totals[index] ?: 0.0) + metric.amount(event)
                }
                totals
            }
            val labels = values.indices.map { i ->
                if (daily) insightDate(reports[i].timestamp, true)
                else {
                    val first = insightDate(boundaries[i])
                    val last = insightDate(boundaries.getOrNull(i+1)?.minus(1) ?: now)
                    if (first == last) first else "$first – $last"
                }
            }
            val bars = false
            val bucket = when {
                daily -> "כל עמודה: דיווח"
                calendar.isNotEmpty() -> "כל עמודה: חודש (החודש הנוכחי חלקי)"
                width == 1 -> "כל עמודה: יום"
                else -> "כל עמודה: עד $width ימים"
            }
            val (status, insight) = if (food) describeFood(context, selected.filter { it.type.isFood }, snack, daily, startOfDays, hour) else describeReports(reports, metric, daily, startOfDays, hour, startOfDays(period.dayLimit ?: observedSpan))
            PersonalInsight(metric.label, if (bars) bucket else bucket.replace("כל עמודה", "כל ערך"), value = "${reports.sumOf(metric.amount).roundToInt()} ${metric.unit}", kind = metric.kind,
                trend = TrendSeries(values, labels, metric.unit, metric.label, bars = bars, insight = insight, insightStatus = status,
                    startLabel = insightDate(if (daily) reports.first().timestamp else startOfDays(span), daily),
                    endLabel = insightDate(if (daily) reports.last().timestamp else now, daily)))
        }
    }
}
