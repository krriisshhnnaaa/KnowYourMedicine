package com.example.cvbackend.core

/**
 * Standardized error codes emitted by the computer vision backend.
 */
enum class CvErrorCode {
    /** OpenCV native library has not been initialized yet. */
    OPENCV_NOT_INITIALIZED,

    /** OpenCV native library failed to load or initialize. */
    OPENCV_INIT_FAILED,

    /** Provided image input (Bitmap, Mat, or ByteArray) is null, empty, recycled, or malformed. */
    INVALID_IMAGE_INPUT,

    /** Configuration parameters (kernel size, thresholds, dimensions, etc.) are invalid. */
    INVALID_CONFIGURATION,

    /** Requested color space or channel layout is not supported by the operation. */
    UNSUPPORTED_COLOR_SPACE,

    /** An unexpected OpenCV or runtime failure occurred during image processing. */
    PROCESSING_FAILED,

    /** Processing was cancelled via coroutine cancellation. */
    OPERATION_CANCELLED,

    /** Attempted to use a resource that has already been released or disposed. */
    RESOURCE_DISPOSED
}
