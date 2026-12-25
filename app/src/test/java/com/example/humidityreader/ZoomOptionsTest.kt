package com.example.humidityreader

import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomOptionsTest {

    @Test
    fun wideCamera_offersAllSteps() = assertEquals(listOf(0.5f, 1f, 2f), zoomOptions(0.5f, 10f))

    @Test
    fun cameraWithoutWideLens_leavesOutHalf() = assertEquals(listOf(1f, 2f), zoomOptions(1f, 8f))

    @Test
    fun cameraWithoutZoom_offersOnlyOne() = assertEquals(listOf(1f), zoomOptions(1f, 1f))
}
