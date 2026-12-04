package com.rietakamine.ballpensaexam.omr

import org.opencv.core.Mat

/**
 * OpenCV Mats live in native memory, so the GC won't free them promptly.
 * Wrap a block in withMats and call .track() on every temporary Mat.
 * Anything NOT tracked (e.g. a Mat you return) stays alive for the caller.
 */
class MatScope {
    private val mats = mutableListOf<Mat>()
    fun <T : Mat> T.track(): T = also { mats += it }
    fun releaseAll() = mats.forEach { it.release() }
}

inline fun <R> withMats(block: MatScope.() -> R): R {
    val scope = MatScope()
    try {
        return scope.block()
    } finally {
        scope.releaseAll()
    }
}