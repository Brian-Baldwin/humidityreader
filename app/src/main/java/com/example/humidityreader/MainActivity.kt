package com.example.humidityreader

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.example.humidityreader.databinding.ActivityMainBinding
import java.text.SimpleDateFormat
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var viewBinding: ActivityMainBinding
    private var imageCapture: ImageCapture? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewBinding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(viewBinding.root)

        if (allPermissionsGranted()) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(
                this,
                REQUIRED_PERMISSIONS,
                REQUEST_CODE_PERMISSIONS
            )
        }

        viewBinding.imageCaptureButton.setOnClickListener { takePhoto() }
        viewBinding.ibClose.setOnClickListener { showPreview() }
    }

    private fun showPreview() {
        setCaptureVisible(false)
        viewBinding.resultText.isVisible = false
        viewBinding.heightIndicatorLine.isVisible = false
        viewBinding.main.background = null
    }

    /** Switches between the captured photo and the live camera preview. */
    private fun setCaptureVisible(visible: Boolean) {
        viewBinding.ivCapture.isVisible = visible
        viewBinding.ibClose.isVisible = visible
        viewBinding.viewFinder.isVisible = !visible
        viewBinding.imageCaptureButton.isVisible = !visible
        // Also applies to every view in the group, including heightIndicatorLine.
        viewBinding.previewOverlay.isVisible = !visible
    }

    private fun takePhoto() {
        val imageCapture = imageCapture ?: return

        val name = SimpleDateFormat(FILENAME_FORMAT, Locale.US)
            .format(System.currentTimeMillis())
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CameraX-Image")
        }

        val outputOptions = ImageCapture.OutputFileOptions
            .Builder(
                contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            )
            .build()

        imageCapture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onError(exc: ImageCaptureException) {
                    Log.e(TAG, "Photo capture failed: ${exc.message}", exc)
                }

                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    output.savedUri?.let(::showCapture)
                }
            }
        )
    }

    @VisibleForTesting
    internal fun showCapture(uri: Uri) {
        viewBinding.ivCapture.setImageURI(uri)
        setCaptureVisible(true)

        val bitmap = contentResolver.loadBitmapForAnalysis(uri) ?: return
        val guide = sensorGuide()
        val transform = FitCenterTransform(
            viewBinding.root.width, viewBinding.root.height, bitmap.width, bitmap.height
        )
        val reading = SensorAnalyzer.analyze(guide.toScanRegion(transform), bitmap::getPixel)

        showReading(reading.isSafe)
        showHeightIndicator(guide, reading.darkTopRow?.let(transform::toViewY))
    }

    private fun showReading(isSafe: Boolean) {
        val statusColor = if (isSafe) Color.GREEN else Color.RED

        viewBinding.main.background = GradientDrawable().apply {
            setStroke((viewBinding.root.width * SURROUND_WIDTH_FRACTION).toInt(), statusColor)
            setColor(Color.TRANSPARENT)
        }
        viewBinding.resultText.apply {
            setText(if (isSafe) R.string.result_safe else R.string.result_unsafe)
            setTextColor(statusColor)
            isVisible = true
        }
    }

    /** Marks the top of the dark area at [viewY], or hides the marker if there is none. */
    private fun showHeightIndicator(guide: SensorGuide, viewY: Float?) {
        viewBinding.heightIndicatorLine.apply {
            isVisible = viewY != null
            if (viewY != null) y = viewY
            updateLayoutParams { width = (guide.right - guide.left).toInt() }
            x = guide.left
        }
    }

    private fun sensorGuide() = viewBinding.borderView.run { SensorGuide(left, top, width, height) }

    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(
            baseContext, it
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val preview = Preview.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                .build()
                .also {
                    it.setSurfaceProvider(viewBinding.viewFinder.surfaceProvider)
                }

            imageCapture = ImageCapture.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                .build()

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                val cameraProvider = cameraProviderFuture.get()
                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    this, cameraSelector, preview, imageCapture
                )

                viewBinding.borderView.post {
                    val guide = sensorGuide()
                    val factory = SurfaceOrientedMeteringPointFactory(
                        viewBinding.viewFinder.width.toFloat(),
                        viewBinding.viewFinder.height.toFloat()
                    )
                    val point = factory.createPoint(guide.centerX, guide.centerY)

                    val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AWB)
                        .build()

                    camera.cameraControl.startFocusAndMetering(action)
                }

            } catch (exc: Exception) {
                Log.e(TAG, "Starting the camera failed", exc)
            }

        }, ContextCompat.getMainExecutor(this))
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            if (allPermissionsGranted()) {
                startCamera()
            } else {
                Toast.makeText(this, R.string.permissions_not_granted, Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    companion object {
        private const val TAG = "CameraXApp"
        private const val FILENAME_FORMAT = "yyyy-MM-dd-HH-mm-ss-SSS"
        private const val SURROUND_WIDTH_FRACTION = 0.1f
        private const val REQUEST_CODE_PERMISSIONS = 10
        private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.CAMERA)
    }
}
