package com.example.cvbackend.models

import com.example.cvbackend.core.InvalidConfigurationException

/**
 * Axis-aligned bounding rectangle in image pixel coordinates.
 */
data class BoundingBox(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int
) {
    val centerX: Double get() = x + width / 2.0
    val centerY: Double get() = y + height / 2.0
    val area: Int get() = width * height
}

/**
 * Geometric summary of an extracted contour.
 */
data class ContourInfo(
    val area: Double,
    val perimeter: Double,
    val boundingBox: BoundingBox,
    val verticesCount: Int,
    val circularity: Double,
    val aspectRatio: Double
)

/**
 * Edge detection and contour extraction configuration.
 */
data class EdgeDetectionConfig(
    val cannyThreshold1: Double = 50.0,
    val cannyThreshold2: Double = 150.0,
    val apertureSize: Int = 3,
    val l2Gradient: Boolean = false,
    val extractContours: Boolean = true,
    val minContourArea: Double = 100.0,
    val approximationEpsilonFactor: Double = 0.02
) {
    fun validate() {
        if (cannyThreshold1 < 0.0 || cannyThreshold2 < 0.0) {
            throw InvalidConfigurationException("Canny thresholds must be >= 0", "EdgeDetection")
        }
        if (apertureSize !in listOf(3, 5, 7)) {
            throw InvalidConfigurationException("Canny apertureSize must be 3, 5, or 7, got $apertureSize", "EdgeDetection")
        }
        if (minContourArea < 0.0) {
            throw InvalidConfigurationException("minContourArea must be >= 0, got $minContourArea", "EdgeDetection")
        }
        if (approximationEpsilonFactor <= 0.0 || approximationEpsilonFactor >= 1.0) {
            throw InvalidConfigurationException(
                "approximationEpsilonFactor must be in (0.0, 1.0), got $approximationEpsilonFactor",
                "EdgeDetection"
            )
        }
    }
}

/**
 * Geometric shape classes recognized by [com.example.cvbackend.detection.ShapeDetector].
 */
enum class ShapeType {
    TRIANGLE,
    SQUARE,
    RECTANGLE,
    PENTAGON,
    HEXAGON,
    CIRCLE,
    POLYGON,
    UNKNOWN
}

/**
 * Detected geometric shape with contour metrics and heuristic confidence.
 */
data class DetectedShape(
    val shapeType: ShapeType,
    val contour: ContourInfo,
    val confidence: Double
)

/**
 * Detected object from Haar/LBP cascade or template matching.
 */
data class DetectedObject(
    val label: String,
    val boundingBox: BoundingBox,
    val confidence: Double
)

/**
 * Configuration for Haar/LBP Cascade object detection.
 */
data class CascadeDetectionConfig(
    val label: String = "object",
    val scaleFactor: Double = 1.1,
    val minNeighbors: Int = 3,
    val minWidth: Int = 24,
    val minHeight: Int = 24
) {
    fun validate() {
        if (scaleFactor <= 1.0) {
            throw InvalidConfigurationException("Cascade scaleFactor must be > 1.0, got $scaleFactor", "ObjectDetection")
        }
        if (minNeighbors < 0) {
            throw InvalidConfigurationException("Cascade minNeighbors must be >= 0, got $minNeighbors", "ObjectDetection")
        }
        if (minWidth <= 0 || minHeight <= 0) {
            throw InvalidConfigurationException("Cascade minWidth and minHeight must be > 0", "ObjectDetection")
        }
    }
}
