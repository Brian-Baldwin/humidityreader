package com.example.humidityreader

import kotlin.math.min

/**
 * Position of the on-screen sensor guide, in view coordinates.
 *
 * The fractions mirror the 170x270 viewport of `drawable/guide_shape.xml`; update both together.
 */
internal class SensorGuide(viewLeft: Int, viewTop: Int, viewWidth: Int, viewHeight: Int) {
    val left = viewLeft + viewWidth * (20f / VIEWPORT_WIDTH)
    val right = viewLeft + viewWidth * (150f / VIEWPORT_WIDTH)
    val top = viewTop + viewHeight * (60f / VIEWPORT_HEIGHT)
    val bottom = viewTop + viewHeight * (210f / VIEWPORT_HEIGHT)

    /** Narrow centre column that is searched for the dark sensor area. */
    val searchLeft = viewLeft + viewWidth * (75f / VIEWPORT_WIDTH)
    val searchRight = viewLeft + viewWidth * (95f / VIEWPORT_WIDTH)

    val centerX = viewLeft + viewWidth * (85f / VIEWPORT_WIDTH)
    val centerY = viewTop + viewHeight * (135f / VIEWPORT_HEIGHT)

    private companion object {
        const val VIEWPORT_WIDTH = 170f
        const val VIEWPORT_HEIGHT = 270f
    }
}

/** Maps between view coordinates and the pixels of an image displayed with FIT_CENTER. */
internal class FitCenterTransform(
    viewWidth: Int,
    viewHeight: Int,
    private val imageWidth: Int,
    private val imageHeight: Int
) {
    private val scale = min(viewWidth.toFloat() / imageWidth, viewHeight.toFloat() / imageHeight)
    private val offsetX = (viewWidth - imageWidth * scale) / 2f
    private val offsetY = (viewHeight - imageHeight * scale) / 2f

    fun toImageX(viewX: Float) = ((viewX - offsetX) / scale).toInt().coerceIn(0, imageWidth - 1)
    fun toImageY(viewY: Float) = ((viewY - offsetY) / scale).toInt().coerceIn(0, imageHeight - 1)
    fun toViewY(imageY: Int) = imageY * scale + offsetY
}

/** Inclusive pixel bounds of the area to search for the dark part of the sensor. */
internal data class ScanRegion(val left: Int, val top: Int, val right: Int, val bottom: Int)

internal fun SensorGuide.toScanRegion(transform: FitCenterTransform) = ScanRegion(
    left = transform.toImageX(searchLeft),
    top = transform.toImageY(top),
    right = transform.toImageX(searchRight),
    bottom = transform.toImageY(bottom)
)

/**
 * @property darkTopRow image row where the dark area starts, or null if none was found
 * @property relativeHeight height of the dark area as a fraction (0..1) of the guide height
 */
internal data class SensorReading(val darkTopRow: Int?, val relativeHeight: Double) {
    val isSafe get() = relativeHeight <= MAX_SAFE_RELATIVE_HEIGHT

    private companion object {
        const val MAX_SAFE_RELATIVE_HEIGHT = 0.4
    }
}

/** Measures the dark area of the sensor. Free of Android types so it can run in local unit tests. */
internal object SensorAnalyzer {
    private const val DARK_LUMINANCE_THRESHOLD = 60.0
    private const val MIN_DARK_ROW_FRACTION = 0.1

    /** @param pixelAt returns the ARGB colour of the pixel at (x, y) */
    fun analyze(region: ScanRegion, pixelAt: (x: Int, y: Int) -> Int): SensorReading {
        val columns = region.left..region.right
        val minDarkPixels = columns.count() * MIN_DARK_ROW_FRACTION
        fun isDarkRow(y: Int) = columns.count { x -> luminance(pixelAt(x, y)) < DARK_LUMINANCE_THRESHOLD } > minDarkPixels

        val rows = region.top..region.bottom
        val firstDarkRow = rows.firstOrNull(::isDarkRow) ?: return SensorReading(null, 0.0)
        val lastDarkRow = rows.reversed().first(::isDarkRow)

        val guideHeight = region.bottom - region.top
        val relativeHeight =
            if (guideHeight > 0) (lastDarkRow - firstDarkRow).toDouble() / guideHeight else 0.0
        return SensorReading(firstDarkRow, relativeHeight)
    }

    private fun luminance(argb: Int): Double {
        val red = (argb shr 16) and 0xFF
        val green = (argb shr 8) and 0xFF
        val blue = argb and 0xFF
        return 0.299 * red + 0.587 * green + 0.114 * blue
    }
}
