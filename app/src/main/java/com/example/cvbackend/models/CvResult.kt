package com.example.cvbackend.models

import com.example.cvbackend.core.CvErrorCode
import com.example.cvbackend.core.CvException

/**
 * Metadata describing a completed image processing operation.
 *
 * @property durationMs Total wall-clock processing time in milliseconds.
 * @property inputWidth Width of the input image in pixels.
 * @property inputHeight Height of the input image in pixels.
 * @property outputWidth Width of the output image in pixels (or 0 if no raster output).
 * @property outputHeight Height of the output image in pixels (or 0 if no raster output).
 * @property appliedStages Ordered list of pipeline stages executed.
 */
data class ProcessingMetadata(
    val durationMs: Long,
    val inputWidth: Int,
    val inputHeight: Int,
    val outputWidth: Int = inputWidth,
    val outputHeight: Int = inputHeight,
    val appliedStages: List<String> = emptyList()
)

/**
 * Discriminated result wrapper for all computer vision backend operations.
 */
sealed class CvResult<out T> {

    /**
     * Represents a successful processing outcome.
     */
    data class Success<out T>(
        val data: T,
        val metadata: ProcessingMetadata
    ) : CvResult<T>()

    /**
     * Represents a failed processing outcome with structured diagnostics.
     */
    data class Error(
        val errorCode: CvErrorCode,
        val message: String,
        val cause: Throwable? = null,
        val stage: String? = null
    ) : CvResult<Nothing>()

    val isSuccess: Boolean get() = this is Success
    val isError: Boolean get() = this is Error

    /** Returns the data if [Success], or `null` if [Error]. */
    fun getOrNull(): T? = (this as? Success)?.data

    /** Returns the data if [Success], or throws a [CvException] if [Error]. */
    fun getOrThrow(): T = when (this) {
        is Success -> data
        is Error -> throw (cause as? CvException)
            ?: CvException(errorCode = errorCode, message = message, stage = stage, cause = cause)
    }

    /** Transforms the success value while preserving [ProcessingMetadata] or propagating [Error]. */
    inline fun <R> map(transform: (T) -> R): CvResult<R> = when (this) {
        is Success -> Success(transform(data), metadata)
        is Error -> this
    }

    /** Invokes [action] if this result is [Success]. */
    inline fun onSuccess(action: (T, ProcessingMetadata) -> Unit): CvResult<T> {
        if (this is Success) action(data, metadata)
        return this
    }

    /** Invokes [action] if this result is [Error]. */
    inline fun onError(action: (Error) -> Unit): CvResult<T> {
        if (this is Error) action(this)
        return this
    }

    companion object {
        /** Creates an [Error] result from any [Throwable]. */
        fun fromThrowable(throwable: Throwable, defaultStage: String? = null): Error {
            return if (throwable is CvException) {
                Error(
                    errorCode = throwable.errorCode,
                    message = throwable.message,
                    cause = throwable,
                    stage = throwable.stage ?: defaultStage
                )
            } else {
                Error(
                    errorCode = CvErrorCode.PROCESSING_FAILED,
                    message = throwable.message ?: throwable::class.java.simpleName,
                    cause = throwable,
                    stage = defaultStage
                )
            }
        }
    }
}
