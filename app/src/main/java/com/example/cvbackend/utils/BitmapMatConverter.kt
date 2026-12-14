package com.example.cvbackend.utils

import android.graphics.Bitmap
import com.example.cvbackend.core.ImageProcessingException
import com.example.cvbackend.core.InvalidImageInputException
import com.example.cvbackend.models.ColorSpace
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/**
 * Utilities for converting safely between Android [Bitmap], encoded [ByteArray], and OpenCV [Mat].
 *
 * All returned [Mat] instances are owned by the caller and must be released via [Mat.release]
 * or [Mat.use].
 */
object BitmapMatConverter {

    /**
     * Converts a validated [Bitmap] into an OpenCV [Mat] in the requested [targetColorSpace].
     *
     * Supports `ARGB_8888` and `RGB_565` directly; other configs (e.g., `HARDWARE`) are copied
     * to a software `ARGB_8888` bitmap if needed.
     */
    fun bitmapToMat(
        bitmap: Bitmap,
        targetColorSpace: ColorSpace = ColorSpace.RGBA
    ): Mat {
        ImageValidator.validateBitmap(bitmap)

        val workingBitmap: Bitmap
        val ownsWorkingBitmap: Boolean
        if (bitmap.config == Bitmap.Config.ARGB_8888 || bitmap.config == Bitmap.Config.RGB_565) {
            workingBitmap = bitmap
            ownsWorkingBitmap = false
        } else {
            workingBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                ?: throw InvalidImageInputException("Unable to copy Bitmap with config ${bitmap.config} to ARGB_8888")
            ownsWorkingBitmap = true
        }

        val rgbaMat = Mat()
        try {
            Utils.bitmapToMat(workingBitmap, rgbaMat)
            if (targetColorSpace == ColorSpace.RGBA) {
                return rgbaMat
            }

            val converted = Mat()
            try {
                val conversionCode = when (targetColorSpace) {
                    ColorSpace.RGB -> Imgproc.COLOR_RGBA2RGB
                    ColorSpace.BGR -> Imgproc.COLOR_RGBA2BGR
                    ColorSpace.GRAY -> Imgproc.COLOR_RGBA2GRAY
                    ColorSpace.RGBA -> error("Unreachable")
                }
                Imgproc.cvtColor(rgbaMat, converted, conversionCode)
                rgbaMat.release()
                return converted
            } catch (t: Throwable) {
                converted.release()
                throw t
            }
        } catch (t: Throwable) {
            rgbaMat.release()
            if (t is InvalidImageInputException) throw t
            throw ImageProcessingException(
                message = "Failed to convert Bitmap to Mat ($targetColorSpace): ${t.message}",
                stage = "BitmapToMat",
                cause = t
            )
        } finally {
            if (ownsWorkingBitmap) {
                workingBitmap.recycle()
            }
        }
    }

    /**
     * Converts an OpenCV [Mat] into an Android [Bitmap] (`ARGB_8888`).
     *
     * Automatically converts 1-channel (GRAY) or 3-channel (RGB/BGR) matrices to RGBA before
     * creating the [Bitmap], and converts `CV_32F` / `CV_64F` matrices to `CV_8U` if necessary.
     */
    fun matToBitmap(
        mat: Mat,
        sourceColorSpace: ColorSpace? = null,
        config: Bitmap.Config = Bitmap.Config.ARGB_8888
    ): Bitmap {
        ImageValidator.validateMat(mat, "Source Mat")

        val uint8Mat = if (mat.depth() != CvType.CV_8U) {
            Mat().also { dst ->
                val scale = if (mat.depth() == CvType.CV_32F || mat.depth() == CvType.CV_64F) 255.0 else 1.0
                mat.convertTo(dst, CvType.CV_8U, scale)
            }
        } else {
            null
        }

        val effectiveMat = uint8Mat ?: mat
        val rgbaMat = Mat()
        var ownsRgba = false

        try {
            val matToDraw = when (effectiveMat.channels()) {
                4 -> effectiveMat
                3 -> {
                    ownsRgba = true
                    val code = if (sourceColorSpace == ColorSpace.BGR) {
                        Imgproc.COLOR_BGR2RGBA
                    } else {
                        Imgproc.COLOR_RGB2RGBA
                    }
                    Imgproc.cvtColor(effectiveMat, rgbaMat, code)
                    rgbaMat
                }
                1 -> {
                    ownsRgba = true
                    Imgproc.cvtColor(effectiveMat, rgbaMat, Imgproc.COLOR_GRAY2RGBA)
                    rgbaMat
                }
                else -> throw InvalidImageInputException(
                    "Unsupported Mat channel count: ${effectiveMat.channels()}. Expected 1, 3, or 4."
                )
            }

            val bitmap = Bitmap.createBitmap(matToDraw.cols(), matToDraw.rows(), config)
            Utils.matToBitmap(matToDraw, bitmap)
            return bitmap
        } catch (t: Throwable) {
            if (t is InvalidImageInputException) throw t
            throw ImageProcessingException(
                message = "Failed to convert Mat to Bitmap: ${t.message}",
                stage = "MatToBitmap",
                cause = t
            )
        } finally {
            if (ownsRgba) {
                rgbaMat.release()
            } else {
                rgbaMat.release()
            }
            uint8Mat?.release()
        }
    }

    /**
     * Decodes an encoded image [ByteArray] (JPEG, PNG, WebP, etc.) into a BGR [Mat].
     */
    fun decodeBytesToMat(encodedBytes: ByteArray): Mat {
        ImageValidator.validateEncodedBytes(encodedBytes)
        val buffer = org.opencv.core.MatOfByte(*encodedBytes)
        return try {
            val decoded = Imgcodecs.imdecode(buffer, Imgcodecs.IMREAD_UNCHANGED)
            if (decoded.empty()) {
                decoded.release()
                throw InvalidImageInputException("Failed to decode image bytes into a valid Mat")
            }
            decoded
        } finally {
            buffer.release()
        }
    }
}
