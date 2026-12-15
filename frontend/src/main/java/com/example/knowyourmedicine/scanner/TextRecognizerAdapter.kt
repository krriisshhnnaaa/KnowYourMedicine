package com.example.knowyourmedicine.scanner

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Abstraction for extracting text lines from an OpenCV-preprocessed [Bitmap].
 * Decouples ML Kit from [MedicineScanProcessor] for deterministic unit testing.
 */
interface TextRecognizerAdapter {
    suspend fun recognizeTextLines(bitmap: Bitmap): List<String>
}

/**
 * On-device ML Kit Latin text recognizer applied after OpenCV enhancement.
 */
class MlKitTextRecognizerAdapter : TextRecognizerAdapter {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recognizeTextLines(bitmap: Bitmap): List<String> =
        suspendCancellableCoroutine { continuation ->
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val lines = visionText.textBlocks
                        .flatMap { block -> block.lines }
                        .map { it.text.trim() }
                        .filter { it.isNotEmpty() }
                    if (continuation.isActive) {
                        continuation.resume(lines)
                    }
                }
                .addOnFailureListener { exception ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception)
                    }
                }
        }
}
