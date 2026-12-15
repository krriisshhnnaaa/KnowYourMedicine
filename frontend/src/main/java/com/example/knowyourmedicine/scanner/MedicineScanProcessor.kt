package com.example.knowyourmedicine.scanner

import android.graphics.Bitmap
import com.example.cvbackend.models.ColorSpace
import com.example.cvbackend.models.CvResult
import com.example.cvbackend.models.EdgeDetectionConfig
import com.example.cvbackend.models.FilterOperation
import com.example.cvbackend.models.PipelineRequest
import com.example.cvbackend.models.PreprocessingConfig
import com.example.cvbackend.models.SegmentationConfig
import com.example.cvbackend.models.ThresholdMethod
import com.example.cvbackend.opencv.OpenCvManager
import com.example.cvbackend.processing.ImageProcessingService

/**
 * Coordinates the `:app` OpenCV [ImageProcessingService], on-device OCR, and
 * [DrugInferenceEngine] to identify drugs from the back of a medicine package.
 */
class MedicineScanProcessor(
    private val openCvManager: OpenCvManager = OpenCvManager.getInstance(),
    private val imageProcessingService: ImageProcessingService = ImageProcessingService(openCvManager),
    private val textRecognizer: TextRecognizerAdapter = MlKitTextRecognizerAdapter(),
    private val drugInferenceEngine: DrugInferenceEngine = DrugInferenceEngine()
) {

    /**
     * Runs OpenCV preprocessing, CLAHE contrast enhancement, bilateral denoising,
     * sharpening, Canny edge detection, and adaptive Gaussian segmentation on [bitmap],
     * then extracts text and infers active drug ingredients.
     */
    suspend fun scanMedicineBack(bitmap: Bitmap): Result<MedicineScanResult> {
        val initResult = openCvManager.initialize()
        if (initResult is CvResult.Error) {
            return Result.failure(
                IllegalStateException("OpenCV initialization failed: ${initResult.message}", initResult.cause)
            )
        }

        val request = PipelineRequest(
            inputBitmap = bitmap,
            preprocessingConfig = PreprocessingConfig(
                targetWidth = 1600,
                targetHeight = 1600,
                maintainAspectRatio = true,
                targetColorSpace = ColorSpace.RGBA,
                denoiseKernelSize = 3
            ),
            filters = listOf(
                FilterOperation.Clahe(clipLimit = 2.5, tileGridSize = 8),
                FilterOperation.BilateralFilter(diameter = 7, sigmaColor = 50.0, sigmaSpace = 50.0),
                FilterOperation.Sharpen(strength = 1.2)
            ),
            edgeDetectionConfig = EdgeDetectionConfig(
                cannyThreshold1 = 50.0,
                cannyThreshold2 = 150.0,
                extractContours = true,
                minContourArea = 150.0
            ),
            detectShapes = false,
            segmentationConfig = SegmentationConfig(
                method = ThresholdMethod.ADAPTIVE_GAUSSIAN,
                adaptiveBlockSize = 15,
                adaptiveC = 8.0,
                applyMorphologyCleanup = true,
                minRegionArea = 80.0
            ),
            returnProcessedBitmap = true,
            returnEdgeBitmap = true
        )

        return when (val pipelineResult = imageProcessingService.processPipeline(request)) {
            is CvResult.Error -> Result.failure(
                IllegalStateException("OpenCV processing failed at ${pipelineResult.stage}: ${pipelineResult.message}", pipelineResult.cause)
            )
            is CvResult.Success -> {
                val response = pipelineResult.data
                val enhancedBitmap = response.processedBitmap ?: bitmap

                val primaryLines = runCatching {
                    textRecognizer.recognizeTextLines(enhancedBitmap)
                }.getOrDefault(emptyList())

                // Fallback pass on original bitmap if OpenCV-enhanced image produced sparse lines
                // (e.g., inverted foil glare), merging unique lines.
                val mergedLines = if (primaryLines.size < 3 && enhancedBitmap !== bitmap) {
                    val originalLines = runCatching {
                        textRecognizer.recognizeTextLines(bitmap)
                    }.getOrDefault(emptyList())
                    (primaryLines + originalLines).distinct()
                } else {
                    primaryLines
                }

                val inferredDrugs = drugInferenceEngine.inferDrugs(mergedLines)

                Result.success(
                    MedicineScanResult(
                        originalBitmap = bitmap,
                        enhancedBitmap = response.processedBitmap,
                        edgeBitmap = response.edgeBitmap,
                        maskBitmap = response.segmentation?.maskBitmap,
                        inferredDrugs = inferredDrugs,
                        extractedText = mergedLines.joinToString(separator = "\n"),
                        detectedRegionCount = response.segmentation?.regionCount ?: 0,
                        detectedContourCount = response.contours.size,
                        processingTimeMs = pipelineResult.metadata.durationMs,
                        appliedStages = pipelineResult.metadata.appliedStages
                    )
                )
            }
        }
    }
}
