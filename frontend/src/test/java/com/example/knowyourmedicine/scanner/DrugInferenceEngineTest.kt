package com.example.knowyourmedicine.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrugInferenceEngineTest {

    private val engine = DrugInferenceEngine()

    @Test
    fun `infers generic drug names and dosages from active ingredients label`() {
        val lines = listOf(
            "ACME PHARMA",
            "Active Ingredients:",
            "Paracetamol 500 mg",
            "Caffeine 65 mg",
            "Ibuprofen 200mg",
            "Inactive Ingredients: Lactose, Magnesium Stearate"
        )

        val inferred = engine.inferDrugs(lines)

        assertTrue(inferred.any { it.name == "Paracetamol" && it.dosage == "500 mg" })
        assertTrue(inferred.any { it.name == "Ibuprofen" && it.dosage == "200mg" })
        assertFalse(inferred.any { it.name.contains("Magnesium", ignoreCase = true) })
        assertFalse(inferred.any { it.name.contains("Lactose", ignoreCase = true) })
    }

    @Test
    fun `resolves brand names to active generic drugs`() {
        val lines = listOf(
            "Composition:",
            "Augmentin 625 mg",
            "Zyrtec 10 mg"
        )

        val inferred = engine.inferDrugs(lines)

        assertTrue(inferred.any { it.name == "Amoxicillin + Clavulanic Acid" && it.dosage == "625 mg" })
        assertTrue(inferred.any { it.name == "Cetirizine" && it.dosage == "10 mg" })
    }

    @Test
    fun `handles OCR digit substitutions and minor typos`() {
        val lines = listOf(
            "Each tablet contains:",
            "Paracetam0l 650 mg",
            "Omepraz01e 20 mg"
        )

        val inferred = engine.inferDrugs(lines)

        assertTrue(inferred.any { it.name == "Paracetamol" && it.dosage == "650 mg" })
        assertTrue(inferred.any { it.name == "Omeprazole" && it.dosage == "20 mg" })
    }

    @Test
    fun `extracts novel pharmaceutical suffix drug with dosage via pattern fallback`() {
        val lines = listOf(
            "Active Ingredient:",
            "Dexlansoprazole 30 mg",
            "Keep out of reach of children"
        )

        val inferred = engine.inferDrugs(lines)

        assertEquals(1, inferred.size)
        assertEquals("Dexlansoprazole", inferred.first().name)
        assertEquals("30 mg", inferred.first().dosage)
        assertEquals(InferenceSource.OPENCV_OCR_PATTERN, inferred.first().inferenceSource)
    }

    @Test
    fun `returns empty list when lines contain only storage instructions`() {
        val lines = listOf(
            "Store below 25C in a dry place",
            "Keep out of reach of children",
            "Batch No: 4412A"
        )

        val inferred = engine.inferDrugs(lines)

        assertTrue(inferred.isEmpty())
    }
}
