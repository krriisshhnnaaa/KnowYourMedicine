package com.example.cvbackend.utils

import com.example.cvbackend.core.InvalidImageInputException
import org.opencv.core.Mat

/**
 * Executes [block] with this [Mat] (or any subclass such as `MatOfPoint`, `MatOfPoint2f`,
 * `MatOfRect`, `MatOfByte`) and guarantees [Mat.release] is called in a `finally` block.
 * Prevents native C++ heap leaks on Android.
 */
inline fun <M : Mat, T> M.use(block: (M) -> T): T {
    try {
        return block(this)
    } finally {
        release()
    }
}

/**
 * Releases every [Mat] in this collection safely, ignoring already-empty matrices.
 */
fun Iterable<Mat>.releaseAll() {
    forEach { mat ->
        runCatching { mat.release() }
    }
}

/**
 * Returns `true` if the [Mat] has a valid native pointer and non-zero dimensions.
 */
fun Mat?.isValid(): Boolean {
    return this != null && nativeObjAddr != 0L && !empty() && rows() > 0 && cols() > 0
}

/**
 * Ensures this [Mat] is non-null, non-empty, and has positive dimensions.
 *
 * @throws InvalidImageInputException if validation fails.
 */
fun Mat?.requireValid(name: String = "Mat"): Mat {
    if (this == null) {
        throw InvalidImageInputException("$name must not be null")
    }
    if (nativeObjAddr == 0L) {
        throw InvalidImageInputException("$name has been released or has an invalid native handle")
    }
    if (empty() || rows() <= 0 || cols() <= 0) {
        throw InvalidImageInputException("$name must be non-empty with positive dimensions (${cols()}x${rows()})")
    }
    return this
}
