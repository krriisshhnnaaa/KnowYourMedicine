package com.example.knowyourmedicine.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.knowyourmedicine.gemini.ApiKeyStore
import com.example.knowyourmedicine.gemini.GeminiCompatibilityService
import com.example.knowyourmedicine.scanner.InferenceSource
import com.example.knowyourmedicine.scanner.InferredDrug
import com.example.knowyourmedicine.scanner.MedicineScanProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates the medicine label OpenCV scan -> drug review & illness input ->
 * Gemini 3.5 Flash compatibility scoring flow.
 */
class MedicineScannerViewModel(
    private val scanProcessor: MedicineScanProcessor,
    private val geminiService: GeminiCompatibilityService,
    private val apiKeyProvider: () -> String,
    private val apiKeySaver: (String) -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        MedicineUiState(hasGeminiApiKey = apiKeyProvider().isNotBlank())
    )
    val uiState: StateFlow<MedicineUiState> = _uiState.asStateFlow()

    fun onImageCaptured(bitmap: Bitmap) {
        if (_uiState.value.isScanning) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    errorMessage = null,
                    compatibilityAnalysis = null
                )
            }

            scanProcessor.scanMedicineBack(bitmap)
                .onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            scanResult = result,
                            selectedDrugs = result.inferredDrugs,
                            currentStep = AppStep.REVIEW_AND_ILLNESS,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            errorMessage = error.message ?: "Failed to scan medicine label."
                        )
                    }
                }
        }
    }

    fun updateIllnessInput(illness: String) {
        _uiState.update { it.copy(illnessInput = illness, errorMessage = null) }
    }

    fun addManualDrug(name: String, dosage: String?) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val cleanDosage = dosage?.trim()?.ifBlank { null }

        _uiState.update { state ->
            val alreadyExists = state.selectedDrugs.any {
                it.name.equals(cleanName, ignoreCase = true)
            }
            if (alreadyExists) {
                state
            } else {
                val added = InferredDrug(
                    name = cleanName,
                    dosage = cleanDosage,
                    confidence = 1.0,
                    sourceLine = "Added manually",
                    inferenceSource = InferenceSource.USER_ADDED
                )
                state.copy(
                    selectedDrugs = state.selectedDrugs + added,
                    errorMessage = null
                )
            }
        }
    }

    fun removeDrug(drug: InferredDrug) {
        _uiState.update { state ->
            state.copy(selectedDrugs = state.selectedDrugs.filterNot { it == drug })
        }
    }

    fun checkCompatibilityWithGemini() {
        val snapshot = _uiState.value
        if (snapshot.isAnalyzingWithGemini) return

        val apiKey = apiKeyProvider().trim()
        if (apiKey.isBlank()) {
            _uiState.update {
                it.copy(
                    showApiKeyDialog = true,
                    errorMessage = "Please enter your Gemini API key to query Gemini 3.5 Flash."
                )
            }
            return
        }

        if (snapshot.selectedDrugs.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "Add or scan at least one drug before checking compatibility.")
            }
            return
        }

        if (snapshot.illnessInput.isBlank()) {
            _uiState.update {
                it.copy(errorMessage = "Please enter your illness or symptoms.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzingWithGemini = true,
                    errorMessage = null
                )
            }

            geminiService.evaluateCompatibility(
                drugs = snapshot.selectedDrugs,
                illness = snapshot.illnessInput,
                apiKey = apiKey,
                rawLabelText = snapshot.scanResult?.extractedText.orEmpty()
            ).onSuccess { analysis ->
                _uiState.update {
                    it.copy(
                        isAnalyzingWithGemini = false,
                        compatibilityAnalysis = analysis,
                        currentStep = AppStep.COMPATIBILITY_RESULT,
                        errorMessage = null
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isAnalyzingWithGemini = false,
                        errorMessage = error.message ?: "Gemini 3.5 Flash request failed."
                    )
                }
            }
        }
    }

    fun goBackToReview() {
        _uiState.update {
            it.copy(
                currentStep = AppStep.REVIEW_AND_ILLNESS,
                errorMessage = null
            )
        }
    }

    fun startNewScan() {
        _uiState.update {
            MedicineUiState(
                currentStep = AppStep.CAMERA_SCAN,
                hasGeminiApiKey = apiKeyProvider().isNotBlank()
            )
        }
    }

    fun openApiKeyDialog() {
        _uiState.update { it.copy(showApiKeyDialog = true) }
    }

    fun dismissApiKeyDialog() {
        _uiState.update { it.copy(showApiKeyDialog = false) }
    }

    fun saveApiKey(apiKey: String) {
        apiKeySaver(apiKey)
        _uiState.update {
            it.copy(
                hasGeminiApiKey = apiKeyProvider().isNotBlank(),
                showApiKeyDialog = false,
                errorMessage = null
            )
        }
    }

    fun currentApiKey(): String = apiKeyProvider()

    fun reportError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val keyStore = ApiKeyStore(application)
            return MedicineScannerViewModel(
                scanProcessor = MedicineScanProcessor(),
                geminiService = GeminiCompatibilityService(),
                apiKeyProvider = { keyStore.getApiKey() },
                apiKeySaver = { keyStore.saveApiKey(it) }
            ) as T
        }
    }
}
