package com.example.knowyourmedicine.scanner

import kotlin.math.min

/**
 * Infers active pharmaceutical ingredients (drugs) and dosages from OCR text lines
 * extracted from OpenCV-preprocessed medicine package labels.
 */
class DrugInferenceEngine {

    /**
     * Parses [rawLines] and returns deduplicated [InferredDrug] entries ordered by confidence.
     */
    fun inferDrugs(rawLines: List<String>): List<InferredDrug> {
        if (rawLines.isEmpty()) return emptyList()

        val candidatesByCanonicalName = linkedMapOf<String, InferredDrug>()
        var inActiveIngredientSection = false
        var sectionLinesRemaining = 0

        for (rawLine in rawLines) {
            val line = rawLine.trim()
            if (line.length < 3) continue

            val lowerLine = line.lowercase()
            if (ACTIVE_SECTION_HEADERS.any { lowerLine.contains(it) }) {
                inActiveIngredientSection = true
                sectionLinesRemaining = 6
            } else if (INACTIVE_SECTION_HEADERS.any { lowerLine.contains(it) }) {
                inActiveIngredientSection = false
                sectionLinesRemaining = 0
            } else if (sectionLinesRemaining > 0) {
                sectionLinesRemaining--
                if (sectionLinesRemaining == 0) inActiveIngredientSection = false
            }

            val lineDosage = extractDosage(line)
            val matchedFromDictionary = matchKnownDrugsInLine(
                line = line,
                lineDosage = lineDosage,
                inActiveSection = inActiveIngredientSection
            )

            if (matchedFromDictionary.isNotEmpty()) {
                for (candidate in matchedFromDictionary) {
                    mergeCandidate(candidatesByCanonicalName, candidate)
                }
            } else {
                extractPatternCandidate(
                    line = line,
                    lineDosage = lineDosage,
                    inActiveSection = inActiveIngredientSection
                )?.let { patternCandidate ->
                    mergeCandidate(candidatesByCanonicalName, patternCandidate)
                }
            }
        }

        return candidatesByCanonicalName.values
            .sortedByDescending { it.confidence }
    }

    private fun matchKnownDrugsInLine(
        line: String,
        lineDosage: String?,
        inActiveSection: Boolean
    ): List<InferredDrug> {
        val normalizedLine = normalizeForTokenMatching(line)
        val tokens = normalizedLine.split(TOKEN_SPLIT_REGEX).filter { it.length >= 4 }
        val results = mutableListOf<InferredDrug>()

        // 1. Direct multi-word or single-word alias lookup
        for ((alias, canonicalName) in BRAND_AND_ALIAS_TO_GENERIC) {
            if (containsWholeWord(normalizedLine, alias)) {
                val boost = if (inActiveSection) 0.05 else 0.0
                val dosageBoost = if (lineDosage != null) 0.04 else 0.0
                results.add(
                    InferredDrug(
                        name = canonicalName,
                        dosage = lineDosage,
                        confidence = (0.91 + boost + dosageBoost).coerceAtMost(0.99),
                        sourceLine = line,
                        inferenceSource = InferenceSource.OPENCV_OCR_DICTIONARY
                    )
                )
            }
        }

        // 2. Token-level exact + fuzzy match against generic drug dictionary
        for (token in tokens) {
            if (EXCIPIENT_AND_NOISE_WORDS.contains(token)) continue

            val exact = GENERIC_DRUG_MAP[token]
            if (exact != null) {
                val confidence = computeDictionaryConfidence(
                    base = 0.90,
                    inActiveSection = inActiveSection,
                    hasDosage = lineDosage != null
                )
                results.add(
                    InferredDrug(
                        name = exact,
                        dosage = lineDosage,
                        confidence = confidence,
                        sourceLine = line,
                        inferenceSource = InferenceSource.OPENCV_OCR_DICTIONARY
                    )
                )
                continue
            }

            // Fuzzy match for slight OCR errors (e.g., "paracetam0l", "ibupr0fen", "amoxicilin")
            val ocrCleaned = normalizeOcrDigitsInWord(token)
            val cleanedExact = GENERIC_DRUG_MAP[ocrCleaned]
            if (cleanedExact != null) {
                results.add(
                    InferredDrug(
                        name = cleanedExact,
                        dosage = lineDosage,
                        confidence = computeDictionaryConfidence(0.86, inActiveSection, lineDosage != null),
                        sourceLine = line,
                        inferenceSource = InferenceSource.OPENCV_OCR_DICTIONARY
                    )
                )
                continue
            }

            if (ocrCleaned.length >= 6) {
                val maxDist = if (ocrCleaned.length >= 9) 2 else 1
                val fuzzyMatch = findClosestGeneric(ocrCleaned, maxDist)
                if (fuzzyMatch != null) {
                    results.add(
                        InferredDrug(
                            name = fuzzyMatch,
                            dosage = lineDosage,
                            confidence = computeDictionaryConfidence(0.80, inActiveSection, lineDosage != null),
                            sourceLine = line,
                            inferenceSource = InferenceSource.OPENCV_OCR_DICTIONARY
                        )
                    )
                }
            }
        }

        return results
    }

    private fun extractPatternCandidate(
        line: String,
        lineDosage: String?,
        inActiveSection: Boolean
    ): InferredDrug? {
        if (lineDosage == null && !inActiveSection) return null

        val match = DRUG_DOSAGE_PATTERN.find(line)
        val rawCandidate = match?.groupValues?.getOrNull(1)?.trim()
            ?: if (inActiveSection) line.split(":", "-", "(").firstOrNull()?.trim() else null

        if (rawCandidate.isNullOrBlank()) return null
        val cleaned = rawCandidate
            .replace(Regex("^(contains|each|tablet|capsule|active|ingredient|ingredients|usp|bp|ip)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()

        if (cleaned.length < 4 || cleaned.length > 40) return null
        if (!cleaned.any { it.isLetter() }) return null

        val lowerWords = cleaned.lowercase().split(TOKEN_SPLIT_REGEX).filter { it.isNotEmpty() }
        if (lowerWords.isEmpty() || lowerWords.all { EXCIPIENT_AND_NOISE_WORDS.contains(it) }) {
            return null
        }
        // Require at least one plausible pharmaceutical suffix or active-section context + dosage
        val hasPharmaSuffix = lowerWords.any { word ->
            PHARMA_SUFFIXES.any { suffix -> word.endsWith(suffix) }
        }
        if (!hasPharmaSuffix && !(inActiveSection && lineDosage != null)) {
            return null
        }

        val displayName = cleaned.split(Regex("\\s+"))
            .joinToString(" ") { part ->
                part.lowercase().replaceFirstChar { ch -> ch.titlecase() }
            }

        val confidence = when {
            hasPharmaSuffix && lineDosage != null -> 0.74
            inActiveSection && lineDosage != null -> 0.70
            else -> 0.60
        }

        return InferredDrug(
            name = displayName,
            dosage = lineDosage,
            confidence = confidence,
            sourceLine = line,
            inferenceSource = InferenceSource.OPENCV_OCR_PATTERN
        )
    }

    private fun mergeCandidate(
        map: MutableMap<String, InferredDrug>,
        candidate: InferredDrug
    ) {
        val key = candidate.name.lowercase()
        val existing = map[key]
        if (existing == null) {
            map[key] = candidate
        } else {
            val bestConfidence = maxOf(existing.confidence, candidate.confidence)
            val bestDosage = existing.dosage ?: candidate.dosage
            val bestSource = if (candidate.confidence > existing.confidence) candidate.sourceLine else existing.sourceLine
            map[key] = existing.copy(
                dosage = bestDosage,
                confidence = bestConfidence,
                sourceLine = bestSource
            )
        }
    }

    private fun computeDictionaryConfidence(
        base: Double,
        inActiveSection: Boolean,
        hasDosage: Boolean
    ): Double {
        var score = base
        if (inActiveSection) score += 0.05
        if (hasDosage) score += 0.04
        return score.coerceAtMost(0.99)
    }

    private fun extractDosage(line: String): String? {
        val match = DOSAGE_REGEX.find(line) ?: return null
        return match.value.replace(Regex("\\s+"), " ").trim()
    }

    private fun normalizeForTokenMatching(text: String): String =
        text.lowercase().replace(Regex("[^a-z0-9\\s/-]"), " ")

    private fun normalizeOcrDigitsInWord(token: String): String =
        token
            .replace('0', 'o')
            .replace('1', 'l')
            .replace('5', 's')

    private fun containsWholeWord(haystack: String, needle: String): Boolean {
        val pattern = Regex("(^|\\s)${Regex.escape(needle)}(\\s|$)")
        return pattern.containsMatchIn(haystack)
    }

    private fun findClosestGeneric(token: String, maxDistance: Int): String? {
        var bestMatch: String? = null
        var bestDistance = maxDistance + 1
        for ((key, canonical) in GENERIC_DRUG_MAP) {
            if (kotlin.math.abs(key.length - token.length) > maxDistance) continue
            val dist = levenshtein(token, key)
            if (dist < bestDistance) {
                bestDistance = dist
                bestMatch = canonical
            }
        }
        return bestMatch
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                dp[j] = if (a[i - 1] == b[j - 1]) {
                    prev
                } else {
                    1 + min(prev, min(dp[j], dp[j - 1]))
                }
                prev = temp
            }
        }
        return dp[b.length]
    }

    companion object {
        private val TOKEN_SPLIT_REGEX = Regex("[\\s/,;:()\\[\\]-]+")
        private val DOSAGE_REGEX = Regex(
            "\\b\\d+(?:\\.\\d+)?\\s*(?:mg|mcg|ug|µg|g|ml|iu|%)\\b(?:\\s*/\\s*\\d*\\s*(?:ml|g|tablet|cap|5ml))?",
            RegexOption.IGNORE_CASE
        )
        private val DRUG_DOSAGE_PATTERN = Regex(
            "^([A-Za-z][A-Za-z\\s-]{2,35}?)\\s+\\d+(?:\\.\\d+)?\\s*(?:mg|mcg|ug|g|ml|iu|%)\\b",
            RegexOption.IGNORE_CASE
        )

        private val ACTIVE_SECTION_HEADERS = listOf(
            "active ingredient",
            "active ingredients",
            "composition",
            "each tablet contains",
            "each capsule contains",
            "each film-coated tablet contains",
            "each 5 ml contains",
            "drug facts",
            "generic name",
            "contains:"
        )

        private val INACTIVE_SECTION_HEADERS = listOf(
            "inactive ingredient",
            "inactive ingredients",
            "excipients",
            "other information",
            "storage",
            "keep out of reach",
            "manufactured by",
            "distributed by"
        )

        private val PHARMA_SUFFIXES = listOf(
            "cillin", "mycin", "cycline", "floxacin", "prazole", "statin",
            "pril", "sartan", "dipine", "olol", "tidine", "setron",
            "profen", "phen", "zole", "vir", "mide", "done", "mine", "zine", "pam"
        )

        private val EXCIPIENT_AND_NOISE_WORDS = setOf(
            "tablet", "tablets", "capsule", "capsules", "syrup", "suspension",
            "usp", "bp", "ip", "ep", "lactose", "starch", "cellulose", "magnesium",
            "stearate", "titanium", "dioxide", "gelatin", "sucrose", "sorbitol",
            "water", "purified", "sodium", "chloride", "potassium", "calcium",
            "store", "below", "room", "temperature", "keep", "reach", "children",
            "expiry", "batch", "mfg", "date", "dose", "dosage", "directions",
            "adults", "warnings", "warning", "purpose", "uses", "relief", "pain",
            "fever", "contains", "each", "film", "coated", "oral", "daily",
            "pharma", "pharmaceuticals", "healthcare", "laboratories", "limited"
        )

        private val GENERIC_DRUGS = listOf(
            "Acetaminophen", "Paracetamol", "Ibuprofen", "Aspirin", "Naproxen",
            "Diclofenac", "Aceclofenac", "Ketorolac", "Meloxicam", "Celecoxib",
            "Amoxicillin", "Clavulanic Acid", "Azithromycin", "Ciprofloxacin",
            "Levofloxacin", "Doxycycline", "Metronidazole", "Cefixime",
            "Cephalexin", "Cefuroxime", "Clarithromycin", "Erythromycin",
            "Cetirizine", "Levocetirizine", "Loratadine", "Desloratadine",
            "Fexofenadine", "Diphenhydramine", "Chlorpheniramine", "Promethazine",
            "Omeprazole", "Pantoprazole", "Esomeprazole", "Rabeprazole",
            "Lansoprazole", "Famotidine", "Ranitidine", "Domperidone",
            "Ondansetron", "Metoclopramide", "Loperamide", "Bismuth Subsalicylate",
            "Metformin", "Glimepiride", "Sitagliptin", "Insulin", "Atorvastatin",
            "Rosuvastatin", "Simvastatin", "Lisinopril", "Enalapril", "Losartan",
            "Telmisartan", "Amlodipine", "Metoprolol", "Atenolol", "Propranolol",
            "Furosemide", "Hydrochlorothiazide", "Spironolactone", "Clopidogrel",
            "Warfarin", "Levothyroxine", "Prednisone", "Prednisolone",
            "Dexamethasone", "Hydrocortisone", "Montelukast", "Salbutamol",
            "Albuterol", "Budesonide", "Fluticasone", "Dextromethorphan",
            "Guaifenesin", "Bromhexine", "Ambroxol", "Pseudoephedrine",
            "Phenylephrine", "Oxymetazoline", "Alprazolam", "Diazepam",
            "Sertraline", "Fluoxetine", "Escitalopram", "Gabapentin",
            "Pregabalin", "Tramadol", "Sildenafil", "Tadalafil",
            "Albendazole", "Mebendazole", "Fluconazole", "Itraconazole",
            "Acyclovir", "Oseltamivir", "Chloroquine", "Hydroxychloroquine",
            "Vitamin C", "Ascorbic Acid", "Cholecalciferol", "Cyanocobalamin",
            "Folic Acid", "Ferrous Sulfate", "Zinc Sulfate"
        )

        private val GENERIC_DRUG_MAP: Map<String, String> =
            GENERIC_DRUGS.associateBy { it.lowercase() }

        private val BRAND_AND_ALIAS_TO_GENERIC: Map<String, String> = mapOf(
            "tylenol" to "Acetaminophen (Paracetamol)",
            "dolo" to "Paracetamol",
            "crocin" to "Paracetamol",
            "calpol" to "Paracetamol",
            "panadol" to "Paracetamol",
            "advil" to "Ibuprofen",
            "motrin" to "Ibuprofen",
            "brufen" to "Ibuprofen",
            "aleve" to "Naproxen",
            "voltaren" to "Diclofenac",
            "augmentin" to "Amoxicillin + Clavulanic Acid",
            "zithromax" to "Azithromycin",
            "cipro" to "Ciprofloxacin",
            "flagyl" to "Metronidazole",
            "zyrtec" to "Cetirizine",
            "claritin" to "Loratadine",
            "allegra" to "Fexofenadine",
            "benadryl" to "Diphenhydramine",
            "prilosec" to "Omeprazole",
            "nexium" to "Esomeprazole",
            "protonix" to "Pantoprazole",
            "pepcid" to "Famotidine",
            "zofran" to "Ondansetron",
            "imodium" to "Loperamide",
            "pepto bismol" to "Bismuth Subsalicylate",
            "glucophage" to "Metformin",
            "lipitor" to "Atorvastatin",
            "crestor" to "Rosuvastatin",
            "norvasc" to "Amlodipine",
            "synthroid" to "Levothyroxine",
            "ventolin" to "Salbutamol (Albuterol)",
            "singulair" to "Montelukast",
            "mucinex" to "Guaifenesin",
            "sudafed" to "Pseudoephedrine",
            "lasix" to "Furosemide",
            "plavix" to "Clopidogrel",
            "acetylsalicylic acid" to "Aspirin",
            "clavulanate" to "Clavulanic Acid",
            "clavulanic acid" to "Clavulanic Acid",
            "bismuth subsalicylate" to "Bismuth Subsalicylate",
            "ascorbic acid" to "Vitamin C (Ascorbic Acid)",
            "folic acid" to "Folic Acid",
            "ferrous sulfate" to "Ferrous Sulfate",
            "zinc sulfate" to "Zinc Sulfate"
        )
    }
}
