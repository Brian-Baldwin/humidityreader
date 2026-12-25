package com.example.humidityreader

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.doOnLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import com.example.humidityreader.databinding.ActivityMainBinding
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var viewBinding: ActivityMainBinding
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var lastPhoto: Uri? = null

    private val backToPreview = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showPreview()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val transparentBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(transparentBars, transparentBars)
        viewBinding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(viewBinding.root)
        keepClearOfSystemBars()
        // The XML attribute for this only works from API 31.
        viewBinding.viewfinderCard.clipToOutline = true
        // Reserves room for the longest text, so that showing a result never resizes the card.
        viewBinding.resultDetail.text = getString(R.string.result_detail, 100)
        viewBinding.resultPanel.doOnLayout { it.minimumHeight = it.height }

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
        viewBinding.scanAgainButton.setOnClickListener { showPreview() }
        viewBinding.torchButton.setOnClickListener { setTorch(!it.isSelected) }
        viewBinding.lastPhoto.setOnClickListener { openLastPhoto() }
        onBackPressedDispatcher.addCallback(this, backToPreview)
    }

    private fun keepClearOfSystemBars() {
        ViewCompat.setOnApplyWindowInsetsListener(viewBinding.main) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    private fun showPreview() {
        setResultVisible(false)
        viewBinding.heightIndicatorLine.isVisible = false
        viewBinding.ivCapture.setImageDrawable(null)
        camera?.cameraControl?.enableTorch(viewBinding.torchButton.isSelected)
    }

    /** Switches between the result and the live camera preview. */
    private fun setResultVisible(visible: Boolean) {
        viewBinding.ivCapture.isVisible = visible
        viewBinding.resultOutline.isVisible = visible
        viewBinding.viewFinder.isVisible = !visible
        viewBinding.guideOverlay.isVisible = !visible
        viewBinding.instructionText.isVisible = !visible
        viewBinding.zoomOptions.isInvisible = visible || viewBinding.zoomOptions.childCount == 0
        // Invisible rather than gone, so that the viewfinder keeps its size.
        viewBinding.resultPanel.isInvisible = !visible
        viewBinding.cameraControls.isInvisible = visible
        backToPreview.isEnabled = visible
    }

    private fun setBusy(busy: Boolean) {
        viewBinding.imageCaptureButton.isEnabled = !busy
        viewBinding.captureProgress.isVisible = busy
    }

    private fun takePhoto() {
        val imageCapture = imageCapture ?: return
        setBusy(true)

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
            analysisExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onError(exc: ImageCaptureException) {
                    Log.e(TAG, "Photo capture failed: ${exc.message}", exc)
                    finishCapture(null)
                }

                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    finishCapture(output.savedUri?.let(::analyzeCapture))
                }
            }
        )
    }

    /** Can be called from any thread. A null [capture] means that taking or reading it failed. */
    private fun finishCapture(capture: Capture?) = runOnUiThread {
        if (isDestroyed) return@runOnUiThread
        setBusy(false)
        if (capture != null) {
            showCapture(capture)
        } else {
            showMessage(R.string.capture_failed)
        }
    }

    /** Shows a message, unless the user has left: that also ends a capture, but is no failure. */
    private fun showMessage(@StringRes text: Int) {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            Toast.makeText(this, text, Toast.LENGTH_LONG).show()
        }
    }

    /** @property reading null if there is no sensor in the photo */
    internal class Capture(val uri: Uri, val bitmap: Bitmap, val reading: SensorReading?)

    /** Returns null if the photo cannot be read, or does not have the shape of the viewfinder. */
    @VisibleForTesting
    internal fun analyzeCapture(uri: Uri): Capture? = try {
        val bitmap = contentResolver.loadBitmapForAnalysis(uri)
        if (bitmap == null || !hasViewfinderShape(bitmap.width, bitmap.height)) {
            Log.e(TAG, "Unusable photo: ${bitmap?.width}x${bitmap?.height}")
            null
        } else {
            val region = scanRegionFor(bitmap.width, bitmap.height)
            Capture(uri, bitmap, SensorAnalyzer.analyze(region, bitmap::getPixel))
        }
    } catch (exc: Exception) {
        Log.e(TAG, "Reading the photo failed", exc)
        null
    }

    @VisibleForTesting
    internal fun showCapture(capture: Capture) {
        camera?.cameraControl?.enableTorch(false)
        lastPhoto = capture.uri
        viewBinding.lastPhoto.setImageBitmap(capture.bitmap)
        viewBinding.lastPhoto.isEnabled = true
        viewBinding.ivCapture.setImageURI(capture.uri)

        setResultVisible(true)
        showReading(capture)
    }

    private fun showReading(capture: Capture) {
        val reading = capture.reading
        val color: Int
        when {
            reading == null -> {
                color = getColor(R.color.no_sensor)
                showVerdict(R.string.result_no_sensor, R.drawable.ic_no_sensor, color)
                viewBinding.resultDetail.setText(R.string.result_no_sensor_detail)
            }
            reading.isSafe -> {
                color = getColor(R.color.safe)
                showVerdict(R.string.result_safe, R.drawable.ic_safe, color)
            }
            else -> {
                color = getColor(R.color.unsafe)
                showVerdict(R.string.result_unsafe, R.drawable.ic_unsafe, color)
            }
        }
        if (reading != null) {
            viewBinding.resultDetail.text = getString(R.string.result_detail, reading.percent)
        }

        val card = viewBinding.viewfinderCard
        val guide = SensorGuide.centeredIn(card.width, card.height)
        val markerY = reading?.let {
            imageRowToViewY(
                it.darkTopRow, card.width, card.height, capture.bitmap.width, capture.bitmap.height
            )
        }
        showHeightIndicator(guide, markerY, color)
    }

    private fun showVerdict(@StringRes text: Int, @DrawableRes icon: Int, color: Int) {
        viewBinding.resultOutline.background = GradientDrawable().apply {
            setStroke(resources.getDimensionPixelSize(R.dimen.result_outline), color)
            cornerRadius = resources.getDimension(R.dimen.viewfinder_corner)
        }
        viewBinding.resultIcon.setImageResource(icon)
        viewBinding.resultIcon.imageTintList = ColorStateList.valueOf(color)
        viewBinding.resultText.setText(text)
        viewBinding.resultText.setTextColor(color)
    }

    /** Marks the top of the dark area at [viewY], or hides the marker if there is none. */
    private fun showHeightIndicator(guide: SensorGuide, viewY: Float?, color: Int) {
        viewBinding.heightIndicatorLine.apply {
            isVisible = viewY != null
            if (viewY == null) return
            updateLayoutParams { width = (guide.right - guide.left).toInt() }
            translationX = guide.left
            translationY = viewY - layoutParams.height / 2f
            backgroundTintList = ColorStateList.valueOf(color)
        }
    }

    private fun openLastPhoto() {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(lastPhoto ?: return, "image/jpeg")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_photo_viewer, Toast.LENGTH_SHORT).show()
        }
    }

    private fun setTorch(on: Boolean) {
        viewBinding.torchButton.isSelected = on
        camera?.cameraControl?.enableTorch(on)
    }

    /** Offers only the controls that the camera supports. */
    @VisibleForTesting
    internal fun showCameraControls(hasTorch: Boolean, minZoom: Float, maxZoom: Float) {
        viewBinding.torchButton.isInvisible = !hasTorch

        val options = zoomOptions(minZoom, maxZoom)
        viewBinding.zoomOptions.removeAllViews()
        // A single option leaves nothing to choose.
        if (options.size > 1) options.forEach(::addZoomOption)
        viewBinding.zoomOptions.isInvisible =
            viewBinding.zoomOptions.childCount == 0 || backToPreview.isEnabled
    }

    private fun addZoomOption(ratio: Float) {
        val parent = viewBinding.zoomOptions
        val number = if (ratio % 1f == 0f) ratio.toInt().toString() else ratio.toString()
        val option = layoutInflater.inflate(R.layout.zoom_option, parent, false) as TextView
        option.text = getString(R.string.zoom_label, number)
        option.contentDescription = getString(R.string.zoom_description, number)
        option.tag = ratio
        option.isSelected = ratio == 1f
        option.setOnClickListener { setZoom(ratio) }
        parent.addView(option)
    }

    private fun setZoom(ratio: Float) {
        viewBinding.zoomOptions.children.forEach { it.isSelected = it.tag == ratio }
        camera?.cameraControl?.setZoomRatio(ratio)
    }

    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(
            baseContext, it
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            // The view port below is only known once the viewfinder has been laid out.
            viewBinding.viewFinder.doOnLayout { viewFinder ->
                // Posted, as views added during a layout pass may never be measured.
                viewFinder.post {
                    try {
                        bindCamera(cameraProviderFuture.get())
                    } catch (exc: Exception) {
                        Log.e(TAG, "Starting the camera failed", exc)
                        showMessage(R.string.camera_failed)
                    }
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun bindCamera(cameraProvider: ProcessCameraProvider) {
        val viewFinder = viewBinding.viewFinder
        val preview = Preview.Builder()
            .setTargetAspectRatio(AspectRatio.RATIO_16_9)
            .build()
            .also { it.setSurfaceProvider(viewFinder.surfaceProvider) }
        val imageCapture = ImageCapture.Builder()
            .setTargetAspectRatio(AspectRatio.RATIO_16_9)
            .build()

        // The shared view port crops the photo to exactly what the viewfinder shows. Without it the
        // guide could cover a different area of the photo, so do not start the camera at all.
        val viewPort = checkNotNull(viewFinder.viewPort) { "Viewfinder is not ready" }
        val useCases = UseCaseGroup.Builder()
            .addUseCase(preview)
            .addUseCase(imageCapture)
            .setViewPort(viewPort)
            .build()

        cameraProvider.unbindAll()
        val camera = cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, useCases)
        this.camera = camera
        this.imageCapture = imageCapture

        val zoom = camera.cameraInfo.zoomState.value
        showCameraControls(
            camera.cameraInfo.hasFlashUnit(), zoom?.minZoomRatio ?: 1f, zoom?.maxZoomRatio ?: 1f
        )

        // Metering points are only valid once the preview is streaming.
        viewFinder.previewStreamState.observe(this) { state ->
            if (state == PreviewView.StreamState.STREAMING) meterWhiteBalance(camera)
        }
    }

    private fun meterWhiteBalance(camera: Camera) {
        val viewFinder = viewBinding.viewFinder
        val guide = SensorGuide.centeredIn(viewFinder.width, viewFinder.height)
        val point = viewFinder.meteringPointFactory.createPoint(guide.centerX, guide.centerY)
        camera.cameraControl.startFocusAndMetering(
            // Kept on until the camera closes, so that every photo is metered in the same way.
            FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AWB)
                .disableAutoCancel()
                .build()
        )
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

    override fun onStop() {
        super.onStop()
        // The camera resets both when it closes, so keep the buttons in step.
        setTorch(false)
        setZoom(1f)
    }

    companion object {
        private const val TAG = "CameraXApp"
        private const val FILENAME_FORMAT = "yyyy-MM-dd-HH-mm-ss-SSS"
        private const val REQUEST_CODE_PERMISSIONS = 10

        /** Shared and never shut down, as a capture can finish after its activity is gone. */
        private val analysisExecutor = Executors.newSingleThreadExecutor()
        private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.CAMERA)
    }
}
