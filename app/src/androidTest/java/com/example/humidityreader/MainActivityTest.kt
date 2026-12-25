package com.example.humidityreader

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
                assertTrue("not laid out", activity.view(R.id.border_view).height > 0)
                block(activity)
            }
        }
    }

    private fun MainActivity.view(id: Int): View = findViewById(id)
    private fun MainActivity.isVisible(id: Int) = view(id).isVisible
    private fun MainActivity.resultText() = view(R.id.result_text) as TextView

    private fun MainActivity.showPhoto(color: Int) {
        val bitmap = Bitmap.createBitmap(90, 160, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        showCapture(Uri.fromFile(photo))
    }

    private fun MainActivity.assertPreviewShown() {
        assertTrue(isVisible(R.id.viewFinder))
        assertTrue(isVisible(R.id.image_capture_button))
        assertTrue(isVisible(R.id.border_view))
        assertFalse(isVisible(R.id.iv_capture))
        assertFalse(isVisible(R.id.result_text))
        assertFalse(isVisible(R.id.ib_close))
    }

    private fun MainActivity.assertCaptureShown() {
        assertFalse(isVisible(R.id.viewFinder))
        assertFalse(isVisible(R.id.image_capture_button))
        assertFalse(isVisible(R.id.border_view))
        assertTrue(isVisible(R.id.iv_capture))
        assertTrue(isVisible(R.id.result_text))
        assertTrue(isVisible(R.id.ib_close))
        assertNotNull(view(R.id.main).background)
    }

    @Test
    fun launch_showsPreviewScreen() = withActivity { it.assertPreviewShown() }

    @Test
    fun darkPhoto_isUnsafeWithMarkerAtGuideTop() = withActivity { activity ->
        val border = activity.view(R.id.border_view)
        val guide = SensorGuide(border.left, border.top, border.width, border.height)

        activity.showPhoto(Color.BLACK)

        activity.assertCaptureShown()
        assertEquals("UNSAFE", activity.resultText().text.toString())
        assertEquals(Color.RED, activity.resultText().currentTextColor)
        assertTrue(activity.isVisible(R.id.height_indicator_line))
        // The marker snaps to a row of the analysed image, which may span a few view pixels.
        val rowHeight = activity.view(R.id.main).height / 1000f + 1f
        assertEquals(guide.top, activity.view(R.id.height_indicator_line).y, rowHeight)
    }

    @Test
    fun lightPhoto_isSafeWithoutMarker() = withActivity { activity ->
        activity.showPhoto(Color.WHITE)

        activity.assertCaptureShown()
        assertEquals("SAFE", activity.resultText().text.toString())
        assertEquals(Color.GREEN, activity.resultText().currentTextColor)
        assertFalse(activity.isVisible(R.id.height_indicator_line))
    }

    @Test
    fun close_returnsToPreviewAndHidesMarker() = withActivity { activity ->
        activity.showPhoto(Color.BLACK)

        activity.view(R.id.ib_close).performClick()

        activity.assertPreviewShown()
        assertFalse(activity.isVisible(R.id.height_indicator_line))
        assertNull(activity.view(R.id.main).background)
    }
}
