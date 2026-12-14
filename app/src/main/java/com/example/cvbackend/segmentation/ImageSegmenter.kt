package com.example.cvbackend.segmentation

import com.example.cvbackend.core.CvLogger
import com.example.cvbackend.core.ImageProcessingException
import com.example.cvbackend.core.LogcatCvLogger
import com.example.cvbackend.models.BoundingBox
import com.example.cvbackend.models.SegmentationConfig
import com.example.cvbackend.models.SegmentationRegion
import com.example.cvbackend.models.ThresholdMethod
import com.example.cvbackend.utils.ImageValidator
import com.example.cvbackend.utils.use
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Output of [ImageSegmenter.segment].
 * Callers must release [maskMat] when done (or wrap in `.use { ... }`).
 */
class SegmentationOutput(
    val maskMat: Mat,
    val regions: List<SegmentationRegion>,
    val foregroundRatio: Double
) : AutoCloseable {
    override fun close() {
        maskMat.release()
    }
}

/**
 * Performs local image thresholding, morphological cleanup, and connected-component
 * region segmentation.
 */
class ImageSegmenter(
    private val logger: CvLogger = LogcatCvLogger()
) {

    /**
     * Segments [sourceMat] into foreground regions according to [config].
     */
    fun segment(
        sourceMat: Mat,
        config: SegmentationConfig = SegmentationConfig()
    ): SegmentationOutput {
        ImageValidator.validateMat(sourceMat, "SegmentationSource")
        config.validate()

        val grayMat = toGrayscale(sourceMat)
        val maskMat = Mat()

        return try {
            when (config.method) {
                ThresholdMethod.BINARY -> Imgproc.threshold(
                    grayMat, maskMat, config.thresholdValue, config.maxValue, Imgproc.THRESH_BINARY
                )
                ThresholdMethod.BINARY_INV -> Imgproc.threshold(
                    grayMat, maskMat, config.thresholdValue, config.maxValue, Imgproc.THRESH_BINARY_INV
                )
                ThresholdMethod.OTSU -> Imgproc.threshold(
                    grayMat, maskMat, 0.0, config.maxValue, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU
                )
                ThresholdMethod.ADAPTIVE_MEAN -> Imgproc.adaptiveThreshold(
                    grayMat, maskMat, config.maxValue,
                    Imgproc.ADAPTIVE_THRESH_MEAN_C, Imgproc.THRESH_BINARY,
                    config.adaptiveBlockSize, config.adaptiveC
                )
                ThresholdMethod.ADAPTIVE_GAUSSIAN -> Imgproc.adaptiveThreshold(
                    grayMat, maskMat, config.maxValue,
                    Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY,
                    config.adaptiveBlockSize, config.adaptiveC
                )
            }

            if (config.applyMorphologyCleanup) {
                Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0)).use { kernel ->
                    Imgproc.morphologyEx(maskMat, maskMat, Imgproc.MORPH_OPEN, kernel)
                    Imgproc.morphologyEx(maskMat, maskMat, Imgproc.MORPH_CLOSE, kernel)
                }
            }

            val regions = extractConnectedRegions(maskMat, config.minRegionArea)
            val totalPixels = maskMat.rows().toDouble() * maskMat.cols().toDouble()
            val foregroundPixels = Core.countNonZero(maskMat).toDouble()
            val foregroundRatio = if (totalPixels > 0.0) (foregroundPixels / totalPixels).coerceIn(0.0, 1.0) else 0.0

            logger.d(TAG, "Segmentation (${config.method}) found ${regions.size} regions, fgRatio=$foregroundRatio")
            SegmentationOutput(
                maskMat = maskMat,
                regions = regions,
                foregroundRatio = foregroundRatio
            )
        } catch (t: Throwable) {
            maskMat.release()
            if (t is ImageProcessingException) throw t
            throw ImageProcessingException(
                message = "Image segmentation failed: ${t.message}",
                stage = "Segmentation",
                cause = t
            )
        } finally {
            grayMat.release()
        }
    }

    private fun extractConnectedRegions(maskMat: Mat, minRegionArea: Double): List<SegmentationRegion> {
        val labels = Mat()
        val stats = Mat()
        val centroids = Mat()
        return try {
            val count = Imgproc.connectedComponentsWithStats(maskMat, labels, stats, centroids)
            val regions = ArrayList<SegmentationRegion>(maxOf(0, count - 1))
            // Label 0 is always background
            for (labelId in 1 until count) {
                val area = stats.get(labelId, Imgproc.CC_STAT_AREA)[0]
                if (area < minRegionArea) continue

                val x = stats.get(labelId, Imgproc.CC_STAT_LEFT)[0].toInt()
                val y = stats.get(labelId, Imgproc.CC_STAT_TOP)[0].toInt()
                val w = stats.get(labelId, Imgproc.CC_STAT_WIDTH)[0].toInt()
                val h = stats.get(labelId, Imgproc.CC_STAT_HEIGHT)[0].toInt()
                val cx = centroids.get(labelId, 0)[0]
                val cy = centroids.get(labelId, 1)[0]

                regions.add(
                    SegmentationRegion(
                        regionId = labelId,
                        area = area,
                        boundingBox = BoundingBox(x, y, w, h),
                        centroidX = cx,
                        centroidY = cy
                    )
                )
            }
            regions
        } finally {
            labels.release()
            stats.release()
            centroids.release()
        }
    }

    private fun toGrayscale(src: Mat): Mat {
        return when (src.channels()) {
            1 -> src.clone()
            3 -> Mat().also { Imgproc.cvtColor(src, it, Imgproc.COLOR_RGB2GRAY) }
            4 -> Mat().also { Imgproc.cvtColor(src, it, Imgproc.COLOR_RGBA2GRAY) }
            else -> throw ImageProcessingException(
                message = "Unsupported channel count for segmentation: ${src.channels()}",
                stage = "Segmentation"
            )
        }
    }

    companion object {
        private const val TAG = "ImageSegmenter"
    }
}
