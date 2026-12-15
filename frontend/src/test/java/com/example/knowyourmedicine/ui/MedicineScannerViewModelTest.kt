package com.example.knowyourmedicine.ui

import android.graphics.Bitmap
import com.example.knowyourmedicine.gemini.CompatibilityAnalysis
import com.example.knowyourmedicine.gemini.CompatibilityLevel
import com.example.knowyourmedicine.gemini.GeminiCompatibilityService
import com.example.knowyourmedicine.scanner.InferenceSource
import com.example.knowyourmedicine.scanner.InferredDrug
import com.example.knowyourmedicine.scanner.MedicineScanProcessor
import com.example.knowyourmedicine.scanner.MedicineScanResult
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MedicineScannerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `full flow transitions from camera scan to review and compatibility result`() = runTest(testDispatcher) {
        val scanProcessor = mockk<MedicineScanProcessor>()
        val geminiService = mockk<GeminiCompatibilityService>()
        val bitmap = mockk<Bitmap>()
        var storedKey = "valid-gemini-key"

        val inferred = listOf(
            InferredDrug(name = "Cetirizine", dosage = "10 mg", confidence = 0.95)
        )
        val scanResult = MedicineScanResult(
            originalBitmap = bitmap,
            enhancedBitmap = bitmap,
            edgeBitmap = null,
            maskBitmap = null,
            inferredDrugs = inferred,
            extractedText = "Active Ingredient: Cetirizine 10 mg",
            detectedRegionCount = 12,
            detectedContourCount = 18,
            processingTimeMs = 45L,
            appliedStages = listOf("Preprocessing", "Filtering(3)", "EdgeDetection", "Segmentation")
        )
        val analysis = CompatibilityAnalysis(
            compatibilityPercentage = 95,
            compatibilityLevel = CompatibilityLevel.HIGH,
            summary = "Cetirizine is a second-generation antihistamine indicated for seasonal allergies."
        )

        coEvery { scanProcessor.scanMedicineBack(bitmap) } returns Result.success(scanResult)
        coEvery {
            geminiService.evaluateCompatibility(
                drugs = any(),
                illness = "Seasonal allergies",
                apiKey = "valid-gemini-key",
                rawLabelText = "Active Ingredient: Cetirizine 10 mg"
            )
        } returns Result.success(analysis)

        val viewModel = MedicineScannerViewModel(
            scanProcessor = scanProcessor,
            geminiService = geminiService,
            apiKeyProvider = { storedKey },
            apiKeySaver = { storedKey = it }
        )

        viewModel.onImageCaptured(bitmap)
        advanceUntilIdle()

        assertEquals(AppStep.REVIEW_AND_ILLNESS, viewModel.uiState.value.currentStep)
        assertEquals(1, viewModel.uiState.value.selectedDrugs.size)

        viewModel.updateIllnessInput("Seasonal allergies")
        viewModel.checkCompatibilityWithGemini()
        advanceUntilIdle()

        val finalState = viewModel.uiState.value
        assertEquals(AppStep.COMPATIBILITY_RESULT, finalState.currentStep)
        assertEquals(95, finalState.compatibilityAnalysis?.compatibilityPercentage)
        assertFalse(finalState.isAnalyzingWithGemini)
    }

    @Test
    fun `missing api key opens settings dialog instead of calling Gemini`() = runTest(testDispatcher) {
        val scanProcessor = mockk<MedicineScanProcessor>()
        val geminiService = mockk<GeminiCompatibilityService>()
        val bitmap = mockk<Bitmap>()

        coEvery { scanProcessor.scanMedicineBack(bitmap) } returns Result.success(
            MedicineScanResult(
                originalBitmap = bitmap,
                enhancedBitmap = null,
                edgeBitmap = null,
                maskBitmap = null,
                inferredDrugs = listOf(InferredDrug("Ibuprofen", "200 mg")),
                extractedText = "Ibuprofen 200 mg",
                detectedRegionCount = 4,
                detectedContourCount = 6,
                processingTimeMs = 20L,
                appliedStages = emptyList()
            )
        )

        val viewModel = MedicineScannerViewModel(
            scanProcessor = scanProcessor,
            geminiService = geminiService,
            apiKeyProvider = { "" },
            apiKeySaver = {}
        )

        viewModel.onImageCaptured(bitmap)
        advanceUntilIdle()
        viewModel.updateIllnessInput("Headache")
        viewModel.checkCompatibilityWithGemini()

        assertTrue(viewModel.uiState.value.showApiKeyDialog)
        assertEquals(AppStep.REVIEW_AND_ILLNESS, viewModel.uiState.value.currentStep)
    }

    @Test
    fun `manual drug add and remove updates selectedDrugs without duplicates`() = runTest(testDispatcher) {
        val viewModel = MedicineScannerViewModel(
            scanProcessor = mockk(),
            geminiService = mockk(),
            apiKeyProvider = { "key" },
            apiKeySaver = {}
        )

        viewModel.addManualDrug("Paracetamol", "500 mg")
        viewModel.addManualDrug("paracetamol", "500 mg")
        assertEquals(1, viewModel.uiState.value.selectedDrugs.size)
        assertEquals(InferenceSource.USER_ADDED, viewModel.uiState.value.selectedDrugs.first().inferenceSource)

        val added = viewModel.uiState.value.selectedDrugs.first()
        viewModel.removeDrug(added)
        assertTrue(viewModel.uiState.value.selectedDrugs.isEmpty())
    }
}
