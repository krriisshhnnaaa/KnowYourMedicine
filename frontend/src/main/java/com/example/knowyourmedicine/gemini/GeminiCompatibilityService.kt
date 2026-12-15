package com.example.knowyourmedicine.gemini

import com.example.knowyourmedicine.BuildConfig
import com.example.knowyourmedicine.scanner.InferredDrug
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Client for the Gemini 3.5 Flash REST endpoint (`models/gemini-3.5-flash:generateContent`)
 * that evaluates how relevant and compatible scanned drugs are for a user's stated illness.
 */
class GeminiCompatibilityService(
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val modelEndpoint: String = BuildConfig.GEMINI_MODEL,
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val gson: Gson = Gson(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    /**
     * Endpoint URL targeting Gemini 3.5 Flash `generateContent`.
     */
    val endpointUrl: String
        get() = "${baseUrl.trimEnd('/')}/v1beta/models/$modelEndpoint:generateContent"

    /**
     * Sends [drugs] and [illness] (plus optional [rawLabelText] context) to Gemini 3.5 Flash
     * and returns a [CompatibilityAnalysis] containing a 0-100 compatibility percentage.
     */
    suspend fun evaluateCompatibility(
        drugs: List<InferredDrug>,
        illness: String,
        apiKey: String,
        rawLabelText: String = ""
    ): Result<CompatibilityAnalysis> = withContext(ioDispatcher) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Gemini API key is missing. Add it in Settings or local.properties (GEMINI_API_KEY).")
            )
        }
        val trimmedIllness = illness.trim()
        if (trimmedIllness.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Please enter your illness or symptoms before checking compatibility.")
            )
        }
        if (drugs.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("At least one drug must be identified or added before checking compatibility.")
            )
        }

        val requestPayload = buildRequestPayload(drugs, trimmedIllness, rawLabelText)
        val jsonBody = gson.toJson(requestPayload)

        val request = Request.Builder()
            .url(endpointUrl)
            .addHeader("Content-Type", "application/json")
            .addHeader("x-goog-api-key", trimmedKey)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val parsedErr = runCatching {
                        gson.fromJson(responseBody, GeminiGenerateContentResponse::class.java)?.error?.message
                    }.getOrNull()
                    val detail = parsedErr ?: responseBody.take(300).ifBlank { response.message }
                    throw IllegalStateException("Gemini API error (${response.code}): $detail")
                }

                parseCompatibilityResponse(responseBody)
            }
        }
    }

    internal fun parseCompatibilityResponse(rawResponseJson: String): CompatibilityAnalysis {
        val envelope = gson.fromJson(rawResponseJson, GeminiGenerateContentResponse::class.java)
            ?: throw IllegalStateException("Empty response from Gemini API.")

        if (envelope.error != null) {
            throw IllegalStateException("Gemini API returned error: ${envelope.error.message ?: envelope.error.status}")
        }

        val rawText = envelope.candidates
            ?.firstOrNull()
            ?.content
            ?.parts
            ?.mapNotNull { it.text }
            ?.joinToString(separator = "\n")
            ?.trim()
            .orEmpty()

        if (rawText.isBlank()) {
            throw IllegalStateException("Gemini 3.5 Flash returned an empty analysis.")
        }

        val cleanedJson = stripMarkdownFences(rawText)
        val parsed = gson.fromJson(cleanedJson, CompatibilityAnalysis::class.java)
            ?: throw IllegalStateException("Unable to parse Gemini compatibility JSON.")

        return parsed.copy(
            compatibilityPercentage = parsed.compatibilityPercentage.coerceIn(0, 100),
            drugAssessments = parsed.drugAssessments.map { assessment ->
                assessment.copy(relevanceScore = assessment.relevanceScore.coerceIn(0, 100))
            }
        )
    }

    private fun buildRequestPayload(
        drugs: List<InferredDrug>,
        illness: String,
        rawLabelText: String
    ): GeminiGenerateContentRequest {
        val drugLines = drugs.joinToString("\n") { drug ->
            val dosagePart = drug.dosage?.let { " | Dosage: $it" } ?: ""
            "- ${drug.name}$dosagePart (source: ${drug.inferenceSource.name})"
        }
        val labelSnippet = rawLabelText.trim().take(600)

        val userPrompt = buildString {
            appendLine("Evaluate the relevance and compatibility of the scanned medicine's active drug(s) for the patient's stated illness.")
            appendLine()
            appendLine("Scanned Drugs:")
            appendLine(drugLines)
            appendLine()
            appendLine("Patient's Stated Illness / Symptoms:")
            appendLine(illness)
            if (labelSnippet.isNotBlank()) {
                appendLine()
                appendLine("Additional OCR Text from Medicine Label (for context only):")
                appendLine(labelSnippet)
            }
            appendLine()
            appendLine("Scoring guidance for compatibilityPercentage (0 to 100):")
            appendLine("- 80-100 (HIGH): First-line or well-established standard treatment for this illness.")
            appendLine("- 50-79 (MODERATE): Can help manage specific symptoms or serve as an adjunct/secondary option.")
            appendLine("- 15-49 (LOW): Minimally relevant or only addresses a minor overlapping symptom.")
            appendLine("- 0-14 (CONTRAINDICATED): Unrelated to the illness or potentially harmful/contraindicated for it.")
        }

        val systemText = "You are a clinical pharmacology decision-support assistant. " +
            "Assess how relevant the provided active pharmaceutical ingredients are to the user's stated illness. " +
            "Respond strictly in JSON matching the requested schema. Always include practical safety warnings and advise consulting a pharmacist or physician."

        return GeminiGenerateContentRequest(
            systemInstruction = GeminiContent(parts = listOf(GeminiPart(systemText))),
            contents = listOf(GeminiContent(role = "user", parts = listOf(GeminiPart(userPrompt)))),
            generationConfig = GeminiGenerationConfig(
                temperature = 0.2,
                responseMimeType = "application/json",
                responseSchema = RESPONSE_SCHEMA
            )
        )
    }

    private fun stripMarkdownFences(text: String): String {
        val trimmed = text.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        private val RESPONSE_SCHEMA: Map<String, Any> = mapOf(
            "type" to "OBJECT",
            "properties" to mapOf(
                "compatibilityPercentage" to mapOf("type" to "INTEGER"),
                "compatibilityLevel" to mapOf(
                    "type" to "STRING",
                    "enum" to listOf("HIGH", "MODERATE", "LOW", "CONTRAINDICATED")
                ),
                "summary" to mapOf("type" to "STRING"),
                "drugAssessments" to mapOf(
                    "type" to "ARRAY",
                    "items" to mapOf(
                        "type" to "OBJECT",
                        "properties" to mapOf(
                            "drugName" to mapOf("type" to "STRING"),
                            "relevanceScore" to mapOf("type" to "INTEGER"),
                            "role" to mapOf("type" to "STRING"),
                            "explanation" to mapOf("type" to "STRING")
                        ),
                        "required" to listOf("drugName", "relevanceScore", "role", "explanation")
                    )
                ),
                "warnings" to mapOf(
                    "type" to "ARRAY",
                    "items" to mapOf("type" to "STRING")
                ),
                "consultAdvice" to mapOf("type" to "STRING")
            ),
            "required" to listOf(
                "compatibilityPercentage",
                "compatibilityLevel",
                "summary",
                "drugAssessments",
                "warnings",
                "consultAdvice"
            )
        )
    }
}
