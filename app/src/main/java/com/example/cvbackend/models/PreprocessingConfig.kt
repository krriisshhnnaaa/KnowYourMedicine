package com.example.cvbackend.models

import com.example.cvbackend.core.InvalidConfigurationException

/**
 * Supported color spaces for OpenCV matrix conversion and preprocessing.
 */
enum class ColorSpace {
    RGBA,
    RGB,
    BGR,
    GRAY
}

/**
 * Configuration for the image preprocessing pipeline.
 *
 * @property targetWidth Optional target width in pixels (must be > 0 if set).
 * @property targetHeight Optional target height in pixels (must be > 0 if set).
 * @property maintainAspectRatio If true and both target dimensions are set, fits within bounds preserving aspect ratio.
 * @property targetColorSpace Desired output color space after preprocessing.
 * @property normalize If true, normalizes pixel values to [0.0, 255.0] (or [0.0, 1.0] when [floatOutput] is true).
 * @property floatOutput If true, converts matrix depth to 32-bit float (`CV_32F`) after normalization.
 * @property denoiseKernelSize Optional odd positive Gaussian kernel size (>= 3) for initial noise reduction.
 */
data class PreprocessingConfig(
    val targetWidth: Int? = null,
    val targetHeight: Int? = null,
    val maintainAspectRatio: Boolean = true,
    val targetColorSpace: ColorSpace = ColorSpace.RGBA,
    val normalize: Boolean = false,
    val floatOutput: Boolean = false,
    val denoiseKernelSize: Int? = null
) {
    /** Validates all configuration constraints, throwing [InvalidConfigurationException] on invalid values. */
    fun validate() {
        if (targetWidth != null && targetWidth <= 0) {
            throw InvalidConfigurationException("targetWidth must be > 0, got $targetWidth", stage = "Preprocessing")
        }
        if (targetHeight != null && targetHeight <= 0) {
            throw InvalidConfigurationException("targetHeight must be > 0, got $targetHeight", stage = "Preprocessing")
        }
        if ((targetWidth == null) != (targetHeight == null)) {
            throw InvalidConfigurationException(
                "targetWidth and targetHeight must both be specified or both null",
                stage = "Preprocessing"
            )
        }
        if (denoiseKernelSize != null && (denoiseKernelSize < 3 || denoiseKernelSize % 2 == 0)) {
            throw InvalidConfigurationException(
                "denoiseKernelSize must be an odd integer >= 3, got $denoiseKernelSize",
                stage = "Preprocessing"
            )
        }
    }
}
