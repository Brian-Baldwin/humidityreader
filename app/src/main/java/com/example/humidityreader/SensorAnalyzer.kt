package com.example.humidityreader

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

/**
 * Position of the on-screen sensor guide, in view coordinates.
 *
 * The fractions are positions in a [VIEWPORT_WIDTH] x [VIEWPORT_HEIGHT] drawing of the sensor.
 */
internal class SensorGuide(
    private val viewLeft: Float,
    private val viewTop: Float,
    private val viewWidth: Float,
    private val viewHeight: Float
) {
    val left = x(20f)
    val right = x(150f)
    val top = y(60f)
    val bottom = y(210f)

    /** Narrow centre column that is searched for the dark sensor area. */
    val searchLeft = x(75f)
    val searchRight = x(95f)

    val centerX = x(85f)
    val centerY = y(135f)

    /** Corners of the sensor shape: a narrow body with a wider flange at each end. */
    val outline = listOf(
        20f to 60f, 150f to 60f, 150f to 75f, 125f to 75f, 125f to 195f, 150f to 195f,
        150f to 210f, 20f to 210f, 20f to 195f, 45f to 195f, 45f to 75f, 20f to 75f
    ).map { (vx, vy) -> x(vx) to y(vy) }

    private fun x(viewportX: Float) = viewLeft + viewWidth * (viewportX / VIEWPORT_WIDTH)
    private fun y(viewportY: Float) = viewTop + viewHeight * (viewportY / VIEWPORT_HEIGHT)

    companion object {
        private const val VIEWPORT_WIDTH = 170f
        private const val VIEWPORT_HEIGHT = 270f
        private const val WIDTH_FRACTION = 0.533f

        /** The guide as shown in the middle of a viewfinder or photo of the given size. */
        fun centeredIn(width: Int, height: Int): SensorGuide {
            val guideWidth = width * WIDTH_FRACTION
            val guideHeight = guideWidth * VIEWPORT_HEIGHT / VIEWPORT_WIDTH
            return SensorGuide(
                (width - guideWidth) / 2f, (height - guideHeight) / 2f, guideWidth, guideHeight
            )
        }
    }
}

/** View y coordinate of an image row, for an image displayed with FIT_CENTER. */
internal fun imageRowToViewY(
    row: Int, viewWidth: Int, viewHeight: Int, imageWidth: Int, imageHeight: Int
): Float {
    val scale = min(viewWidth.toFloat() / imageWidth, viewHeight.toFloat() / imageHeight)
    return row * scale + (viewHeight - imageHeight * scale) / 2f
}

/** Inclusive pixel bounds of the area to search for the dark part of the sensor. */
internal data class ScanRegion(val left: Int, val top: Int, val right: Int, val bottom: Int)

/**
 * Whether an image has the 9:16 shape of the viewfinder. If not, the guide would cover a different
 * area of the image than it did on screen, and the reading would be wrong.
 */
internal fun hasViewfinderShape(width: Int, height: Int) =
    abs(width.toFloat() / height - VIEWFINDER_ASPECT_RATIO) <= ASPECT_RATIO_TOLERANCE

private const val VIEWFINDER_ASPECT_RATIO = 9f / 16f
private const val ASPECT_RATIO_TOLERANCE = 0.02f

/** The area to search in a photo of the given size, framed with the on-screen guide. */
internal fun scanRegionFor(imageWidth: Int, imageHeight: Int): ScanRegion {
    val guide = SensorGuide.centeredIn(imageWidth, imageHeight)
    return ScanRegion(
        left = guide.searchLeft.toInt().coerceIn(0, imageWidth - 1),
        top = guide.top.toInt().coerceIn(0, imageHeight - 1),
        right = guide.searchRight.toInt().coerceIn(0, imageWidth - 1),
        bottom = guide.bottom.toInt().coerceIn(0, imageHeight - 1)
    )
}

/**
 * @property darkTopRow image row where the dark area starts
 * @property relativeHeight height of the dark area as a fraction (0..1) of the guide height
 */
internal data class SensorReading(val darkTopRow: Int, val relativeHeight: Double) {
    val isSafe get() = relativeHeight <= MAX_SAFE_RELATIVE_HEIGHT

    /** Rounded up, so that a reading just over the limit is not shown as being on it. */
    val percent get() = ceil(relativeHeight * 100 - ROUNDING_TOLERANCE).toInt()

    private companion object {
        const val MAX_SAFE_RELATIVE_HEIGHT = 0.4
        const val ROUNDING_TOLERANCE = 1e-6
    }
}

/** Measures the dark area of the sensor. Free of Android types so it can run in local unit tests. */
internal object SensorAnalyzer {
    private const val DARK_LUMINANCE_THRESHOLD = 60.0
    private const val MIN_DARK_ROW_FRACTION = 0.1

    /**
     * Smallest dark area, relative to the guide, that is taken for a sensor. Real sensors do not go
     * below this, so anything smaller is something else, such as a speck, a line or a shadow.
     */
    private const val MIN_SENSOR_RELATIVE_HEIGHT = 0.2

    /**
     * Returns null if there is no dark area of a meaningful size. A sensor always has one, so then
     * none is in view.
     *
     * @param pixelAt returns the ARGB colour of the pixel at (x, y)
     */
    fun analyze(region: ScanRegion, pixelAt: (x: Int, y: Int) -> Int): SensorReading? {
        val columns = region.left..region.right
        val minDarkPixels = columns.count() * MIN_DARK_ROW_FRACTION
        fun isDarkRow(y: Int) = columns.count { x -> luminance(pixelAt(x, y)) < DARK_LUMINANCE_THRESHOLD } > minDarkPixels

        val rows = region.top..region.bottom
        val firstDarkRow = rows.firstOrNull(::isDarkRow) ?: return null
        val lastDarkRow = rows.reversed().first(::isDarkRow)

        val guideHeight = region.bottom - region.top
        if (guideHeight <= 0) return null
        val relativeHeight = (lastDarkRow - firstDarkRow).toDouble() / guideHeight
        if (relativeHeight < MIN_SENSOR_RELATIVE_HEIGHT) return null
        return SensorReading(firstDarkRow, relativeHeight)
    }

    private fun luminance(argb: Int): Double {
        val red = (argb shr 16) and 0xFF
        val green = (argb shr 8) and 0xFF
        val blue = argb and 0xFF
        return 0.299 * red + 0.587 * green + 0.114 * blue
    }
}
