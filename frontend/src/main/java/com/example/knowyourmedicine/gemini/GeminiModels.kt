package com.example.knowyourmedicine.gemini

import com.google.gson.annotations.SerializedName

/**
 * Compatibility tier returned by Gemini 3.5 Flash.
 */
enum class CompatibilityLevel {
    @SerializedName("HIGH")
    HIGH,

    @SerializedName("MODERATE")
    MODERATE,

    @SerializedName("LOW")
    LOW,

    @SerializedName("CONTRAINDICATED")
    CONTRAINDICATED
}

/**
 * Per-drug pharmacological relevance breakdown for the user's illness.
 */
data class DrugCompatibilityAssessment(
    @SerializedName("drugName")
    val drugName: String = "",
    @SerializedName("relevanceScore")
    val relevanceScore: Int = 0,
    @SerializedName("role")
    val role: String = "",
    @SerializedName("explanation")
    val explanation: String = ""
)

/**
 * Structured compatibility evaluation returned by Gemini 3.5 Flash.
 */
data class CompatibilityAnalysis(
    @SerializedName("compatibilityPercentage")
    val compatibilityPercentage: Int = 0,
    @SerializedName("compatibilityLevel")
    val compatibilityLevel: CompatibilityLevel = CompatibilityLevel.LOW,
    @SerializedName("summary")
    val summary: String = "",
    @SerializedName("drugAssessments")
    val drugAssessments: List<DrugCompatibilityAssessment> = emptyList(),
    @SerializedName("warnings")
    val warnings: List<String> = emptyList(),
    @SerializedName("consultAdvice")
    val consultAdvice: String = "Always verify medication suitability with a licensed doctor or pharmacist."
)

// Internal Gemini REST API request/response DTOs

internal data class GeminiGenerateContentRequest(
    val systemInstruction: GeminiContent,
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig
)

internal data class GeminiContent(
    val role: String? = null,
    val parts: List<GeminiPart>
)

internal data class GeminiPart(
    val text: String
)

internal data class GeminiGenerationConfig(
    val temperature: Double = 0.2,
    val responseMimeType: String = "application/json",
    val responseSchema: Map<String, Any>
)

internal data class GeminiGenerateContentResponse(
    val candidates: List<GeminiCandidate>? = null,
    val error: GeminiApiErrorPayload? = null
)

internal data class GeminiCandidate(
    val content: GeminiContent? = null
)

internal data class GeminiApiErrorPayload(
    val code: Int? = null,
    val message: String? = null,
    val status: String? = null
)
