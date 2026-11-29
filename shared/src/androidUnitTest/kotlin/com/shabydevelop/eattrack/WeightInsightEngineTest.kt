package com.shabydevelop.eattrack

import org.junit.Test
import org.junit.Assert.*

class WeightInsightEngineTest {
    @Test fun emptyAndSingleDay() {
        assertTrue(WeightInsightEngine.analyze(emptyList(), { it.toString() }, { it.toString() }).isEmpty())
        val entries = listOf(WeightEntry(1, 1, 70000), WeightEntry(2, 2, 71000))
        assertEquals(1, WeightInsightEngine.analyze(entries, { "day" }, { it.toString() }).size)
    }
    @Test fun comparesLatestMeasurementPerDay() {
        val entries = listOf(WeightEntry(1, 1, 70000), WeightEntry(2, 2, 71000), WeightEntry(3, 3, 70500))
        val result = WeightInsightEngine.analyze(entries, { if (it < 3) "a" else "b" }, { it.toString() })
        assertEquals(1, result.size)
        val trend = requireNotNull(result.single().trend)
        val summary = requireNotNull(trend.summary)
        assertEquals(71.0, summary.first, 0.0001)
        assertEquals(70.5, summary.last, 0.0001)
        assertEquals(-0.5, summary.last - summary.first, 0.0001)
        assertEquals(2, summary.observed)
        assertEquals(TrendDirection.INSUFFICIENT, summary.direction)
    }
    @Test fun classifiesTrendAcrossUnevenMeasurementIntervals() {
        val day = 86400000L
        val entries = listOf(WeightEntry(1, day, 73000), WeightEntry(2, 3*day, 72000), WeightEntry(3, 10*day, 70000))
        val trend = requireNotNull(WeightInsightEngine.analyze(entries, { (it/day).toString() }, { it.toString() }).single().trend)
        assertEquals(listOf(0.0, 2.0, 9.0), trend.positions)
        assertEquals(TrendDirection.DOWN, trend.summary?.direction)
        assertEquals(9.0, requireNotNull(trend.summary?.elapsedDays), 0.0001)
    }
}
