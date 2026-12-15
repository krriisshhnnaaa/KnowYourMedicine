package com.example.knowyourmedicine.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.knowyourmedicine.scanner.InferenceSource
import com.example.knowyourmedicine.scanner.InferredDrug
import com.example.knowyourmedicine.scanner.MedicineScanResult
import kotlin.math.roundToInt

private enum class OpenCvPreviewMode(val label: String) {
    ENHANCED("OpenCV Enhanced"),
    MASK("Segmented Mask"),
    EDGES("Canny Edges"),
    ORIGINAL("Original")
}

private val COMMON_ILLNESS_SUGGESTIONS = listOf(
    "Fever & Headache",
    "Acid Reflux / Heartburn",
    "Seasonal Allergies",
    "Bacterial Throat Infection",
    "Muscle or Joint Pain",
    "Cough & Congestion"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReviewAndIllnessScreen(
    scanResult: MedicineScanResult,
    selectedDrugs: List<InferredDrug>,
    illnessInput: String,
    isAnalyzingWithGemini: Boolean,
    hasApiKey: Boolean,
    errorMessage: String?,
    onBackToCamera: () -> Unit,
    onAddManualDrug: (String, String?) -> Unit,
    onRemoveDrug: (InferredDrug) -> Unit,
    onIllnessChange: (String) -> Unit,
    onCheckCompatibility: () -> Unit,
    onOpenApiKeySettings: () -> Unit
) {
    var showAddDrugDialog by remember { mutableStateOf(false) }
    var showOpenCvDetails by remember { mutableStateOf(false) }
    var previewMode by remember { mutableStateOf(OpenCvPreviewMode.ENHANCED) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Inferred Drugs & Illness") },
                navigationIcon = {
                    IconButton(onClick = onBackToCamera) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Rescan"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenApiKeySettings) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = "Gemini API Key",
                            tint = if (hasApiKey) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Section 1: Inferred Drugs from OpenCV Scan
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Medication,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Detected Drugs",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(onClick = { showAddDrugDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Drug")
                        }
                    }

                    if (selectedDrugs.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No drug name could be automatically matched from the scanned label. " +
                                    "Tap \"Add Drug\" to type it manually or go back to rescan with clearer lighting.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            selectedDrugs.forEach { drug ->
                                DrugCandidateRow(
                                    drug = drug,
                                    onRemove = { onRemoveDrug(drug) }
                                )
                            }
                        }
                    }
                }
            }

            // Section 2: Expandable OpenCV Vision Diagnostics
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showOpenCvDetails = !showOpenCvDetails },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "OpenCV Scan Diagnostics",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${scanResult.processingTimeMs} ms • ${scanResult.detectedRegionCount} regions • ${scanResult.detectedContourCount} contours",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (showOpenCvDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle OpenCV Details"
                        )
                    }

                    if (showOpenCvDetails) {
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OpenCvPreviewMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = previewMode == mode,
                                    onClick = { previewMode = mode },
                                    label = { Text(mode.label) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        val previewBitmap: Bitmap = when (previewMode) {
                            OpenCvPreviewMode.ENHANCED -> scanResult.enhancedBitmap ?: scanResult.originalBitmap
                            OpenCvPreviewMode.MASK -> scanResult.maskBitmap ?: scanResult.originalBitmap
                            OpenCvPreviewMode.EDGES -> scanResult.edgeBitmap ?: scanResult.originalBitmap
                            OpenCvPreviewMode.ORIGINAL -> scanResult.originalBitmap
                        }
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = previewMode.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Stages: ${scanResult.appliedStages.joinToString(" → ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (scanResult.extractedText.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Extracted Label Text:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = scanResult.extractedText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Section 3: Illness Input & Gemini 3.5 Flash Trigger
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "What illness or symptoms are you treating?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = illnessInput,
                        onValueChange = onIllnessChange,
                        label = { Text("Illness or symptoms") },
                        placeholder = { Text("e.g., Fever and sore throat, Acid reflux, Migraine") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Quick suggestions:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        COMMON_ILLNESS_SUGGESTIONS.forEach { suggestion ->
                            AssistChip(
                                onClick = { onIllnessChange(suggestion) },
                                label = { Text(suggestion) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = onCheckCompatibility,
                        enabled = !isAnalyzingWithGemini && selectedDrugs.isNotEmpty() && illnessInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        if (isAnalyzingWithGemini) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Asking Gemini 3.5 Flash...")
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Check Compatibility Percentage")
                        }
                    }
                }
            }
        }
    }

    if (showAddDrugDialog) {
        AddManualDrugDialog(
            onDismiss = { showAddDrugDialog = false },
            onConfirm = { name, dosage ->
                onAddManualDrug(name, dosage)
                showAddDrugDialog = false
            }
        )
    }
}

@Composable
private fun DrugCandidateRow(
    drug: InferredDrug,
    onRemove: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = drug.displayLabel(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                val sourceLabel = when (drug.inferenceSource) {
                    InferenceSource.OPENCV_OCR_DICTIONARY ->
                        "OpenCV + Pharma Match • ${(drug.confidence * 100).roundToInt()}% confidence"
                    InferenceSource.OPENCV_OCR_PATTERN ->
                        "OpenCV Pattern Match • ${(drug.confidence * 100).roundToInt()}% confidence"
                    InferenceSource.USER_ADDED ->
                        "Added manually"
                }
                Text(
                    text = sourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove ${drug.name}"
                )
            }
        }
    }
}

@Composable
private fun AddManualDrugDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var dosage by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Drug Manually") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Drug / Active Ingredient") },
                    placeholder = { Text("e.g., Paracetamol, Ibuprofen") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dosage,
                    onValueChange = { dosage = it },
                    label = { Text("Dosage (optional)") },
                    placeholder = { Text("e.g., 500 mg") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, dosage) },
                enabled = name.isNotBlank()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
