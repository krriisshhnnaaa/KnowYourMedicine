package com.example.cvbackend.processing

import android.graphics.Bitmap
import com.example.cvbackend.core.CvLogger
import com.example.cvbackend.core.DefaultDispatcherProvider
import com.example.cvbackend.core.DispatcherProvider
import com.example.cvbackend.core.LogcatCvLogger
import com.example.cvbackend.detection.EdgeAndContourAnalyzer
import com.example.cvbackend.detection.ObjectDetector
import com.example.cvbackend.detection.ShapeDetector
import com.example.cvbackend.models.CascadeDetectionConfig
import com.example.cvbackend.models.ColorSpace
import com.example.cvbackend.models.ContourInfo
import com.example.cvbackend.models.CvResult
import com.example.cvbackend.models.DetectedObject
import com.example.cvbackend.models.DetectedShape
import com.example.cvbackend.models.EdgeDetectionConfig
import com.example.cvbackend.models.FilterOperation
import com.example.cvbackend.models.PipelineRequest
import com.example.cvbackend.models.PipelineResponse
import com.example.cvbackend.models.PreprocessingConfig
import com.example.cvbackend.models.ProcessingMetadata
import com.example.cvbackend.models.SegmentationConfig
import com.example.cvbackend.models.SegmentationResult
import com.example.cvbackend.opencv.OpenCvManager
import com.example.cvbackend.preprocessing.ImageFilterProcessor
import com.example.cvbackend.preprocessing.ImagePreprocessor
import com.example.cvbackend.segmentation.ImageSegmenter
import com.example.cvbackend.utils.BitmapMatConverter
import com.example.cvbackend.utils.ImageValidator
import com.example.cvbackend.utils.use
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.opencv.core.Mat

/**
 * High-level, coroutine-first computer vision service coordinating OpenCV lifecycle checks,
 * input validation, preprocessing, filtering, edge/contour/shape/object detection,
 * segmentation, and deterministic native memory cleanup.
 *
 * All heavy operations execute on [DispatcherProvider.default] so the Android main thread
 * is never blocked.
 */
class ImageProcessingService(
    private val openCvManager: OpenCvManager = OpenCvManager.getInstance(),
    private val preprocessor: ImagePreprocessor = ImagePreprocessor(),
    private val filterProcessor: ImageFilterProcessor = ImageFilterProcessor(),
    private val edgeAnalyzer: EdgeAndContourAnalyzer = EdgeAndContourAnalyzer(),
    private val shapeDetector: ShapeDetector = ShapeDetector(edgeAnalyzer),
    private val objectDetector: ObjectDetector = ObjectDetector(),
    private val segmenter: ImageSegmenter = ImageSegmenter(),
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider,
    private val logger: CvLogger = LogcatCvLogger()
) {

    /**
     * Executes a configurable multi-stage computer vision pipeline on [PipelineRequest.inputBitmap].
     */
    suspend fun processPipeline(request: PipelineRequest): CvResult<PipelineResponse> =
        executeSafely(bitmap = request.inputBitmap, defaultStage = "Pipeline") { inputBitmap ->
            request.preprocessingConfig?.validate()
            request.filters.forEach { it.validate() }
            request.edgeDetectionConfig?.validate()
            request.segmentationConfig?.validate()

            val totalStart = System.currentTimeMillis()
            val stageTimings = linkedMapOf<String, Long>()
            val appliedStages = mutableListOf<String>()

            var workingMat: Mat = BitmapMatConverter.bitmapToMat(inputBitmap, ColorSpace.RGBA)
            var currentColorSpace = ColorSpace.RGBA

            try {
                // Stage 1: Preprocessing
                request.preprocessingConfig?.let { prepConfig ->
                    val t0 = System.currentTimeMillis()
                    val preprocessed = preprocessor.preprocess(workingMat, prepConfig, currentColorSpace)
                    workingMat.release()
                    workingMat = preprocessed
                    currentColorSpace = prepConfig.targetColorSpace
                    stageTimings["Preprocessing"] = System.currentTimeMillis() - t0
                    appliedStages.add("Preprocessing")
                }

                // Stage 2: Filtering & Enhancement
                if (request.filters.isNotEmpty()) {
                    val t0 = System.currentTimeMillis()
                    val filtered = filterProcessor.applyFilters(workingMat, request.filters)
                    workingMat.release()
                    workingMat = filtered
                    stageTimings["Filtering"] = System.currentTimeMillis() - t0
                    appliedStages.add("Filtering(${request.filters.size})")
                }

                // Stage 3: Edge Detection & Contour Analysis (+ optional Shape Classification)
                var contours: List<ContourInfo> = emptyList()
                var shapes: List<DetectedShape> = emptyList()
                var edgeBitmap: Bitmap? = null

                val effectiveEdgeConfig = request.edgeDetectionConfig
                    ?: if (request.detectShapes) EdgeDetectionConfig() else null

                if (effectiveEdgeConfig != null) {
                    val t0 = System.currentTimeMillis()
                    val configWithContours = if (request.detectShapes) {
                        effectiveEdgeConfig.copy(extractContours = true)
                    } else {
                        effectiveEdgeConfig
                    }
                    edgeAnalyzer.analyze(workingMat, configWithContours).use { edgeOutput ->
                        contours = edgeOutput.contours
                        if (request.returnEdgeBitmap) {
                            edgeBitmap = BitmapMatConverter.matToBitmap(edgeOutput.edgeMat, ColorSpace.GRAY)
                        }
                    }
                    stageTimings["EdgeDetection"] = System.currentTimeMillis() - t0
                    appliedStages.add("EdgeDetection")

                    if (request.detectShapes) {
                        val tShape = System.currentTimeMillis()
                        shapes = contours.map { shapeDetector.classifyContour(it) }
                        stageTimings["ShapeDetection"] = System.currentTimeMillis() - tShape
                        appliedStages.add("ShapeDetection")
                    }
                }

                // Stage 4: Segmentation
                var segmentationResult: SegmentationResult? = null
                request.segmentationConfig?.let { segConfig ->
                    val t0 = System.currentTimeMillis()
                    segmenter.segment(workingMat, segConfig).use { segOutput ->
                        val maskBitmap = BitmapMatConverter.matToBitmap(segOutput.maskMat, ColorSpace.GRAY)
                        segmentationResult = SegmentationResult(
                            maskBitmap = maskBitmap,
                            regionCount = segOutput.regions.size,
                            regions = segOutput.regions,
                            foregroundRatio = segOutput.foregroundRatio
                        )
                    }
                    stageTimings["Segmentation"] = System.currentTimeMillis() - t0
                    appliedStages.add("Segmentation")
                }

                // Stage 5: Optional processed bitmap export
                val processedBitmap = if (request.returnProcessedBitmap) {
                    BitmapMatConverter.matToBitmap(workingMat, currentColorSpace)
                } else {
                    null
                }

                val outW = workingMat.cols()
                val outH = workingMat.rows()
                val totalDuration = System.currentTimeMillis() - totalStart

                CvResult.Success(
                    data = PipelineResponse(
                        processedBitmap = processedBitmap,
                        edgeBitmap = edgeBitmap,
                        contours = contours,
                        shapes = shapes,
                        segmentation = segmentationResult,
                        stageTimingsMs = stageTimings
                    ),
                    metadata = ProcessingMetadata(
                        durationMs = totalDuration,
                        inputWidth = inputBitmap.width,
                        inputHeight = inputBitmap.height,
                        outputWidth = outW,
                        outputHeight = outH,
                        appliedStages = appliedStages
                    )
                )
            } finally {
                workingMat.release()
            }
        }

    /**
     * Runs only the preprocessing stage and returns the resulting [Bitmap].
     */
    suspend fun preprocess(bitmap: Bitmap, config: PreprocessingConfig): CvResult<Bitmap> =
        executeSafely(bitmap, "Preprocessing") { validBitmap ->
            config.validate()
            val t0 = System.currentTimeMillis()
            BitmapMatConverter.bitmapToMat(validBitmap, ColorSpace.RGBA).use { src ->
                preprocessor.preprocess(src, config, ColorSpace.RGBA).use { dst ->
                    val outBitmap = BitmapMatConverter.matToBitmap(dst, config.targetColorSpace)
                    CvResult.Success(
                        data = outBitmap,
                        metadata = ProcessingMetadata(
                            durationMs = System.currentTimeMillis() - t0,
                            inputWidth = validBitmap.width,
                            inputHeight = validBitmap.height,
                            outputWidth = outBitmap.width,
                            outputHeight = outBitmap.height,
                            appliedStages = listOf("Preprocessing")
                        )
                    )
                }
            }
        }

    /**
     * Applies one or more [FilterOperation]s to [bitmap] and returns the enhanced [Bitmap].
     */
    suspend fun applyFilters(bitmap: Bitmap, filters: List<FilterOperation>): CvResult<Bitmap> =
        executeSafely(bitmap, "Filtering") { validBitmap ->
            filters.forEach { it.validate() }
            val t0 = System.currentTimeMillis()
            BitmapMatConverter.bitmapToMat(validBitmap, ColorSpace.RGBA).use { src ->
                filterProcessor.applyFilters(src, filters).use { dst ->
                    val outBitmap = BitmapMatConverter.matToBitmap(dst, ColorSpace.RGBA)
                    CvResult.Success(
                        data = outBitmap,
                        metadata = ProcessingMetadata(
                            durationMs = System.currentTimeMillis() - t0,
                            inputWidth = validBitmap.width,
                            inputHeight = validBitmap.height,
                            outputWidth = outBitmap.width,
                            outputHeight = outBitmap.height,
                            appliedStages = listOf("Filtering(${filters.size})")
                        )
                    )
                }
            }
        }

    /**
     * Performs Canny edge detection and contour analysis on [bitmap].
     */
    suspend fun detectEdgesAndContours(
        bitmap: Bitmap,
        config: EdgeDetectionConfig = EdgeDetectionConfig(),
        returnEdgeBitmap: Boolean = true
    ): CvResult<Pair<Bitmap?, List<ContourInfo>>> =
        executeSafely(bitmap, "EdgeDetection") { validBitmap ->
            config.validate()
            val t0 = System.currentTimeMillis()
            BitmapMatConverter.bitmapToMat(validBitmap, ColorSpace.RGBA).use { src ->
                edgeAnalyzer.analyze(src, config).use { output ->
                    val edgeBitmap = if (returnEdgeBitmap) {
                        BitmapMatConverter.matToBitmap(output.edgeMat, ColorSpace.GRAY)
                    } else {
                        null
                    }
                    CvResult.Success(
                        data = edgeBitmap to output.contours,
                        metadata = ProcessingMetadata(
                            durationMs = System.currentTimeMillis() - t0,
                            inputWidth = validBitmap.width,
                            inputHeight = validBitmap.height,
                            outputWidth = validBitmap.width,
                            outputHeight = validBitmap.height,
                            appliedStages = listOf("EdgeDetection")
                        )
                    )
                }
            }
        }

    /**
     * Detects and classifies geometric shapes in [bitmap].
     */
    suspend fun detectShapes(
        bitmap: Bitmap,
        config: EdgeDetectionConfig = EdgeDetectionConfig()
    ): CvResult<List<DetectedShape>> =
        executeSafely(bitmap, "ShapeDetection") { validBitmap ->
            config.validate()
            val t0 = System.currentTimeMillis()
            BitmapMatConverter.bitmapToMat(validBitmap, ColorSpace.RGBA).use { src ->
                val shapes = shapeDetector.detectShapes(src, config)
                CvResult.Success(
                    data = shapes,
                    metadata = ProcessingMetadata(
                        durationMs = System.currentTimeMillis() - t0,
                        inputWidth = validBitmap.width,
                        inputHeight = validBitmap.height,
                        appliedStages = listOf("EdgeDetection", "ShapeDetection")
                    )
                )
            }
        }

    /**
     * Segments [bitmap] into foreground regions and returns a [SegmentationResult].
     */
    suspend fun segmentImage(
        bitmap: Bitmap,
        config: SegmentationConfig = SegmentationConfig(),
        returnMaskBitmap: Boolean = true
    ): CvResult<SegmentationResult> =
        executeSafely(bitmap, "Segmentation") { validBitmap ->
            config.validate()
            val t0 = System.currentTimeMillis()
            BitmapMatConverter.bitmapToMat(validBitmap, ColorSpace.RGBA).use { src ->
                segmenter.segment(src, config).use { output ->
                    val maskBitmap = if (returnMaskBitmap) {
                        BitmapMatConverter.matToBitmap(output.maskMat, ColorSpace.GRAY)
                    } else {
                        null
                    }
                    CvResult.Success(
                        data = SegmentationResult(
                            maskBitmap = maskBitmap,
                            regionCount = output.regions.size,
                            regions = output.regions,
                            foregroundRatio = output.foregroundRatio
                        ),
                        metadata = ProcessingMetadata(
                            durationMs = System.currentTimeMillis() - t0,
                            inputWidth = validBitmap.width,
                            inputHeight = validBitmap.height,
                            appliedStages = listOf("Segmentation")
                        )
                    )
                }
            }
        }

    /**
     * Detects objects in [bitmap] using a local OpenCV Haar/LBP cascade XML file.
     */
    suspend fun detectObjectsWithCascade(
        bitmap: Bitmap,
        cascadeFilePath: String,
        config: CascadeDetectionConfig = CascadeDetectionConfig()
    ): CvResult<List<DetectedObject>> =
        executeSafely(bitmap, "ObjectDetection") { validBitmap ->
            config.validate()
            val t0 = System.currentTimeMillis()
            BitmapMatConverter.bitmapToMat(validBitmap, ColorSpace.RGBA).use { src ->
                val objects = objectDetector.detectWithCascade(src, cascadeFilePath, config)
                CvResult.Success(
                    data = objects,
                    metadata = ProcessingMetadata(
                        durationMs = System.currentTimeMillis() - t0,
                        inputWidth = validBitmap.width,
                        inputHeight = validBitmap.height,
                        appliedStages = listOf("ObjectDetection")
                    )
                )
            }
        }

    private suspend inline fun <T> executeSafely(
        bitmap: Bitmap?,
        defaultStage: String,
        crossinline block: (Bitmap) -> CvResult<T>
    ): CvResult<T> = withContext(dispatchers.default) {
        try {
            openCvManager.ensureInitialized()
            val validBitmap = ImageValidator.validateBitmap(bitmap)
            block(validBitmap)
        } catch (ce: CancellationException) {
            logger.w(TAG, "Operation cancelled at stage=$defaultStage")
            throw ce
        } catch (t: Throwable) {
            logger.e(TAG, "Processing error at stage=$defaultStage: ${t.message}", t)
            CvResult.fromThrowable(t, defaultStage = defaultStage)
        }
    }

    companion object {
        private const val TAG = "ImageProcessingService"
    }
}
