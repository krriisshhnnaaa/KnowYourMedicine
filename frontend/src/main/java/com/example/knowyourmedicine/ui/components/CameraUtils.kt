package com.example.knowyourmedicine.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.camera.core.ImageProxy
import kotlin.math.max

/**
 * Converts a CameraX [ImageProxy] to an upright, memory-bounded [Bitmap].
 */
fun imageProxyToUprightBitmap(imageProxy: ImageProxy, maxDimension: Int = 1920): Bitmap {
    val rawBitmap = imageProxy.toBitmap()
    val rotation = imageProxy.imageInfo.rotationDegrees
    return rotateAndScaleBitmap(rawBitmap, rotation, maxDimension)
}

/**
 * Decodes an image [Uri] (from gallery picker) into a memory-bounded ARGB_8888 [Bitmap].
 */
fun decodeUriToBitmap(context: Context, uri: Uri, maxDimension: Int = 1920): Bitmap? {
    val resolver = context.contentResolver
    val boundsOptions = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
    }
    resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOptions)
    } ?: return null

    val sampleSize = calculateInSampleSize(
        width = boundsOptions.outWidth,
        height = boundsOptions.outHeight,
        maxDimension = maxDimension
    )

    val decodeOptions = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }

    val decoded = resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOptions)
    } ?: return null

    return rotateAndScaleBitmap(decoded, rotationDegrees = 0, maxDimension = maxDimension)
}

private fun rotateAndScaleBitmap(
    source: Bitmap,
    rotationDegrees: Int,
    maxDimension: Int
): Bitmap {
    val largestSide = max(source.width, source.height)
    val scale = if (largestSide > maxDimension && largestSide > 0) {
        maxDimension.toFloat() / largestSide.toFloat()
    } else {
        1f
    }

    if (rotationDegrees == 0 && scale == 1f) {
        return source
    }

    val matrix = Matrix().apply {
        if (rotationDegrees != 0) {
            postRotate(rotationDegrees.toFloat())
        }
        if (scale != 1f) {
            postScale(scale, scale)
        }
    }

    val transformed = Bitmap.createBitmap(
        source,
        0,
        0,
        source.width,
        source.height,
        matrix,
        true
    )
    if (transformed !== source) {
        source.recycle()
    }
    return transformed
}

private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
    if (width <= 0 || height <= 0) return 1
    var inSampleSize = 1
    while (width / inSampleSize > maxDimension * 2 || height / inSampleSize > maxDimension * 2) {
        inSampleSize *= 2
    }
    return inSampleSize
}
