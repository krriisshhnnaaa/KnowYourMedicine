package com.example.cvbackend.opencv

import com.example.cvbackend.core.OpenCvInitializationException

/**
 * Represents the lifecycle state of the OpenCV native runtime.
 */
sealed class OpenCvState {
    /** Native library has not been loaded yet. */
    data object Uninitialized : OpenCvState()

    /** Initialization is currently in progress. */
    data object Initializing : OpenCvState()

    /** OpenCV is loaded and ready for use. */
    data class Initialized(val version: String) : OpenCvState()

    /** OpenCV failed to initialize. */
    data class Failed(val error: OpenCvInitializationException) : OpenCvState()
}
