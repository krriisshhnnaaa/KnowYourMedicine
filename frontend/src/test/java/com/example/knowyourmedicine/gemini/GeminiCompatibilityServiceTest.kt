package com.example.knowyourmedicine.gemini

import com.example.knowyourmedicine.scanner.InferredDrug
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GeminiCompatibilityServiceTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `evaluateCompatibility calls gemini-3_5-flash endpoint and parses compatibility percentage`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val service = GeminiCompatibilityService(
            baseUrl = server.url("/").toString(),
            modelEndpoint = "gemini-3.5-flash",
            ioDispatcher = dispatcher
        )

        val responseJson = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {
                        "text": "{\"compatibilityPercentage\":92,\"compatibilityLevel\":\"HIGH\",\"summary\":\"Paracetamol is a first-line antipyretic and analgesic suitable for fever and headache.\",\"drugAssessments\":[{\"drugName\":\"Paracetamol\",\"relevanceScore\":92,\"role\":\"Analgesic / Antipyretic\",\"explanation\":\"Reduces fever and relieves mild-to-moderate headache.\"}],\"warnings\":[\"Do not exceed 4,000 mg in 24 hours.\"],\"consultAdvice\":\"Verify dosing with a pharmacist.\"}"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        server.enqueue(MockResponse().setResponseCode(200).setBody(responseJson))

        val result = service.evaluateCompatibility(
            drugs = listOf(InferredDrug(name = "Paracetamol", dosage = "500 mg")),
            illness = "Fever and headache",
            apiKey = "test-api-key"
        )

        assertTrue(result.isSuccess)
        val analysis = result.getOrThrow()
        assertEquals(92, analysis.compatibilityPercentage)
        assertEquals(CompatibilityLevel.HIGH, analysis.compatibilityLevel)
        assertEquals(1, analysis.drugAssessments.size)
        assertEquals("Paracetamol", analysis.drugAssessments.first().drugName)

        val recordedRequest = server.takeRequest()
        assertEquals("/v1beta/models/gemini-3.5-flash:generateContent", recordedRequest.path)
        assertEquals("test-api-key", recordedRequest.getHeader("x-goog-api-key"))
        val requestBody = recordedRequest.body.readUtf8()
        assertTrue(requestBody.contains("Paracetamol"))
        assertTrue(requestBody.contains("Fever and headache"))
    }

    @Test
    fun `evaluateCompatibility fails fast when apiKey is blank`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val service = GeminiCompatibilityService(
            baseUrl = server.url("/").toString(),
            modelEndpoint = "gemini-3.5-flash",
            ioDispatcher = dispatcher
        )

        val result = service.evaluateCompatibility(
            drugs = listOf(InferredDrug(name = "Ibuprofen")),
            illness = "Headache",
            apiKey = "   "
        )

        assertTrue(result.isFailure)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `evaluateCompatibility surfaces HTTP error message from Gemini API`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val service = GeminiCompatibilityService(
            baseUrl = server.url("/").toString(),
            modelEndpoint = "gemini-3.5-flash",
            ioDispatcher = dispatcher
        )

        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":{"code":401,"message":"API key not valid","status":"UNAUTHENTICATED"}}""")
        )

        val result = service.evaluateCompatibility(
            drugs = listOf(InferredDrug(name = "Ibuprofen")),
            illness = "Joint pain",
            apiKey = "bad-key"
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("API key not valid") == true)
    }
}
