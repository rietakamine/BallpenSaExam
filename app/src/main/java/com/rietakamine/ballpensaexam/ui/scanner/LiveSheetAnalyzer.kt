package com.rietakamine.ballpensaexam.ui.scanner

import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.rietakamine.ballpensaexam.omr.SheetDetector
import com.rietakamine.ballpensaexam.omr.template.Pt
import com.rietakamine.ballpensaexam.omr.withMats
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat

class LiveDetection(
    val frameWidth: Int,
    val frameHeight: Int,
    /** Every black square seen, in upright frame pixels. */
    val markers: List<Pt>,
    /** TL, TR, BR, BL if a plausible sheet was found. */
    val corners: List<Pt>?,
)

class LiveSheetAnalyzer(
    private val detector: SheetDetector,
    private val expectedAspect: Double,
    private val onResult: (LiveDetection) -> Unit,
) : ImageAnalysis.Analyzer {

    private var lastRun = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val now = SystemClock.elapsedRealtime()
            if (now - lastRun < MIN_INTERVAL_MS) return
            lastRun = now

            val result = withMats {
                val gray = image.toGrayMat().track()
                val upright = when (image.imageInfo.rotationDegrees) {
                    90 -> Mat().track().also { Core.rotate(gray, it, Core.ROTATE_90_CLOCKWISE) }
                    180 -> Mat().track().also { Core.rotate(gray, it, Core.ROTATE_180) }
                    270 -> Mat().track().also { Core.rotate(gray, it, Core.ROTATE_90_COUNTERCLOCKWISE) }
                    else -> gray
                }
                val d = detector.detect(upright, expectedAspect)
                LiveDetection(upright.cols(), upright.rows(), d.markers, d.corners)
            }
            onResult(result)
        } finally {
            image.close()
        }
    }

    /** Copies the Y (luma) plane into a grayscale Mat, honouring row stride. */
    private fun ImageProxy.toGrayMat(): Mat {
        val plane = planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val mat = Mat(height, width, CvType.CV_8UC1)
        val row = ByteArray(width)
        for (r in 0 until height) {
            buffer.position(r * rowStride)
            buffer.get(row, 0, width)
            mat.put(r, 0, row)
        }
        return mat
    }

    private companion object {
        const val MIN_INTERVAL_MS = 200L
    }
}