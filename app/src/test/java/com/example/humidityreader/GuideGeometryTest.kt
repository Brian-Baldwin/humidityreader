package com.example.humidityreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideGeometryTest {

    @Test
    fun guide_scalesDrawingToView() {
        // Twice the size of the 170x270 sensor drawing.
        val guide = SensorGuide(viewLeft = 100f, viewTop = 200f, viewWidth = 340f, viewHeight = 540f)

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
    fun outline_spansGuideAndSurroundsSearchColumn() {
        val guide = SensorGuide.centeredIn(900, 1600)

        assertEquals(guide.left, guide.outline.minOf { it.first }, DELTA)
        assertEquals(guide.right, guide.outline.maxOf { it.first }, DELTA)
        assertEquals(guide.top, guide.outline.minOf { it.second }, DELTA)
        assertEquals(guide.bottom, guide.outline.maxOf { it.second }, DELTA)
        assertTrue(guide.outline.none { it.first in guide.searchLeft..guide.searchRight })
    }

    @Test
    fun centeredGuide_isInTheMiddle() {
        val guide = SensorGuide.centeredIn(900, 1600)

        assertEquals(450f, guide.centerX, DELTA)
        assertEquals(800f, guide.centerY, DELTA)
    }

    @Test
    fun guide_coversSameAreaInViewfinderAndPhoto() {
        val viewfinder = SensorGuide.centeredIn(1080, 1920)
        val photo = scanRegionFor(562, 1000)

        assertEquals(viewfinder.top / 1920, photo.top / 1000f, 0.002f)
        assertEquals(viewfinder.bottom / 1920, photo.bottom / 1000f, 0.002f)
        assertEquals(viewfinder.searchLeft / 1080, photo.left / 562f, 0.002f)
        assertEquals(viewfinder.searchRight / 1080, photo.right / 562f, 0.002f)
    }

    @Test
    fun onlyPhotosShapedLikeTheViewfinder_areAccepted() {
        assertTrue(hasViewfinderShape(1080, 1920))
        assertTrue(hasViewfinderShape(562, 1000))
        assertFalse(hasViewfinderShape(750, 1000))
        assertFalse(hasViewfinderShape(1920, 1080))
    }

    @Test
    fun scanRegion_staysInsideWidePhoto() {
        // The guide is taller than this photo.
        val region = scanRegionFor(1000, 300)

        assertEquals(0, region.top)
        assertEquals(299, region.bottom)
    }

    @Test
    fun imageRow_accountsForScaleAndLetterbox() {
        assertEquals(500f, imageRowToViewY(250, 1000, 1000, 500, 500), DELTA)
        // Displayed at 2x as 1000x1000, with 500px bars above and below.
        assertEquals(1000f, imageRowToViewY(250, 1000, 2000, 500, 500), DELTA)
        // Limited by height, so there are bars at the sides only.
        assertEquals(500f, imageRowToViewY(250, 2000, 1000, 500, 500), DELTA)
    }

    private companion object {
        const val DELTA = 0.01f
    }
}
