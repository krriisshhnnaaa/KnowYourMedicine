package com.example.knowyourmedicine.ui

import com.example.knowyourmedicine.gemini.CompatibilityAnalysis
import com.example.knowyourmedicine.scanner.InferredDrug
import com.example.knowyourmedicine.scanner.MedicineScanResult

/**
 * Navigation steps in the KnowYourMedicine scanning workflow.
 */
enum class AppStep {
    CAMERA_SCAN,
    REVIEW_AND_ILLNESS,
    COMPATIBILITY_RESULT
}

/**
 * Immutable UI state for [MedicineScannerViewModel].
 */
data class MedicineUiState(
    val currentStep: AppStep = AppStep.CAMERA_SCAN,
    val isScanning: Boolean = false,
    val isAnalyzingWithGemini: Boolean = false,
    val scanResult: MedicineScanResult? = null,
    val selectedDrugs: List<InferredDrug> = emptyList(),
    val illnessInput: String = "",
    val compatibilityAnalysis: CompatibilityAnalysis? = null,
    val errorMessage: String? = null,
    val hasGeminiApiKey: Boolean = false,
    val showApiKeyDialog: Boolean = false
)
