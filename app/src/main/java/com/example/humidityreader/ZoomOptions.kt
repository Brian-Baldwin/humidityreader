package com.example.humidityreader

private val ZOOM_STEPS = listOf(0.5f, 1f, 2f)

/** The zoom steps to offer for a camera that supports ratios from [min] to [max]. */
internal fun zoomOptions(min: Float, max: Float) = ZOOM_STEPS.filter { it in min..max }
