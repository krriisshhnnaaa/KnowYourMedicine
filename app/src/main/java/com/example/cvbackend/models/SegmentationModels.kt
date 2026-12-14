package com.example.cvbackend.models

import android.graphics.Bitmap
import com.example.cvbackend.core.InvalidConfigurationException

/**
 * Supported thresholding & foreground segmentation algorithms.
 */
enum class ThresholdMethod {
    BINARY,
    BINARY_INV,
    OTSU,
    ADAPTIVE_MEAN,
    ADAPTIVE_GAUSSIAN
}

/**
 * Configuration for image segmentation operations.
 */
data class SegmentationConfig(
    val method: ThresholdMethod = ThresholdMethod.OTSU,
    val thresholdValue: Double = 127.0,
    val maxValue: Double = 255.0,
    val adaptiveBlockSize: Int = 11,
    val adaptiveC: Double = 2.0,
    val applyMorphologyCleanup: Boolean = true,
    val minRegionArea: Double = 50.0
) {
    fun validate() {
        if (thresholdValue < 0.0 || thresholdValue > 255.0) {
            throw InvalidConfigurationException("thresholdValue must be in [0, 255], got $thresholdValue", "Segmentation")
        }
        if (maxValue <= 0.0 || maxValue > 255.0) {
            throw InvalidConfigurationException("maxValue must be in (0, 255], got $maxValue", "Segmentation")
        }
        if (adaptiveBlockSize < 3 || adaptiveBlockSize % 2 == 0) {
            throw InvalidConfigurationException("adaptiveBlockSize must be odd >= 3, got $adaptiveBlockSize", "Segmentation")
        }
        if (minRegionArea < 0.0) {
            throw InvalidConfigurationException("minRegionArea must be >= 0, got $minRegionArea", "Segmentation")
        }
    }
}

/**
 * A connected foreground region discovered during segmentation.
 */
data class SegmentationRegion(
    val regionId: Int,
    val area: Double,
    val boundingBox: BoundingBox,
    val centroidX: Double,
    val centroidY: Double
)

/**
 * Output of a segmentation pass.
 */
data class SegmentationResult(
    val maskBitmap: Bitmap?,
    val regionCount: Int,
    val regions: List<SegmentationRegion>,
    val foregroundRatio: Double
)
