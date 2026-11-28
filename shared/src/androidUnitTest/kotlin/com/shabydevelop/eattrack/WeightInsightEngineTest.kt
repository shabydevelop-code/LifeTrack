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
        assertEquals(2, result.size)
        assertTrue(result.last().description.contains("500"))
    }
}
