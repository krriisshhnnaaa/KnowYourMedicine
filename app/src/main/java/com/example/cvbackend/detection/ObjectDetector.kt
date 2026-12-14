package com.example.cvbackend.detection

import com.example.cvbackend.core.CvLogger
import com.example.cvbackend.core.ImageProcessingException
import com.example.cvbackend.core.InvalidConfigurationException
import com.example.cvbackend.core.LogcatCvLogger
import com.example.cvbackend.models.BoundingBox
import com.example.cvbackend.models.CascadeDetectionConfig
import com.example.cvbackend.models.DetectedObject
import com.example.cvbackend.utils.ImageValidator
import com.example.cvbackend.utils.use
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfRect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.objdetect.CascadeClassifier
import java.io.File

/**
 * On-device object detection utilities powered by OpenCV Haar/LBP [CascadeClassifier]
 * and normalized template matching.
 */
class ObjectDetector(
    private val logger: CvLogger = LogcatCvLogger()
) {

    /**
     * Detects objects in [sourceMat] using a local OpenCV cascade XML file at [cascadeFilePath].
     */
    fun detectWithCascade(
        sourceMat: Mat,
        cascadeFilePath: String,
        config: CascadeDetectionConfig = CascadeDetectionConfig()
    ): List<DetectedObject> {
        ImageValidator.validateMat(sourceMat, "CascadeSource")
        config.validate()

        val cascadeFile = File(cascadeFilePath)
        if (!cascadeFile.exists() || !cascadeFile.isFile) {
            throw InvalidConfigurationException(
                message = "Cascade XML file does not exist: $cascadeFilePath",
                stage = "ObjectDetection"
            )
        }

        val classifier = CascadeClassifier(cascadeFile.absolutePath)
        if (classifier.empty()) {
            throw ImageProcessingException(
                message = "Failed to load CascadeClassifier from: $cascadeFilePath",
                stage = "ObjectDetection"
            )
        }

        val grayMat = toEqualizedGray(sourceMat)
        val detections = MatOfRect()
        return try {
            classifier.detectMultiScale(
                grayMat,
                detections,
                config.scaleFactor,
                config.minNeighbors,
                0,
                Size(config.minWidth.toDouble(), config.minHeight.toDouble()),
                Size()
            )
            val rects = detections.toArray()
            logger.d(TAG, "Cascade '${config.label}' detected ${rects.size} objects")
            rects.map { rect ->
                DetectedObject(
                    label = config.label,
                    boundingBox = BoundingBox(rect.x, rect.y, rect.width, rect.height),
                    confidence = 1.0
                )
            }
        } catch (t: Throwable) {
            if (t is ImageProcessingException) throw t
            throw ImageProcessingException(
                message = "Cascade object detection failed: ${t.message}",
                stage = "ObjectDetection",
                cause = t
            )
        } finally {
            detections.release()
            grayMat.release()
        }
    }

    /**
     * Finds the best match of [templateMat] inside [sourceMat] using normalized cross-correlation
     * (`Imgproc.TM_CCOEFF_NORMED`). Returns an empty list if score < [minConfidence].
     */
    fun detectByTemplate(
        sourceMat: Mat,
        templateMat: Mat,
        label: String = "template",
        minConfidence: Double = 0.8
    ): List<DetectedObject> {
        ImageValidator.validateMat(sourceMat, "TemplateSource")
        ImageValidator.validateMat(templateMat, "TemplateMat")
        if (minConfidence < 0.0 || minConfidence > 1.0) {
            throw InvalidConfigurationException("minConfidence must be in [0.0, 1.0], got $minConfidence", "ObjectDetection")
        }
        if (templateMat.cols() > sourceMat.cols() || templateMat.rows() > sourceMat.rows()) {
            throw InvalidConfigurationException(
                "Template (${templateMat.cols()}x${templateMat.rows()}) must not exceed source (${sourceMat.cols()}x${sourceMat.rows()})",
                "ObjectDetection"
            )
        }

        return Mat().use { srcGray ->
            convertToGray(sourceMat, srcGray)
            Mat().use { tplGray ->
                convertToGray(templateMat, tplGray)
                Mat().use { result ->
                    Imgproc.matchTemplate(srcGray, tplGray, result, Imgproc.TM_CCOEFF_NORMED)
                    val mmr = Core.minMaxLoc(result)
                    if (mmr.maxVal >= minConfidence) {
                        val loc = mmr.maxLoc
                        listOf(
                            DetectedObject(
                                label = label,
                                boundingBox = BoundingBox(
                                    x = loc.x.toInt(),
                                    y = loc.y.toInt(),
                                    width = tplGray.cols(),
                                    height = tplGray.rows()
                                ),
                                confidence = mmr.maxVal
                            )
                        )
                    } else {
                        emptyList()
                    }
                }
            }
        }
    }

    private fun toEqualizedGray(src: Mat): Mat {
        val gray = Mat()
        convertToGray(src, gray)
        Imgproc.equalizeHist(gray, gray)
        return gray
    }

    private fun convertToGray(src: Mat, dst: Mat) {
        when (src.channels()) {
            1 -> src.copyTo(dst)
            3 -> Imgproc.cvtColor(src, dst, Imgproc.COLOR_RGB2GRAY)
            4 -> Imgproc.cvtColor(src, dst, Imgproc.COLOR_RGBA2GRAY)
            else -> throw ImageProcessingException(
                message = "Unsupported channel count for object detection: ${src.channels()}",
                stage = "ObjectDetection"
            )
        }
    }

    companion object {
        private const val TAG = "ObjectDetector"
    }
}
