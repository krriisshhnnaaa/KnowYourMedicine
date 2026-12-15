package com.example.knowyourmedicine

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.knowyourmedicine.ui.AppStep
import com.example.knowyourmedicine.ui.MedicineScannerViewModel
import com.example.knowyourmedicine.ui.components.ApiKeySettingsDialog
import com.example.knowyourmedicine.ui.screens.CompatibilityResultScreen
import com.example.knowyourmedicine.ui.screens.ReviewAndIllnessScreen
import com.example.knowyourmedicine.ui.screens.ScannerScreen
import com.example.knowyourmedicine.ui.theme.KnowYourMedicineTheme

/**
 * Entry point for the KnowYourMedicine Compose frontend.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: MedicineScannerViewModel by viewModels {
        MedicineScannerViewModel.Factory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KnowYourMedicineTheme {
                KnowYourMedicineApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun KnowYourMedicineApp(viewModel: MedicineScannerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    when (state.currentStep) {
        AppStep.CAMERA_SCAN -> {
            ScannerScreen(
                isScanning = state.isScanning,
                hasApiKey = state.hasGeminiApiKey,
                errorMessage = state.errorMessage,
                onImageCaptured = viewModel::onImageCaptured,
                onOpenApiKeySettings = viewModel::openApiKeyDialog,
                onError = viewModel::reportError
            )
        }

        AppStep.REVIEW_AND_ILLNESS -> {
            val scanResult = state.scanResult
            if (scanResult != null) {
                ReviewAndIllnessScreen(
                    scanResult = scanResult,
                    selectedDrugs = state.selectedDrugs,
                    illnessInput = state.illnessInput,
                    isAnalyzingWithGemini = state.isAnalyzingWithGemini,
                    hasApiKey = state.hasGeminiApiKey,
                    errorMessage = state.errorMessage,
                    onBackToCamera = viewModel::startNewScan,
                    onAddManualDrug = viewModel::addManualDrug,
                    onRemoveDrug = viewModel::removeDrug,
                    onIllnessChange = viewModel::updateIllnessInput,
                    onCheckCompatibility = viewModel::checkCompatibilityWithGemini,
                    onOpenApiKeySettings = viewModel::openApiKeyDialog
                )
            } else {
                LaunchedEffect(Unit) { viewModel.startNewScan() }
            }
        }

        AppStep.COMPATIBILITY_RESULT -> {
            val analysis = state.compatibilityAnalysis
            if (analysis != null) {
                CompatibilityResultScreen(
                    illness = state.illnessInput,
                    analysis = analysis,
                    onEditIllness = viewModel::goBackToReview,
                    onScanNewMedicine = viewModel::startNewScan
                )
            } else {
                LaunchedEffect(Unit) { viewModel.goBackToReview() }
            }
        }
    }

    if (state.showApiKeyDialog) {
        ApiKeySettingsDialog(
            initialKey = viewModel.currentApiKey(),
            onDismiss = viewModel::dismissApiKeyDialog,
            onSave = viewModel::saveApiKey
        )
    }
}
