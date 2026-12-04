package com.rietakamine.ballpensaexam.omr

import android.graphics.Bitmap
import com.rietakamine.ballpensaexam.domain.model.AnswerMark
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.omr.template.Pt
import com.rietakamine.ballpensaexam.omr.template.TemplateSpec
import com.rietakamine.ballpensaexam.omr.template.WarpGeometry
import com.rietakamine.ballpensaexam.omr.template.spec
import org.opencv.android.Utils
import org.opencv.core.Mat

/**
 * Call from a background dispatcher.
 *
 * One engine serves every sheet type. Custom sheets need looser detection settings
 * ([OmrConfig.forCustomSheet]), so each spec is read with the pipeline that matches its type.
 */
class OmrEngine(
    private val config: OmrConfig = OmrConfig(),
    private val customConfig: OmrConfig = OmrConfig.forCustomSheet(),
) {
    private class Pipeline(val config: OmrConfig) {
        val detector = SheetDetector(config)
        val warper = SheetWarper(config, detector)
        val locator = GridLocator(config)
        val reader = BubbleReader(config)
    }

    private val standard = Pipeline(config)
    private val custom by lazy { Pipeline(customConfig) }

    private fun pipelineFor(spec: TemplateSpec) =
        if (spec.type == TemplateType.CUSTOM) custom else standard

    /** Fixed templates only. For CUSTOM exams pass the spec (GradingSetup.spec). */
    fun process(frame: Mat, template: TemplateType, questionCount: Int): OmrOutcome =
        process(frame, template.spec(), questionCount)

    fun process(frame: Mat, spec: TemplateSpec, questionCount: Int): OmrOutcome = withMats {
        val p = pipelineFor(spec)

        val gray = Mat().track().also { OmrImage.toGray(frame, it) }
        val corners = p.detector.detect(gray, spec.aspect).corners
            ?: return@withMats OmrOutcome.SheetNotFound

        val geometry = WarpGeometry(spec, spec.warpWidth ?: p.config.warpWidth)
        val flat = flattenRightWayUp(p, frame, corners, spec, geometry)
        val flatMat = flat.image.track()
        val flatGray = Mat().track().also { OmrImage.toGray(flatMat, it) }
        val bin = OmrImage.binarize(flatGray, geometry.bubbleRadius, p.config).track()

        val grid = p.locator.locate(bin, spec, geometry, questionCount)
        val reading = p.reader.read(bin, grid, spec.idRowDigits, spec.idMinDigits)

        val bitmap = Bitmap.createBitmap(flatMat.cols(), flatMat.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(flatMat, bitmap)

        val needsAttention = reading.idHasProblem ||
                AnswerMark.MULTIPLE in reading.answers ||
                !flat.flattened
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
                marks = reading.shaded.questions,
                shaded = reading.shaded,
            )
        )
    }

    /**
     * Re-reads a saved flattened sheet: re-finds bubble centres (so review screens draw circles
     * exactly where the reader looked) and which bubbles are shaded (so the overlay can mark
     * only those).
     */
    fun analyze(sheet: Bitmap, template: TemplateType, questionCount: Int): SheetAnalysis =
        analyze(sheet, template.spec(), questionCount)

    fun analyze(sheet: Bitmap, spec: TemplateSpec, questionCount: Int): SheetAnalysis = withMats {
        val p = pipelineFor(spec)
        val geometry = WarpGeometry(spec, spec.warpWidth ?: p.config.warpWidth)
        val mat = Mat().track().also { Utils.bitmapToMat(sheet, it) }
        val gray = Mat().track().also { OmrImage.toGray(mat, it) }
        val bin = OmrImage.binarize(gray, geometry.bubbleRadius, p.config).track()
        val grid = p.locator.locate(bin, spec, geometry, questionCount)
        SheetAnalysis(grid, p.reader.read(bin, grid, spec.idRowDigits, spec.idMinDigits).shaded)
    }

    /**
     * The corner finder cannot tell top from bottom, so a sheet photographed upside down is
     * flattened wrong. The registration squares are not mirror-symmetric, so a wrong turn
     * lines up far fewer of them: when the first try matches poorly, try the sheet turned
     * 180 degrees and keep whichever matched more squares. The caller owns the result's image.
     */
    private fun flattenRightWayUp(
        p: Pipeline, frame: Mat, corners: List<Pt>, spec: TemplateSpec, geometry: WarpGeometry,
    ): FlatSheet {
        val first = p.warper.flatten(frame, corners, spec, geometry)
        if (first.markersMatched >= spec.markers.size * 0.75) return first

        val turned = listOf(corners[2], corners[3], corners[0], corners[1])
        val second = p.warper.flatten(frame, turned, spec, geometry)
        return if (second.markersMatched > first.markersMatched) {
            first.image.release()
            second
        } else {
            second.image.release()
            first
        }
    }
}
