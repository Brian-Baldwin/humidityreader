package com.example.humidityreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorAnalyzerTest {

    // 10 columns wide, with a guide height of 100 rows (100..200).
    private val region = ScanRegion(left = 40, top = 100, right = 49, bottom = 200)

    private fun analyzeRows(darkRows: IntRange, dark: Int = BLACK) =
        SensorAnalyzer.analyze(region) { _, y -> if (y in darkRows) dark else WHITE }

    @Test
    fun noDarkArea_isSafeWithoutMarker() {
        val reading = analyzeRows(IntRange.EMPTY)

        assertNull(reading.darkTopRow)
        assertEquals(0.0, reading.relativeHeight, 0.0)
        assertTrue(reading.isSafe)
    }

    @Test
    fun darkArea_isMeasuredRelativeToGuide() {
        val reading = analyzeRows(130..190)

        assertEquals(130, reading.darkTopRow)
        assertEquals(0.6, reading.relativeHeight, 1e-9)
        assertFalse(reading.isSafe)
    }

    @Test
    fun safeLimit_isInclusive() {
        assertTrue(analyzeRows(160..200).isSafe)
        assertFalse(analyzeRows(159..200).isSafe)
    }

    @Test
    fun percent_neverShowsTheLimitForAnUnsafeReading() {
        assertEquals(40, SensorReading(0, 0.4).percent)
        assertEquals(41, SensorReading(0, 0.401).percent)
        assertEquals(0, SensorReading(null, 0.0).percent)
        assertEquals(100, SensorReading(0, 1.0).percent)
    }

    @Test
    fun gapsInDarkArea_areSpanned() {
        val reading = SensorAnalyzer.analyze(region) { _, y ->
            if (y == 120 || y == 180) BLACK else WHITE
        }

        assertEquals(120, reading.darkTopRow)
        assertEquals(0.6, reading.relativeHeight, 1e-9)
    }

    @Test
    fun row_needsMoreThanTenPercentDarkPixels() {
        fun analyzeColumns(darkColumns: IntRange) =
            SensorAnalyzer.analyze(region) { x, _ -> if (x in darkColumns) BLACK else WHITE }

        assertNull(analyzeColumns(40..40).darkTopRow)
        assertEquals(100, analyzeColumns(40..41).darkTopRow)
    }

    @Test
    fun darkness_usesWeightedLuminance() {
        // Luminance: 59 and 61 grey, then pure blue (29) and pure red (76).
        assertEquals(150, analyzeRows(150..160, 0xFF3B3B3B.toInt()).darkTopRow)
        assertNull(analyzeRows(150..160, 0xFF3D3D3D.toInt()).darkTopRow)
        assertEquals(150, analyzeRows(150..160, 0xFF0000FF.toInt()).darkTopRow)
        assertNull(analyzeRows(150..160, 0xFFFF0000.toInt()).darkTopRow)
    }

    @Test
    fun onlyPixelsInsideRegion_areRead() {
        SensorAnalyzer.analyze(region) { x, y ->
            assertTrue("($x, $y)", x in 40..49 && y in 100..200)
            WHITE
        }
    }

    @Test
    fun emptyGuide_doesNotDivideByZero() {
        val reading = SensorAnalyzer.analyze(ScanRegion(0, 5, 9, 5)) { _, _ -> BLACK }

        assertEquals(5, reading.darkTopRow)
        assertEquals(0.0, reading.relativeHeight, 0.0)
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
