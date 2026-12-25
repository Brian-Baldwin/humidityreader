package com.example.humidityreader

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlin.math.max

private const val ANALYSIS_SIZE = 1000f

/**
 * Loads a captured photo upright (per its EXIF orientation) and scaled so its longest side is
 * [ANALYSIS_SIZE] pixels. Returns null if the image cannot be decoded.
 */
internal fun ContentResolver.loadBitmapForAnalysis(uri: Uri): Bitmap? {
    val source = openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    val matrix = Matrix().apply { postRotate(readRotationDegrees(uri)) }
    val upright = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

    val scale = ANALYSIS_SIZE / max(upright.width, upright.height)
    return Bitmap.createScaledBitmap(
        upright,
        (upright.width * scale).toInt(),
        (upright.height * scale).toInt(),
        true
    )
}

private fun ContentResolver.readRotationDegrees(uri: Uri): Float {
    val orientation = openInputStream(uri)?.use {
        ExifInterface(it).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    }
    return when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
}
