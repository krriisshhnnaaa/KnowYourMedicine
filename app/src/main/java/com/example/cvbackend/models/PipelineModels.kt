package com.example.cvbackend.models

import android.graphics.Bitmap

/**
 * Request payload for the unified [com.example.cvbackend.processing.ImageProcessingService].
 */
data class PipelineRequest(
    val inputBitmap: Bitmap,
    val preprocessingConfig: PreprocessingConfig? = null,
    val filters: List<FilterOperation> = emptyList(),
    val edgeDetectionConfig: EdgeDetectionConfig? = null,
    val detectShapes: Boolean = false,
    val segmentationConfig: SegmentationConfig? = null,
    val returnProcessedBitmap: Boolean = true,
    val returnEdgeBitmap: Boolean = false
)

/**
 * Aggregated response from a full image processing pipeline execution.
 */
data class PipelineResponse(
    val processedBitmap: Bitmap? = null,
    val edgeBitmap: Bitmap? = null,
    val contours: List<ContourInfo> = emptyList(),
    val shapes: List<DetectedShape> = emptyList(),
    val segmentation: SegmentationResult? = null,
    val stageTimingsMs: Map<String, Long> = emptyMap()
)
