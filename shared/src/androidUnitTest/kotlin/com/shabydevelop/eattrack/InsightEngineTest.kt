package com.shabydevelop.eattrack

import org.junit.Test
import org.junit.Assert.*

class InsightEngineTest {
    @Test fun adaptiveShowsFirstDayAndEarlyPattern() {
        val events = (1L..3L).map { EatingEvent(it, 150, EventType.UNHEALTHY, listOf(EatingReason.SWEET_CRAVING), foodKind = FoodKind.SNACK) }
        val result = InsightEngine.adaptive(events, 180, { 200L - it * 100L }) { 21 }
        assertEquals(3, result.size)
        assertTrue(result.any { it.title.contains("ראשוני") })
    }
    @Test fun adaptiveEmptyHistory() {
        assertTrue(InsightEngine.adaptive(emptyList(), 180, { 200L - it * 100L }) { 21 }.isEmpty())
    }
    @Test fun adaptiveIncludesOlderHistory() {
        val events = (1L..10L).flatMap { listOf(EatingEvent(it, -10000, EventType.UNHEALTHY, foodKind = FoodKind.MEAL), EatingEvent(it+10, 150, EventType.HEALTHY, foodKind = FoodKind.MEAL)) }
        assertTrue(InsightEngine.adaptive(events, 180, { 200L - it * 100L }) { 12 }.any { it.title.contains("מצטבר") })
    }
    @Test fun insufficientDataProducesNoInsights() {
        assertTrue(InsightEngine.analyze(emptyList(), 100, 0, 200) { 21 }.isEmpty())
    }
    @Test fun detectsEveningPatternAndReason() {
        val events = (1L..10L).map { EatingEvent(it, 150, EventType.UNHEALTHY, listOf(EatingReason.SWEET_CRAVING), foodKind = FoodKind.SNACK) }
        val result = InsightEngine.analyze(events, 100, 0, 200) { 21 }
        assertEquals(2, result.size)
        assertTrue(result.first().description.contains("100%"))
    }
    @Test fun comparesOnlyPeriodsWithEnoughReports() {
        val events = (1L..10L).flatMap { listOf(EatingEvent(it, 50, EventType.UNHEALTHY, foodKind = FoodKind.MEAL), EatingEvent(it+10, 150, EventType.HEALTHY, foodKind = FoodKind.MEAL)) }
        assertEquals(1, InsightEngine.analyze(events, 100, 0, 200) { 12 }.size)
    }
    @Test fun dailyAerobicShowsEveryReportAndTotal() {
        val events = listOf(60,11,15,57).mapIndexed { i, minutes ->
            EatingEvent(i.toLong(), 110L+i, EventType.AEROBIC, minutes = minutes)
        }
        val result = InsightEngine.forPeriod(events, ReportPeriod.DAILY, 180, { 200L-it*100L }) { 12 }.single()
        assertEquals(listOf(60.0,11.0,15.0,57.0), result.trend!!.values)
        assertFalse(result.trend!!.bars)
        assertNull(result.trend!!.summary)
        assertTrue(result.value!!.startsWith("143 "))
    }
    @Test fun weeklyTotalsExcludePreTrackingDaysAndIncludeInternalMissingDays() {
        val events = listOf(EatingEvent(1, 110, EventType.AEROBIC, minutes = 60), EatingEvent(2, -90, EventType.AEROBIC, minutes = 11))
        val series = InsightEngine.forPeriod(events, ReportPeriod.WEEKLY, 180, { 200L-it*100L }) { 12 }.single().trend!!
        assertEquals(listOf(11.0,null,60.0), series.values)
    }
    @Test fun weeklyFoodTrendPreservesMissingDays() {
        val events = listOf(EatingEvent(1, -90, EventType.HEALTHY, foodKind = FoodKind.MEAL), EatingEvent(2, 110, EventType.HEALTHY, foodKind = FoodKind.MEAL))
        val result = TrendInsightEngine.analyze(events, ReportPeriod.WEEKLY, 180, { 200L-it*100L }) { 12 }
        val series = result.single { it.title == "ארוחות בריאות" }.trend!!
        val absent = result.single { it.title == "ארוחות לא בריאות" }.trend!!
        assertTrue(absent.values.isEmpty())
        assertEquals(InsightStatus.FOUND, absent.insightStatus)
        assertTrue(absent.insight!!.contains("לא דווחו ארוחות לא בריאות"))
        assertEquals(listOf(1.0,null,1.0), series.values)
        assertFalse(series.bars)
    }
    @Test fun unhealthyMealsAppearSeparatelyInTrendOrder() {
        val events = listOf(
            EatingEvent(1, 110, EventType.HEALTHY, foodKind = FoodKind.MEAL),
            EatingEvent(2, 120, EventType.UNHEALTHY, foodKind = FoodKind.MEAL),
            EatingEvent(3, 130, EventType.UNHEALTHY, foodKind = FoodKind.SNACK),
            EatingEvent(4, 140, EventType.AVOIDED)
        )
        val result = TrendInsightEngine.analyze(events, ReportPeriod.DAILY, 180, { 200L-it*100L }) { 12 }
        assertEquals(listOf("ארוחות בריאות", "ארוחות לא בריאות", "נשנושים לא בריאים", EventType.AVOIDED.label), result.map { it.title })
        assertEquals(listOf(1.0), result[1].trend!!.values)
    }
    @Test fun calendarBucketsIncludeEmptyMonths() {
        fun date(month: Int, day: Int): Long = java.util.Calendar.getInstance().apply {
            clear(); set(2026, month, day)
        }.timeInMillis
        val buckets = calendarInsightBuckets(date(0, 15), date(11, 20))
        assertEquals(12, buckets.size)
        assertEquals(date(0,15), buckets.first().start)
        assertEquals(date(1,1), buckets[1].start)
        assertTrue(buckets.last().label.contains("חלקי"))
    }
}
