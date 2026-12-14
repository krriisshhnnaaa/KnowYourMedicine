package com.example.cvbackend.preprocessing

import com.example.cvbackend.core.CvLogger
import com.example.cvbackend.core.ImageProcessingException
import com.example.cvbackend.core.LogcatCvLogger
import com.example.cvbackend.models.FilterOperation
import com.example.cvbackend.models.MorphologyType
import com.example.cvbackend.utils.ImageValidator
import com.example.cvbackend.utils.releaseAll
import com.example.cvbackend.utils.use
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Applies configurable OpenCV filtering and image enhancement operations
 * (smoothing, CLAHE, histogram equalization, sharpening, brightness/contrast, morphology).
 */
class ImageFilterProcessor(
    private val logger: CvLogger = LogcatCvLogger()
) {

    /**
     * Applies [operations] sequentially to [sourceMat], returning a newly allocated [Mat].
     * Intermediate matrices are released deterministically.
     */
    fun applyFilters(sourceMat: Mat, operations: List<FilterOperation>): Mat {
        ImageValidator.validateMat(sourceMat, "FilterSource")
        operations.forEach { it.validate() }

        if (operations.isEmpty()) {
            return sourceMat.clone()
        }

        var current = sourceMat.clone()
        try {
            for (op in operations) {
                val next = applySingleFilter(current, op)
                current.release()
                current = next
                logger.d(TAG, "Applied filter: ${op::class.simpleName}")
            }
            return current
        } catch (t: Throwable) {
            current.release()
            if (t is ImageProcessingException) throw t
            throw ImageProcessingException(
                message = "Filter pipeline failed: ${t.message}",
                stage = "Filtering",
                cause = t
            )
        }
    }

    private fun applySingleFilter(src: Mat, op: FilterOperation): Mat {
        return when (op) {
            is FilterOperation.GaussianBlur -> {
                val dst = Mat()
                Imgproc.GaussianBlur(src, dst, Size(op.kernelSize.toDouble(), op.kernelSize.toDouble()), op.sigmaX)
                dst
            }

            is FilterOperation.MedianBlur -> {
                val dst = Mat()
                Imgproc.medianBlur(src, dst, op.kernelSize)
                dst
            }

            is FilterOperation.BilateralFilter -> {
                // OpenCV bilateralFilter only supports 1 or 3 channels
                if (src.channels() == 4) {
                    Mat().use { rgb ->
                        Imgproc.cvtColor(src, rgb, Imgproc.COLOR_RGBA2RGB)
                        Mat().use { filteredRgb ->
                            Imgproc.bilateralFilter(rgb, filteredRgb, op.diameter, op.sigmaColor, op.sigmaSpace)
                            Mat().also { rgba ->
                                Imgproc.cvtColor(filteredRgb, rgba, Imgproc.COLOR_RGB2RGBA)
                            }
                        }
                    }
                } else {
                    Mat().also { dst ->
                        Imgproc.bilateralFilter(src, dst, op.diameter, op.sigmaColor, op.sigmaSpace)
                    }
                }
            }

            is FilterOperation.Clahe -> applyClahe(src, op.clipLimit, op.tileGridSize)

            is FilterOperation.HistogramEqualization -> applyHistogramEqualization(src)

            is FilterOperation.Sharpen -> {
                Mat().use { blurred ->
                    Imgproc.GaussianBlur(src, blurred, Size(0.0, 0.0), 3.0)
                    Mat().also { dst ->
                        Core.addWeighted(src, 1.0 + op.strength, blurred, -op.strength, 0.0, dst)
                    }
                }
            }

            is FilterOperation.BrightnessContrast -> {
                Mat().also { dst ->
                    src.convertTo(dst, -1, op.alpha, op.beta)
                }
            }

            is FilterOperation.Morphology -> {
                val morphOp = when (op.type) {
                    MorphologyType.ERODE -> Imgproc.MORPH_ERODE
                    MorphologyType.DILATE -> Imgproc.MORPH_DILATE
                    MorphologyType.OPEN -> Imgproc.MORPH_OPEN
                    MorphologyType.CLOSE -> Imgproc.MORPH_CLOSE
                    MorphologyType.GRADIENT -> Imgproc.MORPH_GRADIENT
                }
                Imgproc.getStructuringElement(
                    Imgproc.MORPH_RECT,
                    Size(op.kernelSize.toDouble(), op.kernelSize.toDouble())
                ).use { kernel ->
                    Mat().also { dst ->
                        Imgproc.morphologyEx(
                            src,
                            dst,
                            morphOp,
                            kernel,
                            org.opencv.core.Point(-1.0, -1.0),
                            op.iterations
                        )
                    }
                }
            }
        }
    }

    private fun applyClahe(src: Mat, clipLimit: Double, tileGridSize: Int): Mat {
        val clahe = Imgproc.createCLAHE(clipLimit, Size(tileGridSize.toDouble(), tileGridSize.toDouble()))
        return applyOnLuminance(src) { lChannel, dstChannel ->
            clahe.apply(lChannel, dstChannel)
        }
    }

    private fun applyHistogramEqualization(src: Mat): Mat {
        return applyOnLuminance(src) { lChannel, dstChannel ->
            Imgproc.equalizeHist(lChannel, dstChannel)
        }
    }

    /**
     * Runs a single-channel luminance enhancement (CLAHE or equalizeHist) safely
     * on 1-channel GRAY, 3-channel RGB, or 4-channel RGBA matrices.
     */
    private fun applyOnLuminance(src: Mat, transform: (Mat, Mat) -> Unit): Mat {
        if (src.channels() == 1) {
            return Mat().also { dst -> transform(src, dst) }
        }

        val hadAlpha = src.channels() == 4
        val rgb = if (hadAlpha) {
            Mat().also { Imgproc.cvtColor(src, it, Imgproc.COLOR_RGBA2RGB) }
        } else {
            src.clone()
        }

        val lab = Mat()
        val channels = ArrayList<Mat>(3)
        return try {
            Imgproc.cvtColor(rgb, lab, Imgproc.COLOR_RGB2Lab)
            Core.split(lab, channels)
            Mat().use { enhancedL ->
                transform(channels[0], enhancedL)
                enhancedL.copyTo(channels[0])
            }
            Core.merge(channels, lab)
            Mat().use { enhancedRgb ->
                Imgproc.cvtColor(lab, enhancedRgb, Imgproc.COLOR_Lab2RGB)
                if (hadAlpha) {
                    Mat().also { enhancedRgba ->
                        Imgproc.cvtColor(enhancedRgb, enhancedRgba, Imgproc.COLOR_RGB2RGBA)
                    }
                } else {
                    enhancedRgb.clone()
                }
            }
        } finally {
            channels.releaseAll()
            lab.release()
            rgb.release()
        }
    }

    companion object {
        private const val TAG = "ImageFilterProcessor"
    }
}
