package com.example.cvbackend.models

import com.example.cvbackend.core.InvalidConfigurationException

/**
 * Morphological operation types supported by [FilterOperation.Morphology].
 */
enum class MorphologyType {
    ERODE,
    DILATE,
    OPEN,
    CLOSE,
    GRADIENT
}

/**
 * Represents a single image filtering or enhancement operation.
 */
sealed class FilterOperation {

    /** Validates operation parameters before execution. */
    abstract fun validate()

    /**
     * Applies Gaussian smoothing.
     * @property kernelSize Odd positive integer >= 3.
     * @property sigmaX Gaussian kernel standard deviation in X (0.0 lets OpenCV compute from kernelSize).
     */
    data class GaussianBlur(
        val kernelSize: Int = 5,
        val sigmaX: Double = 0.0
    ) : FilterOperation() {
        override fun validate() {
            if (kernelSize < 3 || kernelSize % 2 == 0) {
                throw InvalidConfigurationException("GaussianBlur kernelSize must be odd >= 3, got $kernelSize", "Filtering")
            }
            if (sigmaX < 0.0) {
                throw InvalidConfigurationException("GaussianBlur sigmaX must be >= 0, got $sigmaX", "Filtering")
            }
        }
    }

    /**
     * Applies Median blur (effective for salt-and-pepper noise).
     * @property kernelSize Odd positive integer >= 3.
     */
    data class MedianBlur(
        val kernelSize: Int = 5
    ) : FilterOperation() {
        override fun validate() {
            if (kernelSize < 3 || kernelSize % 2 == 0) {
                throw InvalidConfigurationException("MedianBlur kernelSize must be odd >= 3, got $kernelSize", "Filtering")
            }
        }
    }

    /**
     * Applies edge-preserving Bilateral filtering.
     */
    data class BilateralFilter(
        val diameter: Int = 9,
        val sigmaColor: Double = 75.0,
        val sigmaSpace: Double = 75.0
    ) : FilterOperation() {
        override fun validate() {
            if (diameter <= 0) {
                throw InvalidConfigurationException("BilateralFilter diameter must be > 0, got $diameter", "Filtering")
            }
            if (sigmaColor <= 0.0 || sigmaSpace <= 0.0) {
                throw InvalidConfigurationException("BilateralFilter sigmas must be > 0", "Filtering")
            }
        }
    }

    /**
     * Applies Contrast Limited Adaptive Histogram Equalization (CLAHE) on luminance.
     */
    data class Clahe(
        val clipLimit: Double = 2.0,
        val tileGridSize: Int = 8
    ) : FilterOperation() {
        override fun validate() {
            if (clipLimit <= 0.0) {
                throw InvalidConfigurationException("CLAHE clipLimit must be > 0, got $clipLimit", "Filtering")
            }
            if (tileGridSize <= 0) {
                throw InvalidConfigurationException("CLAHE tileGridSize must be > 0, got $tileGridSize", "Filtering")
            }
        }
    }

    /**
     * Applies global histogram equalization on luminance / grayscale channel.
     */
    data object HistogramEqualization : FilterOperation() {
        override fun validate() = Unit
    }

    /**
     * Sharpens the image using an unsharp-masking / Laplacian kernel.
     * @property strength Blending weight in [0.1, 3.0].
     */
    data class Sharpen(
        val strength: Double = 1.0
    ) : FilterOperation() {
        override fun validate() {
            if (strength <= 0.0 || strength > 5.0) {
                throw InvalidConfigurationException("Sharpen strength must be in (0.0, 5.0], got $strength", "Filtering")
            }
        }
    }

    /**
     * Adjusts linear brightness (beta) and contrast (alpha): `out = alpha * in + beta`.
     */
    data class BrightnessContrast(
        val alpha: Double = 1.0,
        val beta: Double = 0.0
    ) : FilterOperation() {
        override fun validate() {
            if (alpha < 0.0) {
                throw InvalidConfigurationException("BrightnessContrast alpha must be >= 0, got $alpha", "Filtering")
            }
        }
    }

    /**
     * Applies morphological filtering with a rectangular structuring element.
     */
    data class Morphology(
        val type: MorphologyType,
        val kernelSize: Int = 3,
        val iterations: Int = 1
    ) : FilterOperation() {
        override fun validate() {
            if (kernelSize < 1 || kernelSize % 2 == 0) {
                throw InvalidConfigurationException("Morphology kernelSize must be odd >= 1, got $kernelSize", "Filtering")
            }
            if (iterations < 1) {
                throw InvalidConfigurationException("Morphology iterations must be >= 1, got $iterations", "Filtering")
            }
        }
    }
}
