package com.shabydevelop.eattrack

import org.junit.Test
import org.junit.Assert.*

class InsightEngineTest {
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
}
