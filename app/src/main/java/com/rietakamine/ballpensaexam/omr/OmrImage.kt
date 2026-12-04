package com.rietakamine.ballpensaexam.omr

import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

object OmrImage {
    fun toGray(src: Mat, dst: Mat) {
        when (src.channels()) {
            4 -> Imgproc.cvtColor(src, dst, Imgproc.COLOR_RGBA2GRAY)
            3 -> Imgproc.cvtColor(src, dst, Imgproc.COLOR_RGB2GRAY)
            else -> src.copyTo(dst)
        }
    }

    /** Ink = 255. The caller owns (and must release) the returned Mat. */
    fun binarize(gray: Mat, bubbleRadius: Double, config: OmrConfig): Mat = withMats {
        val blurred = Mat().track()
        Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
        var block = (bubbleRadius * 8).toInt()
        if (block % 2 == 0) block++
        val bin = Mat()
        Imgproc.adaptiveThreshold(
            blurred, bin, 255.0,
            Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY_INV,
            block, config.thresholdC
        )
        bin
    }
}