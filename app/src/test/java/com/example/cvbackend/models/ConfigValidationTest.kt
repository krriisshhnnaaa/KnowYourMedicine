package com.example.cvbackend.models

import com.example.cvbackend.core.InvalidConfigurationException
import org.junit.Test

class ConfigValidationTest {

    @Test
    fun `valid PreprocessingConfig passes`() {
        PreprocessingConfig(
            targetWidth = 640,
            targetHeight = 480,
            denoiseKernelSize = 5
        ).validate()
    }

    @Test(expected = InvalidConfigurationException::class)
    fun `PreprocessingConfig with even denoiseKernelSize fails`() {
        PreprocessingConfig(denoiseKernelSize = 4).validate()
    }

    @Test(expected = InvalidConfigurationException::class)
    fun `PreprocessingConfig with only width set fails`() {
        PreprocessingConfig(targetWidth = 640, targetHeight = null).validate()
    }

    @Test(expected = InvalidConfigurationException::class)
    fun `GaussianBlur with even kernel fails`() {
        FilterOperation.GaussianBlur(kernelSize = 6).validate()
    }

    @Test(expected = InvalidConfigurationException::class)
    fun `EdgeDetectionConfig with invalid aperture fails`() {
        EdgeDetectionConfig(apertureSize = 9).validate()
    }

    @Test(expected = InvalidConfigurationException::class)
    fun `SegmentationConfig with even adaptiveBlockSize fails`() {
        SegmentationConfig(adaptiveBlockSize = 10).validate()
    }

    @Test(expected = InvalidConfigurationException::class)
    fun `CascadeDetectionConfig with scaleFactor lt 1 fails`() {
        CascadeDetectionConfig(scaleFactor = 1.0).validate()
    }
}
