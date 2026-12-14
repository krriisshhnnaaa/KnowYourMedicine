package com.example.cvbackend.detection

import com.example.cvbackend.core.CvLogger
import com.example.cvbackend.core.ImageProcessingException
import com.example.cvbackend.core.LogcatCvLogger
import com.example.cvbackend.models.BoundingBox
import com.example.cvbackend.models.ContourInfo
import com.example.cvbackend.models.EdgeDetectionConfig
import com.example.cvbackend.utils.ImageValidator
import com.example.cvbackend.utils.releaseAll
import com.example.cvbackend.utils.use
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.imgproc.Imgproc
import kotlin.math.PI

/**
 * Result of [EdgeAndContourAnalyzer.analyze].
 * Callers must release [edgeMat] when no longer needed (or use [use]).
 */
class EdgeAnalysisOutput(
    val edgeMat: Mat,
    val contours: List<ContourInfo>
) : AutoCloseable {
    override fun close() {
        edgeMat.release()
    }
}

/**
 * Performs Canny edge detection and geometric contour extraction.
 */
class EdgeAndContourAnalyzer(
    private val logger: CvLogger = LogcatCvLogger()
) {

    /**
     * Detects edges in [sourceMat] and optionally extracts filtered contours.
     *
     * @return [EdgeAnalysisOutput] containing the binary edge [Mat] (caller-owned) and [ContourInfo] list.
     */
    fun analyze(
        sourceMat: Mat,
        config: EdgeDetectionConfig = EdgeDetectionConfig()
    ): EdgeAnalysisOutput {
        ImageValidator.validateMat(sourceMat, "EdgeSource")
        config.validate()

        val grayMat = toGrayscaleIfNeeded(sourceMat)
        val edgeMat = Mat()
        val rawContours = mutableListOf<MatOfPoint>()

        return try {
            Imgproc.Canny(
                grayMat,
                edgeMat,
                config.cannyThreshold1,
                config.cannyThreshold2,
                config.apertureSize,
                config.l2Gradient
            )

            val contourInfos = if (config.extractContours) {
                Mat().use { hierarchy ->
                    Imgproc.findContours(
                        edgeMat.clone(),
                        rawContours,
                        hierarchy,
                        Imgproc.RETR_EXTERNAL,
                        Imgproc.CHAIN_APPROX_SIMPLE
                    )
                }
                extractContourMetrics(rawContours, config)
            } else {
                emptyList()
            }

            logger.d(TAG, "Canny edge analysis complete: ${contourInfos.size} contours >= ${config.minContourArea}px^2")
            EdgeAnalysisOutput(edgeMat = edgeMat, contours = contourInfos)
        } catch (t: Throwable) {
            edgeMat.release()
            if (t is ImageProcessingException) throw t
            throw ImageProcessingException(
                message = "Edge and contour analysis failed: ${t.message}",
                stage = "EdgeDetection",
                cause = t
            )
        } finally {
            rawContours.releaseAll()
            grayMat.release()
        }
    }

    private fun extractContourMetrics(
        rawContours: List<MatOfPoint>,
        config: EdgeDetectionConfig
    ): List<ContourInfo> {
        val result = ArrayList<ContourInfo>(rawContours.size)
        for (contour in rawContours) {
            val area = Imgproc.contourArea(contour)
            if (area < config.minContourArea) continue

            val rect = Imgproc.boundingRect(contour)
            val boundingBox = BoundingBox(rect.x, rect.y, rect.width, rect.height)
            val aspectRatio = if (rect.height > 0) rect.width.toDouble() / rect.height else 0.0

            val (perimeter, verticesCount) = MatOfPoint2f(*contour.toArray()).use { curve ->
                val peri = Imgproc.arcLength(curve, true)
                MatOfPoint2f().use { approx ->
                    Imgproc.approxPolyDP(curve, approx, config.approximationEpsilonFactor * peri, true)
                    peri to approx.rows()
                }
            }

            val circularity = if (perimeter > 0.0) {
                (4.0 * PI * area) / (perimeter * perimeter)
            } else {
                0.0
            }

            result.add(
                ContourInfo(
                    area = area,
                    perimeter = perimeter,
                    boundingBox = boundingBox,
                    verticesCount = verticesCount,
                    circularity = circularity.coerceIn(0.0, 1.0),
                    aspectRatio = aspectRatio
                )
            )
        }
        return result
    }

    private fun toGrayscaleIfNeeded(src: Mat): Mat {
        return when (src.channels()) {
            1 -> src.clone()
            3 -> Mat().also { Imgproc.cvtColor(src, it, Imgproc.COLOR_RGB2GRAY) }
            4 -> Mat().also { Imgproc.cvtColor(src, it, Imgproc.COLOR_RGBA2GRAY) }
            else -> throw ImageProcessingException(
                message = "Unsupported channel count for edge detection: ${src.channels()}",
                stage = "EdgeDetection"
            )
        }
    }

    companion object {
        private const val TAG = "EdgeAndContourAnalyzer"
    }
}
