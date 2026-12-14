package com.example.cvbackend.opencv

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.cvbackend.core.CvErrorCode
import com.example.cvbackend.core.CvLogger
import com.example.cvbackend.core.DefaultDispatcherProvider
import com.example.cvbackend.core.DispatcherProvider
import com.example.cvbackend.core.LogcatCvLogger
import com.example.cvbackend.core.OpenCvInitializationException
import com.example.cvbackend.models.CvResult
import com.example.cvbackend.models.ProcessingMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.opencv.android.OpenCVLoader
import org.opencv.core.Core

/**
 * Abstraction over [OpenCVLoader] to allow deterministic unit testing of initialization
 * and failure handling without requiring native `.so` binaries on the host JVM.
 */
interface OpenCvLoaderAdapter {
    /** Attempts to load the local OpenCV native library, returning `true` on success. */
    fun initLocal(): Boolean

    /** Returns the loaded OpenCV version string. */
    fun getVersion(): String
}

/**
 * Default [OpenCvLoaderAdapter] delegating to the official OpenCV Android SDK.
 */
object DefaultOpenCvLoaderAdapter : OpenCvLoaderAdapter {
    override fun initLocal(): Boolean = OpenCVLoader.initLocal()
    override fun getVersion(): String = Core.getVersionString()
}

/**
 * Manages OpenCV Android SDK initialization, thread-safe state tracking, and lifecycle hooks.
 *
 * Designed for dependency injection or singleton use via [OpenCvManager.getInstance].
 */
class OpenCvManager(
    private val loader: OpenCvLoaderAdapter = DefaultOpenCvLoaderAdapter,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider,
    private val logger: CvLogger = LogcatCvLogger()
) : DefaultLifecycleObserver {

    private val mutex = Mutex()
    private val _state = MutableStateFlow<OpenCvState>(OpenCvState.Uninitialized)

    /** Observable state of the OpenCV runtime. */
    val state: StateFlow<OpenCvState> = _state.asStateFlow()

    /** Returns `true` if OpenCV has been successfully initialized. */
    val isInitialized: Boolean
        get() = _state.value is OpenCvState.Initialized

    /**
     * Initializes the OpenCV native library on [DispatcherProvider.io].
     * Idempotent: if already initialized, returns the cached version immediately.
     */
    suspend fun initialize(): CvResult<String> = withContext(dispatchers.io) {
        initializeSync()
    }

    /**
     * Synchronous initialization helper protected by a coroutine-safe lock.
     * Prefer [initialize] from coroutines so disk/JNI loading stays off the main thread.
     */
    suspend fun initializeSync(): CvResult<String> = mutex.withLock {
        val current = _state.value
        if (current is OpenCvState.Initialized) {
            return CvResult.Success(
                data = current.version,
                metadata = ProcessingMetadata(
                    durationMs = 0L,
                    inputWidth = 0,
                    inputHeight = 0,
                    appliedStages = listOf("OpenCvInit(cached)")
                )
            )
        }

        val startTime = System.currentTimeMillis()
        _state.value = OpenCvState.Initializing
        logger.i(TAG, "Initializing OpenCV native library...")

        return try {
            val loaded = loader.initLocal()
            if (!loaded) {
                val ex = OpenCvInitializationException(
                    errorCode = CvErrorCode.OPENCV_INIT_FAILED,
                    message = "OpenCVLoader.initLocal() returned false. Verify native .so libraries are packaged."
                )
                _state.value = OpenCvState.Failed(ex)
                logger.e(TAG, ex.message, ex)
                CvResult.fromThrowable(ex, defaultStage = "OpenCvInit")
            } else {
                val version = loader.getVersion()
                val duration = System.currentTimeMillis() - startTime
                _state.value = OpenCvState.Initialized(version)
                logger.i(TAG, "OpenCV initialized successfully (version=$version) in ${duration}ms")
                CvResult.Success(
                    data = version,
                    metadata = ProcessingMetadata(
                        durationMs = duration,
                        inputWidth = 0,
                        inputHeight = 0,
                        appliedStages = listOf("OpenCvInit")
                    )
                )
            }
        } catch (t: Throwable) {
            val ex = OpenCvInitializationException(
                errorCode = CvErrorCode.OPENCV_INIT_FAILED,
                message = "Exception while initializing OpenCV: ${t.message}",
                cause = t
            )
            _state.value = OpenCvState.Failed(ex)
            logger.e(TAG, ex.message, ex)
            CvResult.fromThrowable(ex, defaultStage = "OpenCvInit")
        }
    }

    /**
     * Verifies that OpenCV is initialized, throwing [OpenCvInitializationException] otherwise.
     */
    fun ensureInitialized() {
        when (val current = _state.value) {
            is OpenCvState.Initialized -> return
            is OpenCvState.Failed -> throw current.error
            is OpenCvState.Uninitialized,
            is OpenCvState.Initializing -> throw OpenCvInitializationException(
                errorCode = CvErrorCode.OPENCV_NOT_INITIALIZED,
                message = "OpenCV is not initialized (current state: $current). Call initialize() first."
            )
        }
    }

    /**
     * Resets the manager state (e.g., when tearing down a backend scope or in tests).
     * Note: Android's `System.loadLibrary` remains loaded in the process, so re-calling
     * [initialize] will re-verify readiness cleanly.
     */
    fun release() {
        logger.i(TAG, "Releasing OpenCvManager state")
        _state.value = OpenCvState.Uninitialized
    }

    override fun onDestroy(owner: LifecycleOwner) {
        logger.d(TAG, "LifecycleOwner destroyed; resetting OpenCvManager state")
        release()
    }

    companion object {
        private const val TAG = "OpenCvManager"

        @Volatile
        private var instance: OpenCvManager? = null

        /** Returns the process-wide default [OpenCvManager] instance. */
        fun getInstance(): OpenCvManager {
            return instance ?: synchronized(this) {
                instance ?: OpenCvManager().also { instance = it }
            }
        }
    }
}
