package com.example.knowyourmedicine.scanner

import android.graphics.Bitmap

/**
 * Indicates how a drug candidate was identified from the medicine package.
 */
enum class InferenceSource {
    OPENCV_OCR_DICTIONARY,
    OPENCV_OCR_PATTERN,
    USER_ADDED
}

/**
 * Represents a single drug / active ingredient inferred from scanning a medicine label.
 */
data class InferredDrug(
    val name: String,
    val dosage: String? = null,
    val confidence: Double = 1.0,
    val sourceLine: String = "",
    val inferenceSource: InferenceSource = InferenceSource.OPENCV_OCR_DICTIONARY
) {
    fun displayLabel(): String = if (dosage.isNullOrBlank()) name else "$name ($dosage)"
}

/**
 * Complete result of running the OpenCV CV pipeline and drug inference on a captured label image.
 */
data class MedicineScanResult(
    val originalBitmap: Bitmap,
    val enhancedBitmap: Bitmap?,
    val edgeBitmap: Bitmap?,
    val maskBitmap: Bitmap?,
    val inferredDrugs: List<InferredDrug>,
    val extractedText: String,
    val detectedRegionCount: Int,
    val detectedContourCount: Int,
    val processingTimeMs: Long,
    val appliedStages: List<String>
)
