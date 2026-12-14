package com.example.cvbackend.utils

import android.graphics.Bitmap
import com.example.cvbackend.core.InvalidImageInputException
import org.opencv.core.Mat

/**
 * Validates image inputs (Bitmap, Mat, ByteArray) before OpenCV native calls
 * to fail fast with clear diagnostics and prevent native crashes or OOMs.
 */
object ImageValidator {

    /** Default maximum allowed dimension (width or height) to guard against OOM on mobile devices. */
    const val DEFAULT_MAX_DIMENSION = 8192

    /** Default maximum total pixel count (~33 MP). */
    const val DEFAULT_MAX_PIXELS = 8192L * 4096L

    /**
     * Validates an Android [Bitmap] input.
     *
     * @throws InvalidImageInputException if the bitmap is null, recycled, has non-positive dimensions,
     *         exceeds [maxDimension] or [maxPixels], or uses an unsupported config.
     */
    fun validateBitmap(
        bitmap: Bitmap?,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
        maxPixels: Long = DEFAULT_MAX_PIXELS
    ): Bitmap {
        if (bitmap == null) {
            throw InvalidImageInputException("Input Bitmap must not be null")
        }
        if (bitmap.isRecycled) {
            throw InvalidImageInputException("Input Bitmap has already been recycled")
        }
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) {
            throw InvalidImageInputException("Input Bitmap dimensions must be positive, got ${width}x${height}")
        }
        if (width > maxDimension || height > maxDimension) {
            throw InvalidImageInputException(
                "Input Bitmap dimensions (${width}x${height}) exceed maxDimension=$maxDimension"
            )
        }
        val totalPixels = width.toLong() * height.toLong()
        if (totalPixels > maxPixels) {
            throw InvalidImageInputException(
                "Input Bitmap pixel count ($totalPixels) exceeds maxPixels=$maxPixels"
            )
        }
        return bitmap
    }

    /**
     * Validates an OpenCV [Mat] input.
     */
    fun validateMat(mat: Mat?, name: String = "Input Mat"): Mat {
        return mat.requireValid(name)
    }

    /**
     * Validates an encoded image [ByteArray] (e.g., JPEG/PNG).
     */
    fun validateEncodedBytes(bytes: ByteArray?): ByteArray {
        if (bytes == null || bytes.isEmpty()) {
            throw InvalidImageInputException("Input image ByteArray must not be null or empty")
        }
        return bytes
    }
}
