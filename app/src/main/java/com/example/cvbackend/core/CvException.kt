package com.example.cvbackend.core

/**
 * Base exception for all computer vision backend errors.
 *
 * @property errorCode Machine-readable error classification.
 * @property stage Optional pipeline stage name where the failure occurred.
 */
open class CvException(
    val errorCode: CvErrorCode,
    override val message: String,
    val stage: String? = null,
    override val cause: Throwable? = null
) : RuntimeException(message, cause)

/**
 * Thrown when OpenCV fails to initialize or is used before initialization completes.
 */
class OpenCvInitializationException(
    errorCode: CvErrorCode = CvErrorCode.OPENCV_INIT_FAILED,
    message: String,
    cause: Throwable? = null
) : CvException(errorCode = errorCode, message = message, stage = "OpenCvInit", cause = cause)

/**
 * Thrown when an input image fails validation (e.g., recycled Bitmap, empty Mat, invalid dimensions).
 */
class InvalidImageInputException(
    message: String,
    stage: String? = "InputValidation",
    cause: Throwable? = null
) : CvException(
    errorCode = CvErrorCode.INVALID_IMAGE_INPUT,
    message = message,
    stage = stage,
    cause = cause
)

/**
 * Thrown when a processing configuration has invalid parameters.
 */
class InvalidConfigurationException(
    message: String,
    stage: String? = "ConfigValidation",
    cause: Throwable? = null
) : CvException(
    errorCode = CvErrorCode.INVALID_CONFIGURATION,
    message = message,
    stage = stage,
    cause = cause
)

/**
 * Thrown when an OpenCV processing operation fails at runtime.
 */
class ImageProcessingException(
    message: String,
    stage: String? = null,
    errorCode: CvErrorCode = CvErrorCode.PROCESSING_FAILED,
    cause: Throwable? = null
) : CvException(
    errorCode = errorCode,
    message = message,
    stage = stage,
    cause = cause
)
