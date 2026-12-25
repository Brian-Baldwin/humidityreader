package com.example.humidityreader

import org.junit.Assert.assertEquals
import org.junit.Test

class GuideGeometryTest {

    // Twice the size of the 170x270 guide viewport.
    private val guide = SensorGuide(viewLeft = 100, viewTop = 200, viewWidth = 340, viewHeight = 540)

    @Test
    fun guide_scalesViewportToView() {
        assertEquals(140f, guide.left, DELTA)
        assertEquals(400f, guide.right, DELTA)
        assertEquals(320f, guide.top, DELTA)
        assertEquals(620f, guide.bottom, DELTA)
        assertEquals(250f, guide.searchLeft, DELTA)
        assertEquals(290f, guide.searchRight, DELTA)
        assertEquals(270f, guide.centerX, DELTA)
        assertEquals(470f, guide.centerY, DELTA)
    }

    @Test
    fun transform_accountsForVerticalLetterbox() {
        // Displayed at 2x as 1000x1000, with 500px bars above and below.
        val transform = FitCenterTransform(1000, 2000, 500, 500)

        assertEquals(250, transform.toImageX(500f))
        assertEquals(0, transform.toImageY(500f))
        assertEquals(250, transform.toImageY(1000f))
        assertEquals(1000f, transform.toViewY(250), DELTA)
    }

    @Test
    fun transform_accountsForHorizontalLetterbox() {
        val transform = FitCenterTransform(2000, 1000, 500, 500)

        assertEquals(0, transform.toImageX(500f))
        assertEquals(250, transform.toImageX(1000f))
        assertEquals(250, transform.toImageY(500f))
    }

    @Test
    fun transform_clampsToImage() {
        val transform = FitCenterTransform(1000, 2000, 500, 500)

        assertEquals(0, transform.toImageY(0f))
        assertEquals(499, transform.toImageY(2000f))
        assertEquals(0, transform.toImageX(-10f))
        assertEquals(499, transform.toImageX(5000f))
    }

    @Test
    fun scanRegion_coversSearchColumnOverGuideHeight() {
        val transform = FitCenterTransform(1000, 2000, 500, 1000)

        assertEquals(ScanRegion(left = 125, top = 160, right = 145, bottom = 310), guide.toScanRegion(transform))
    }

    private companion object {
        const val DELTA = 0.01f
    }
}
