package com.shabydevelop.eattrack

import kotlin.math.abs
import kotlin.math.roundToInt

enum class InsightStatus { INSUFFICIENT, NO_PATTERN, FOUND }

data class TrendSeries(val values: List<Double?>, val labels: List<String>, val unit: String, val metric: String, val maximum: Double? = null, val summary: TrendSummary? = null, val positions: List<Double>? = null, val minimum: Double = 0.0, val weight: Boolean = false, val bars: Boolean = false, val insight: String? = null, val insightStatus: InsightStatus = if (insight == null) InsightStatus.INSUFFICIENT else InsightStatus.FOUND)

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
    private fun describeReports(reports: List<EatingEvent>, metric: Metric, daily: Boolean, span: Int, startOfDays: (Int) -> Long, now: Long, hour: (Long) -> Int): Pair<InsightStatus, String?> {
        if (daily) {
            if (reports.size < 2) return InsightStatus.INSUFFICIENT to null
            val groups = reports.groupBy { hour(it.timestamp) / 6 }
            val peak = groups.maxByOrNull { it.value.size } ?: return InsightStatus.INSUFFICIENT to null
            if (peak.value.size * 3 < reports.size * 2) return InsightStatus.NO_PATTERN to null
            val label = listOf("בלילה", "בבוקר", "בצהריים", "בערב").getOrNull(peak.key) ?: return InsightStatus.INSUFFICIENT to null
            return InsightStatus.FOUND to if (reports.size == 2) "שני הדיווחים היום נרשמו $label. זהו דפוס ראשוני בלבד." else "רוב הדיווחים היום נרשמו $label."
        }
        val completed = span - 1
        val window = completed / 2
        fun earlyComparison(): Pair<InsightStatus, String?> {
            val completedReports = reports.filter { it.timestamp < startOfDays(1) }
            val days = completedReports.groupBy { insightDate(it.timestamp) }.values.toList()
            if (days.size < 2) return InsightStatus.INSUFFICIENT to null
            val first = days.first().sumOf(metric.amount).roundToInt()
            val last = days.last().sumOf(metric.amount).roundToInt()
            val delta = last - first
            val detail = if (delta == 0) "כמות הדיווחים בשני ימי ההשוואה זהה."
                else "נרשמה ${if (delta > 0) "עלייה" else "ירידה"} של ${abs(delta)} ${metric.unit} בין היום המדווח הראשון לאחרון."
            return InsightStatus.FOUND to "$detail זו השוואה ראשונית בין ימים עם דיווחים בלבד."
        }
        if (window < 3) return earlyComparison()
        val end = startOfDays(1)
        val middle = startOfDays(window + 1)
        val start = startOfDays(window * 2 + 1)
        val earlier = reports.filter { it.timestamp >= start && it.timestamp < middle }
        val later = reports.filter { it.timestamp >= middle && it.timestamp < end }
        if (earlier.size < 3 || later.size < 3) return earlyComparison()
        val before = earlier.sumOf(metric.amount)
        val after = later.sumOf(metric.amount)
        if (before <= 0.0) return InsightStatus.INSUFFICIENT to null
        val change = ((after / before - 1) * 100).roundToInt()
        if (abs(change) >= 20) {
            val direction = if (change > 0) "עלייה" else "ירידה"
            return InsightStatus.FOUND to "$direction של ${abs(change)}% בכמות המדווחת ב-$window הימים המלאים האחרונים לעומת $window הימים שקדמו להם."
        }
        val earlierDays = (1..window).count { offset -> earlier.any { it.timestamp >= startOfDays(window + offset + 1) && it.timestamp < startOfDays(window + offset) } }
        val laterDays = (1..window).count { offset -> later.any { it.timestamp >= startOfDays(offset + 1) && it.timestamp < startOfDays(offset) } }
        if (abs(laterDays - earlierDays) >= 2) return InsightStatus.FOUND to "כמות הדיווחים דומה, אך הם נפרסים על ${if (laterDays > earlierDays) "יותר" else "פחות"} ימים בתקופה האחרונה."
        return InsightStatus.FOUND to "הכמות המדווחת נשארה דומה בשתי תקופות ההשוואה."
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
            if (reports.isEmpty()) return@mapNotNull null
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
            val (status, insight) = describeReports(reports, metric, daily, span, startOfDays, now, hour)
            PersonalInsight(metric.label, if (bars) bucket else bucket.replace("כל עמודה", "כל ערך"), value = "${reports.sumOf(metric.amount).roundToInt()} ${metric.unit}", kind = metric.kind,
                trend = TrendSeries(values, labels, metric.unit, metric.label, bars = bars, insight = insight, insightStatus = status))
        }
    }
}
