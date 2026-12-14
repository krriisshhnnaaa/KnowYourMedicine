package com.example.cvbackend.core

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Abstraction over Kotlin Coroutine dispatchers to keep all computer vision
 * operations off the Android main thread while remaining deterministic in unit tests.
 */
interface DispatcherProvider {
    /** Main thread dispatcher (only for lightweight callbacks if needed). */
    val main: CoroutineDispatcher

    /** CPU-bound dispatcher for OpenCV matrix math, filtering, and detection. */
    val default: CoroutineDispatcher

    /** I/O-bound dispatcher for loading cascades, reading/writing image bytes, etc. */
    val io: CoroutineDispatcher
}

/**
 * Production [DispatcherProvider] backed by standard [Dispatchers].
 */
object DefaultDispatcherProvider : DispatcherProvider {
    override val main: CoroutineDispatcher get() = Dispatchers.Main.immediate
    override val default: CoroutineDispatcher get() = Dispatchers.Default
    override val io: CoroutineDispatcher get() = Dispatchers.IO
}
