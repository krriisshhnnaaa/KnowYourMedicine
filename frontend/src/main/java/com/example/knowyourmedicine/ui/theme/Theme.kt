package com.example.knowyourmedicine.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val MedicalTeal = Color(0xFF0A7E8C)
val MedicalTealDark = Color(0xFF065A64)
val MedicalMint = Color(0xFFD7F2F5)
val ClinicalSlate = Color(0xFF1E293B)
val ClinicalSurface = Color(0xFFF6FAFB)
val ClinicalCard = Color(0xFFFFFFFF)
val EmeraldHigh = Color(0xFF0F9D58)
val AmberModerate = Color(0xFFD97706)
val OrangeLow = Color(0xFFEA580C)
val CrimsonDanger = Color(0xFFDC2626)

private val LightColors = lightColorScheme(
    primary = MedicalTeal,
    onPrimary = Color.White,
    primaryContainer = MedicalMint,
    onPrimaryContainer = MedicalTealDark,
    secondary = Color(0xFF2563EB),
    onSecondary = Color.White,
    background = ClinicalSurface,
    onBackground = ClinicalSlate,
    surface = ClinicalCard,
    onSurface = ClinicalSlate,
    surfaceVariant = Color(0xFFE7F0F2),
    onSurfaceVariant = Color(0xFF475569),
    error = CrimsonDanger,
    onError = Color.White
)

@Composable
fun KnowYourMedicineTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}
