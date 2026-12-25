package com.example.humidityreader

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Covers the screens around a capture. Does not take a photo, so no working camera is needed. */
@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val photo = File.createTempFile("capture", ".png", context.cacheDir)

    @Before
    fun grantCameraPermission() {
        instrumentation.uiAutomation.grantRuntimePermission(
            context.packageName,
            Manifest.permission.CAMERA
        )
    }

    @After
    fun deletePhoto() {
        photo.delete()
    }

    private fun withActivity(block: (MainActivity) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                assertTrue("not laid out", activity.view(R.id.viewfinder_card).height > 0)
                block(activity)
            }
        }
    }

    private fun MainActivity.view(id: Int): View = findViewById(id)
    private fun MainActivity.isVisible(id: Int) = view(id).isVisible
    private fun MainActivity.text(id: Int) = (view(id) as TextView).text.toString()

    /** Shows a white photo that is black from [darkFrom] (a fraction of its height) downwards. */
    private fun MainActivity.showPhoto(darkFrom: Float) {
        val bitmap = Bitmap.createBitmap(900, 1600, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            drawRect(0f, 1600 * darkFrom, 900f, 1600f, Paint().apply { color = Color.BLACK })
        }
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        showCapture(analyzeCapture(Uri.fromFile(photo))!!)
    }

    private fun MainActivity.assertPreviewShown() {
        assertTrue(isVisible(R.id.viewFinder))
        assertTrue(isVisible(R.id.guide_overlay))
        assertTrue(isVisible(R.id.camera_controls))
        assertFalse(isVisible(R.id.iv_capture))
        assertFalse(isVisible(R.id.result_panel))
        assertFalse(isVisible(R.id.result_outline))
        assertFalse(isVisible(R.id.height_indicator_line))
    }

    private fun MainActivity.assertResultShown(text: String, detail: String, color: Int) {
        assertFalse(isVisible(R.id.viewFinder))
        assertFalse(isVisible(R.id.guide_overlay))
        assertFalse(isVisible(R.id.camera_controls))
        assertTrue(isVisible(R.id.iv_capture))
        assertTrue(isVisible(R.id.result_panel))
        assertTrue(isVisible(R.id.result_outline))
        assertEquals(text, text(R.id.result_text))
        assertEquals(detail, text(R.id.result_detail))
        assertEquals(getColor(color), (view(R.id.result_text) as TextView).currentTextColor)
        assertEquals(getColor(color), (view(R.id.result_icon) as ImageView).imageTintList?.defaultColor)
    }

    @Test
    fun launch_showsPreviewScreen() = withActivity { it.assertPreviewShown() }

    @Test
    fun viewfinder_hasTheShapeOfThePhoto() = withActivity { activity ->
        val card = activity.view(R.id.viewfinder_card)
        assertEquals(9f / 16f, card.width.toFloat() / card.height, 0.005f)
    }

    @Test
    fun halfDarkGuide_isUnsafeWithMarkerInTheMiddle() = withActivity { activity ->
        // The guide is centred, so its middle is the middle of the photo.
        activity.showPhoto(darkFrom = 0.5f)

        activity.assertResultShown("UNSAFE", "Dark area 50% of guide", R.color.unsafe)
        val marker = activity.view(R.id.height_indicator_line)
        val card = activity.view(R.id.viewfinder_card)
        assertTrue(marker.isVisible)
        val markerCenter = marker.translationY + marker.layoutParams.height / 2f
        assertEquals(card.height / 2f, markerCenter, card.height * 0.002f)
        assertEquals(SensorGuide.centeredIn(card.width, card.height).left, marker.translationX, 1f)
    }

    @Test
    fun marker_isAtTheGuideInRightToLeftLayouts() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                activity.view(R.id.viewfinder_card).layoutDirection = View.LAYOUT_DIRECTION_RTL
                activity.showPhoto(darkFrom = 0.5f)
            }
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                val card = activity.view(R.id.viewfinder_card)
                val marker = activity.view(R.id.height_indicator_line)
                val guide = SensorGuide.centeredIn(card.width, card.height)
                assertEquals(guide.left, marker.x, 1f)
                assertEquals(guide.right, marker.x + marker.width, 2f)
            }
        }
    }

    @Test
    fun resultPanel_keepsItsFullHeight() = withActivity { activity ->
        val panel = activity.view(R.id.result_panel)
        assertTrue(panel.height > 0)
        assertEquals(panel.height, panel.minimumHeight)
    }

    @Test
    fun showingResults_neverResizesTheViewfinder() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun cardBounds(): List<Int> {
                instrumentation.waitForIdleSync()
                lateinit var bounds: List<Int>
                scenario.onActivity {
                    val card = it.view(R.id.viewfinder_card)
                    bounds = listOf(card.left, card.top, card.right, card.bottom)
                }
                return bounds
            }

            val before = cardBounds()
            assertTrue(before[3] > before[1])
            // Results with texts of different lengths, one after the other.
            for (darkFrom in listOf(0.5f, 1f, 0.5f)) {
                scenario.onActivity { it.showPhoto(darkFrom) }
                assertEquals(before, cardBounds())
                scenario.onActivity { it.view(R.id.scan_again_button).performClick() }
                assertEquals(before, cardBounds())
            }
        }
    }

    @Test
    fun smallDarkArea_isSafeWithMarker() = withActivity { activity ->
        val guide = SensorGuide.centeredIn(900, 1600)
        activity.showPhoto(darkFrom = (guide.bottom - 0.3f * (guide.bottom - guide.top)) / 1600)

        activity.assertResultShown("SAFE", "Dark area 30% of guide", R.color.safe)
        assertTrue(activity.isVisible(R.id.height_indicator_line))
    }

    @Test
    fun photoWithoutDarkArea_hasNoSensor() = withActivity { activity ->
        activity.showPhoto(darkFrom = 1f)

        activity.assertResultShown("NO\u00A0SENSOR", "Centre it in the box", R.color.no_sensor)
        assertFalse(activity.isVisible(R.id.height_indicator_line))
    }

    @Test
    fun darkAreaTooSmallForASensor_hasNoSensor() = withActivity { activity ->
        val guide = SensorGuide.centeredIn(900, 1600)
        activity.showPhoto(darkFrom = (guide.bottom - 0.1f * (guide.bottom - guide.top)) / 1600)

        activity.assertResultShown("NO\u00A0SENSOR", "Centre it in the box", R.color.no_sensor)
        assertFalse(activity.isVisible(R.id.height_indicator_line))
    }

    @Test
    fun noSensor_isNotLeftOverFromAnEarlierResult() = withActivity { activity ->
        activity.showPhoto(darkFrom = 0.5f)
        activity.view(R.id.scan_again_button).performClick()

        activity.showPhoto(darkFrom = 1f)

        activity.assertResultShown("NO\u00A0SENSOR", "Centre it in the box", R.color.no_sensor)
        assertFalse(activity.isVisible(R.id.height_indicator_line))
    }

    @Test
    fun unreadablePhoto_givesNoResult() = withActivity { activity ->
        photo.writeText("not an image")

        assertNull(activity.analyzeCapture(Uri.fromFile(photo)))
        assertNull(activity.analyzeCapture(Uri.fromFile(File(context.cacheDir, "missing.png"))))
    }

    @Test
    fun scanAgain_returnsToPreview() = withActivity { activity ->
        activity.showPhoto(darkFrom = 0.5f)

        activity.view(R.id.scan_again_button).performClick()

        activity.assertPreviewShown()
        assertTrue(activity.view(R.id.last_photo).isEnabled)
    }

    @Test
    fun back_returnsToPreview() = withActivity { activity ->
        activity.showPhoto(darkFrom = 0.5f)

        activity.onBackPressedDispatcher.onBackPressed()

        activity.assertPreviewShown()
        assertFalse(activity.isFinishing)
    }

    @Test
    fun zoomAndTorch_areShownOnlyIfSupported() = withActivity { activity ->
        val zoom = activity.view(R.id.zoom_options) as ViewGroup

        activity.showCameraControls(hasTorch = true, minZoom = 0.5f, maxZoom = 10f)
        assertTrue(activity.isVisible(R.id.torch_button))
        assertTrue(zoom.isVisible)
        assertEquals(listOf("0.5×", "1×", "2×"), zoom.children.map { (it as TextView).text.toString() }.toList())

        activity.showCameraControls(hasTorch = false, minZoom = 1f, maxZoom = 1f)
        assertFalse(activity.isVisible(R.id.torch_button))
        assertFalse(zoom.isVisible)
    }

    @Test
    fun leavingTheApp_resetsZoomAndTorch() = withActivity { activity ->
        val zoom = activity.view(R.id.zoom_options) as ViewGroup
        activity.showCameraControls(hasTorch = true, minZoom = 1f, maxZoom = 8f)
        zoom.getChildAt(1).performClick()
        activity.view(R.id.torch_button).performClick()
        assertTrue(activity.view(R.id.torch_button).isSelected)

        // Called directly, so that the real camera cannot replace the controls in the meantime.
        instrumentation.callActivityOnStop(activity)

        assertEquals(listOf(true, false), zoom.children.map { it.isSelected }.toList())
        assertFalse(activity.view(R.id.torch_button).isSelected)
    }

    @Test
    fun photoWithAnotherShape_givesNoResult() = withActivity { activity ->
        val bitmap = Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888)
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

        assertNull(activity.analyzeCapture(Uri.fromFile(photo)))
    }

    @Test
    fun zoom_selectsOneStepAtATime() = withActivity { activity ->
        val zoom = activity.view(R.id.zoom_options) as ViewGroup
        activity.showCameraControls(hasTorch = false, minZoom = 1f, maxZoom = 8f)
        assertEquals(listOf(true, false), zoom.children.map { it.isSelected }.toList())

        zoom.getChildAt(1).performClick()

        assertEquals(listOf(false, true), zoom.children.map { it.isSelected }.toList())
    }
}
