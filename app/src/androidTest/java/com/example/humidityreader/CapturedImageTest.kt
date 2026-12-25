package com.example.humidityreader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CapturedImageTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File.createTempFile("capture", ".jpg", context.cacheDir)

    @After
    fun deleteFile() {
        file.delete()
    }

    private fun load() = context.contentResolver.loadBitmapForAnalysis(Uri.fromFile(file))

    /** Writes a 400x200 photo whose left half is black and right half is white. */
    private fun writePhoto(orientation: Int) {
        val bitmap = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            drawRect(0f, 0f, 200f, 200f, Paint().apply { color = Color.BLACK })
        }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
    }

    private fun assertDark(bitmap: Bitmap, x: Int, y: Int) = assertTrue(Color.red(bitmap.getPixel(x, y)) < 60)
    private fun assertLight(bitmap: Bitmap, x: Int, y: Int) = assertTrue(Color.red(bitmap.getPixel(x, y)) > 200)

    @Test
    fun uprightPhoto_isScaledToAnalysisSize() {
        writePhoto(ExifInterface.ORIENTATION_NORMAL)
        val bitmap = load()!!

        assertEquals(1000 to 500, bitmap.width to bitmap.height)
        assertDark(bitmap, 100, 250)
        assertLight(bitmap, 900, 250)
    }

    @Test
    fun rotatedPhoto_isTurnedUpright() {
        writePhoto(ExifInterface.ORIENTATION_ROTATE_90)
        val bitmap = load()!!

        assertEquals(500 to 1000, bitmap.width to bitmap.height)
        assertDark(bitmap, 250, 100)
        assertLight(bitmap, 250, 900)
    }

    @Test
    fun upsideDownPhoto_isTurnedUpright() {
        writePhoto(ExifInterface.ORIENTATION_ROTATE_180)
        val bitmap = load()!!

        assertEquals(1000 to 500, bitmap.width to bitmap.height)
        assertLight(bitmap, 100, 250)
        assertDark(bitmap, 900, 250)
    }

    @Test
    fun photoRotated270_isTurnedUpright() {
        writePhoto(ExifInterface.ORIENTATION_ROTATE_270)
        val bitmap = load()!!

        assertEquals(500 to 1000, bitmap.width to bitmap.height)
        assertLight(bitmap, 250, 100)
        assertDark(bitmap, 250, 900)
    }

    @Test
    fun undecodablePhoto_returnsNull() {
        file.writeText("not an image")

        assertNull(load())
    }
}
