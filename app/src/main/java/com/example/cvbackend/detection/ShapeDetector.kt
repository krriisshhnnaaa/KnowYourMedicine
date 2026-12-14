package com.example.cvbackend.detection

import com.example.cvbackend.core.CvLogger
import com.example.cvbackend.core.LogcatCvLogger
import com.example.cvbackend.models.ContourInfo
import com.example.cvbackend.models.DetectedShape
import com.example.cvbackend.models.EdgeDetectionConfig
import com.example.cvbackend.models.ShapeType
import org.opencv.core.Mat
import kotlin.math.abs

/**
 * Classifies geometric shapes from extracted contours.
 */
class ShapeDetector(
    private val edgeAnalyzer: EdgeAndContourAnalyzer = EdgeAndContourAnalyzer(),
    private val logger: CvLogger = LogcatCvLogger()
) {

    /**
     * Runs edge/contour analysis on [sourceMat] and classifies each contour into a [DetectedShape].
     */
    fun detectShapes(
        sourceMat: Mat,
        config: EdgeDetectionConfig = EdgeDetectionConfig()
    ): List<DetectedShape> {
        val shapes = edgeAnalyzer.analyze(sourceMat, config.copy(extractContours = true)).use { output ->
            output.contours.map(::classifyContour)
        }
        logger.d(TAG, "Detected ${shapes.size} geometric shapes")
        return shapes
    }

    /**
     * Pure-Kotlin shape classification from a [ContourInfo] descriptor.
     */
    fun classifyContour(contour: ContourInfo): DetectedShape {
        val vertices = contour.verticesCount
        val (shapeType, confidence) = when {
            vertices == 3 -> ShapeType.TRIANGLE to 0.90
            vertices == 4 -> {
                val ratioDiff = abs(1.0 - contour.aspectRatio)
                if (ratioDiff <= SQUARE_ASPECT_TOLERANCE) {
                    ShapeType.SQUARE to (0.95 - ratioDiff).coerceIn(0.70, 0.98)
                } else {
                    ShapeType.RECTANGLE to 0.88
                }
            }
            vertices == 5 -> ShapeType.PENTAGON to 0.85
            vertices == 6 -> ShapeType.HEXAGON to 0.85
            vertices > 6 && contour.circularity >= CIRCLE_CIRCULARITY_THRESHOLD -> {
                ShapeType.CIRCLE to contour.circularity.coerceIn(0.75, 0.99)
            }
            vertices > 6 -> ShapeType.POLYGON to 0.70
            else -> ShapeType.UNKNOWN to 0.30
        }

        return DetectedShape(
            shapeType = shapeType,
            contour = contour,
            confidence = confidence
        )
    }

    companion object {
        private const val TAG = "ShapeDetector"
        private const val SQUARE_ASPECT_TOLERANCE = 0.15
        private const val CIRCLE_CIRCULARITY_THRESHOLD = 0.78
    }
}
