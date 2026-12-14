package com.example.cvbackend.preprocessing

import com.example.cvbackend.core.CvLogger
import com.example.cvbackend.core.ImageProcessingException
import com.example.cvbackend.core.LogcatCvLogger
import com.example.cvbackend.models.ColorSpace
import com.example.cvbackend.models.PreprocessingConfig
import com.example.cvbackend.utils.ImageValidator
import com.example.cvbackend.utils.use
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Performs deterministic image preprocessing: resizing, color-space conversion,
 * optional denoising, and pixel normalization.
 *
 * All returned [Mat] instances are newly allocated and owned by the caller.
 */
class ImagePreprocessor(
    private val logger: CvLogger = LogcatCvLogger()
) {

    /**
     * Applies [config] to [sourceMat] (assumed RGBA when 4 channels, RGB/BGR when 3, GRAY when 1).
     *
     * @param sourceMat Validated input matrix (not mutated).
     * @param config Preprocessing parameters.
     * @param sourceColorSpace Color space of [sourceMat] (defaults to [ColorSpace.RGBA] for 4ch, [ColorSpace.RGB] for 3ch, [ColorSpace.GRAY] for 1ch).
     * @return A newly allocated, preprocessed [Mat].
     */
    fun preprocess(
        sourceMat: Mat,
        config: PreprocessingConfig,
        sourceColorSpace: ColorSpace = inferColorSpace(sourceMat)
    ): Mat {
        ImageValidator.validateMat(sourceMat, "PreprocessSource")
        config.validate()

        var current = sourceMat.clone()
        var currentColorSpace = sourceColorSpace

        try {
            // 1. Resize if requested
            if (config.targetWidth != null && config.targetHeight != null) {
                val targetSize = computeTargetSize(
                    srcWidth = current.cols(),
                    srcHeight = current.rows(),
                    targetWidth = config.targetWidth,
                    targetHeight = config.targetHeight,
                    maintainAspectRatio = config.maintainAspectRatio
                )

                if (targetSize.width.toInt() != current.cols() || targetSize.height.toInt() != current.rows()) {
                    val interpolation = if (targetSize.width < current.cols() || targetSize.height < current.rows()) {
                        Imgproc.INTER_AREA
                    } else {
                        Imgproc.INTER_LINEAR
                    }
                    val resized = Mat()
                    Imgproc.resize(current, resized, targetSize, 0.0, 0.0, interpolation)
                    current.release()
                    current = resized
                    logger.d(TAG, "Resized image to ${current.cols()}x${current.rows()}")
                }
            }

            // 2. Color space conversion
            if (currentColorSpace != config.targetColorSpace) {
                val converted = convertColorSpace(current, currentColorSpace, config.targetColorSpace)
                current.release()
                current = converted
                currentColorSpace = config.targetColorSpace
                logger.d(TAG, "Converted color space to $currentColorSpace")
            }

            // 3. Optional Gaussian denoising
            config.denoiseKernelSize?.let { kSize ->
                val denoised = Mat()
                Imgproc.GaussianBlur(current, denoised, Size(kSize.toDouble(), kSize.toDouble()), 0.0)
                current.release()
                current = denoised
                logger.d(TAG, "Applied Gaussian denoise (kernel=$kSize)")
            }

            // 4. Optional normalization / float conversion
            if (config.normalize || config.floatOutput) {
                val normalized = Mat()
                if (config.floatOutput) {
                    current.convertTo(normalized, CvType.CV_32F)
                    if (config.normalize) {
                        Core.normalize(normalized, normalized, 0.0, 1.0, Core.NORM_MINMAX)
                    }
                } else {
                    Core.normalize(current, normalized, 0.0, 255.0, Core.NORM_MINMAX, CvType.CV_8U)
                }
                current.release()
                current = normalized
                logger.d(TAG, "Normalized image (floatOutput=${config.floatOutput})")
            }

            return current
        } catch (t: Throwable) {
            current.release()
            if (t is ImageProcessingException) throw t
            throw ImageProcessingException(
                message = "Preprocessing failed: ${t.message}",
                stage = "Preprocessing",
                cause = t
            )
        }
    }

    internal fun computeTargetSize(
        srcWidth: Int,
        srcHeight: Int,
        targetWidth: Int,
        targetHeight: Int,
        maintainAspectRatio: Boolean
    ): Size {
        if (!maintainAspectRatio) {
            return Size(targetWidth.toDouble(), targetHeight.toDouble())
        }
        val scale = min(targetWidth.toDouble() / srcWidth, targetHeight.toDouble() / srcHeight)
        val newW = (srcWidth * scale).roundToInt().coerceAtLeast(1)
        val newH = (srcHeight * scale).roundToInt().coerceAtLeast(1)
        return Size(newW.toDouble(), newH.toDouble())
    }

    private fun convertColorSpace(src: Mat, from: ColorSpace, to: ColorSpace): Mat {
        if (from == to) return src.clone()
        val dst = Mat()
        try {
            val code = when (from to to) {
                ColorSpace.RGBA to ColorSpace.RGB -> Imgproc.COLOR_RGBA2RGB
                ColorSpace.RGBA to ColorSpace.BGR -> Imgproc.COLOR_RGBA2BGR
                ColorSpace.RGBA to ColorSpace.GRAY -> Imgproc.COLOR_RGBA2GRAY
                ColorSpace.RGB to ColorSpace.RGBA -> Imgproc.COLOR_RGB2RGBA
                ColorSpace.RGB to ColorSpace.BGR -> Imgproc.COLOR_RGB2BGR
                ColorSpace.RGB to ColorSpace.GRAY -> Imgproc.COLOR_RGB2GRAY
                ColorSpace.BGR to ColorSpace.RGBA -> Imgproc.COLOR_BGR2RGBA
                ColorSpace.BGR to ColorSpace.RGB -> Imgproc.COLOR_BGR2RGB
                ColorSpace.BGR to ColorSpace.GRAY -> Imgproc.COLOR_BGR2GRAY
                ColorSpace.GRAY to ColorSpace.RGBA -> Imgproc.COLOR_GRAY2RGBA
                ColorSpace.GRAY to ColorSpace.RGB -> Imgproc.COLOR_GRAY2RGB
                ColorSpace.GRAY to ColorSpace.BGR -> Imgproc.COLOR_GRAY2BGR
                else -> throw ImageProcessingException(
                    message = "Unsupported color space conversion: $from -> $to",
                    stage = "Preprocessing"
                )
            }
            Imgproc.cvtColor(src, dst, code)
            return dst
        } catch (t: Throwable) {
            dst.release()
            throw t
        }
    }

    companion object {
        private const val TAG = "ImagePreprocessor"

        /** Infers a default [ColorSpace] from a [Mat]'s channel count. */
        fun inferColorSpace(mat: Mat): ColorSpace = when (mat.channels()) {
            1 -> ColorSpace.GRAY
            3 -> ColorSpace.RGB
            4 -> ColorSpace.RGBA
            else -> ColorSpace.RGBA
        }
    }
}
