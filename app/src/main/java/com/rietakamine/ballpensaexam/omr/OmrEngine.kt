package com.rietakamine.ballpensaexam.omr

import android.graphics.Bitmap
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.omr.template.WarpGeometry
import com.rietakamine.ballpensaexam.omr.template.spec
import org.opencv.android.Utils
import org.opencv.core.Mat

/** Call from a background dispatcher. */
class OmrEngine(private val config: OmrConfig = OmrConfig()) {
    private val detector = SheetDetector(config)
    private val warper = SheetWarper(config, detector)
    private val locator = GridLocator(config)
    private val reader = BubbleReader(config)

    fun process(frame: Mat, template: TemplateType, questionCount: Int): OmrOutcome = withMats {
        val spec = template.spec()

        val gray = Mat().track().also { OmrImage.toGray(frame, it) }
        val corners = detector.detect(gray, spec.aspect).corners
            ?: return@withMats OmrOutcome.SheetNotFound

        val geometry = WarpGeometry(spec, config.warpWidth)
        val flat = warper.flatten(frame, corners, spec, geometry)
        val flatMat = flat.image.track()
        val flatGray = Mat().track().also { OmrImage.toGray(flatMat, it) }
        val bin = OmrImage.binarize(flatGray, geometry.bubbleRadius, config).track()

        val grid = locator.locate(bin, spec, geometry, questionCount)
        val reading = reader.read(bin, grid, spec.idRowDigits)

        val bitmap = Bitmap.createBitmap(flatMat.cols(), flatMat.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(flatMat, bitmap)

        val needsAttention = reading.idHasProblem ||
                AnswerMark.MULTIPLE in reading.answers ||
                !flat.flattened
        val marks = reading.fills.map { row ->
            row.foldIndexed(0) { i, mask, fill -> if (fill >= config.markMinFill) mask or (1 shl i) else mask }
        }
        OmrOutcome.Success(
            OmrResult(
                studentId = reading.studentId,
                answers = reading.answers,
                needsAttention = needsAttention,
                warped = bitmap,
                geometry = geometry,
                markersMatched = flat.markersMatched,
                markersExpected = flat.markersExpected,
                keyVersion = reading.keyVersion,
                grid = grid,
                marks = marks,
            )
        )
    }

    /**
     * Re-finds bubble centres on a saved flattened sheet, so review screens and emailed
     * images draw circles exactly where the reader looked.
     */
    fun locateGrid(sheet: Bitmap, template: TemplateType, questionCount: Int): ResolvedGrid = withMats {
        val spec = template.spec()
        val geometry = WarpGeometry(spec, config.warpWidth)
        val mat = Mat().track().also { Utils.bitmapToMat(sheet, it) }
        val gray = Mat().track().also { OmrImage.toGray(mat, it) }
        val bin = OmrImage.binarize(gray, geometry.bubbleRadius, config).track()
        locator.locate(bin, spec, geometry, questionCount)
    }
}