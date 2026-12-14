package com.example.cvbackend.core

import android.util.Log

/**
 * Severity levels for [CvLogger].
 */
enum class CvLogLevel {
    DEBUG,
    INFO,
    WARN,
    ERROR
}

/**
 * Logging abstraction for the computer vision backend so callers can plug in
 * Logcat, Timber, Crashlytics, or a test logger without coupling to Android framework APIs.
 */
interface CvLogger {
    /** Logs a debug message. */
    fun d(tag: String, message: String)

    /** Logs an informational message. */
    fun i(tag: String, message: String)

    /** Logs a warning message with an optional throwable. */
    fun w(tag: String, message: String, throwable: Throwable? = null)

    /** Logs an error message with an optional throwable. */
    fun e(tag: String, message: String, throwable: Throwable? = null)
}

/**
 * Default [CvLogger] backed by [android.util.Log].
 *
 * @property minLevel Minimum log level to emit.
 * @property prefix Prefix prepended to all Logcat tags.
 */
class LogcatCvLogger(
    private val minLevel: CvLogLevel = CvLogLevel.DEBUG,
    private val prefix: String = "CvBackend"
) : CvLogger {

    override fun d(tag: String, message: String) {
        if (minLevel <= CvLogLevel.DEBUG) {
            Log.d("$prefix:$tag", message)
        }
    }

    override fun i(tag: String, message: String) {
        if (minLevel <= CvLogLevel.INFO) {
            Log.i("$prefix:$tag", message)
        }
    }

    override fun w(tag: String, message: String, throwable: Throwable?) {
        if (minLevel <= CvLogLevel.WARN) {
            if (throwable != null) {
                Log.w("$prefix:$tag", message, throwable)
            } else {
                Log.w("$prefix:$tag", message)
            }
        }
    }

    override fun e(tag: String, message: String, throwable: Throwable?) {
        if (minLevel <= CvLogLevel.ERROR) {
            if (throwable != null) {
                Log.e("$prefix:$tag", message, throwable)
            } else {
                Log.e("$prefix:$tag", message)
            }
        }
    }
}

/**
 * No-op [CvLogger] suitable for unit tests or silent production builds.
 */
object NoOpCvLogger : CvLogger {
    override fun d(tag: String, message: String) = Unit
    override fun i(tag: String, message: String) = Unit
    override fun w(tag: String, message: String, throwable: Throwable?) = Unit
    override fun e(tag: String, message: String, throwable: Throwable?) = Unit
}
