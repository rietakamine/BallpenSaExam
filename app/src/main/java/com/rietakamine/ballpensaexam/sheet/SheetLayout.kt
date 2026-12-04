package com.rietakamine.ballpensaexam.sheet

import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.omr.template.Pt
import com.rietakamine.ballpensaexam.omr.template.SheetTemplate

/**
 * What the person asked for.
 * ZIPGRADE = the standard sheet (up to 50 questions, A-C, A-D or A-E).
 * EVALBEE = the compact sheet (up to 60 questions, A-C or A-D).
 * These are the scanner's TemplateType names; none of it is printed on the sheet.
 */
data class SheetOptions(
    val template: TemplateType,
    val questionCount: Int,
    val choiceCount: Int = template.choicesPerQuestion,
    val examTitle: String = "",
) {
    val minChoices: Int get() = SheetTemplate.MIN_CHOICES
    val maxChoices: Int get() = template.choicesPerQuestion

    init {
        require(questionCount in 1..template.maxQuestions) {
            "questionCount must be 1..${template.maxQuestions}, was $questionCount"
        }
        require(choiceCount in minChoices..maxChoices) {
            "choiceCount must be $minChoices..$maxChoices, was $choiceCount"
        }
    }

    val lastChoiceLetter: Char get() = 'A' + (choiceCount - 1)

    val printableTitle: String
        get() = examTitle.replace(Regex("\\s+"), " ").trim().take(MAX_TITLE_CHARS)

    companion object {
        const val MAX_TITLE_CHARS = 80
    }
}

enum class BubbleKind { ANSWER, STUDENT_ID, VERSION }

/**
 * One printed bubble. Centre is in reference pixels, the same space as the scanner's template.
 * ANSWER: row = 0-based question, column = 0-based choice.
 * STUDENT_ID: row = 0-based printed row, column = digit position.
 * VERSION: row = version index, column = 0.
 */
data class Bubble(val kind: BubbleKind, val row: Int, val column: Int, val centre: Pt)

data class Marker(val centre: Pt, val size: Double)

data class RectShape(
    val left: Double, val top: Double, val right: Double, val bottom: Double,
    val strokeWidth: Double, val gray: Int, val cornerRadius: Double = 0.0,
)

data class LineShape(
    val x1: Double, val y1: Double, val x2: Double, val y2: Double,
    val strokeWidth: Double, val gray: Int,
)

enum class SheetTextAlign { LEFT, CENTER, RIGHT }

/**
 * [y] is the vertical centre of the capital letters, not the baseline.
 * [maxWidth] shrinks the text to fit, then trims it.
 */
data class TextShape(
    val text: String,
    val x: Double,
    val y: Double,
    val size: Double,
    val align: SheetTextAlign = SheetTextAlign.LEFT,
    val bold: Boolean = false,
    val gray: Int = 0,
    val maxWidth: Double? = null,
    val letterSpacing: Float = 0f,
)

/** Everything to draw, in reference pixels. No Android types, so JVM tests can inspect it. */
class SheetPlan(
    val options: SheetOptions,
    val page: SheetPage,
    val content: ContentBox,
    /** Outer radius of a bubble, stroke included. */
    val bubbleRadius: Double,
    val bubbleStroke: Double,
    val bubbleGray: Int,
    val markers: List<Marker>,
    val bubbles: List<Bubble>,
    val rects: List<RectShape>,
    val lines: List<LineShape>,
    val texts: List<TextShape>,
) {
    val bubbleOutlineRadius: Double get() = bubbleRadius - bubbleStroke / 2
    val answerBubbles: List<Bubble> get() = bubbles.filter { it.kind == BubbleKind.ANSWER }
}

object SheetLayout {

    const val PRINT_NOTE = "Print at 100% / Actual size"
    const val BRAND = "BallpensaExam"
    const val FRAME_GRAY = 200

    fun build(options: SheetOptions): SheetPlan = when (options.template) {
        TemplateType.ZIPGRADE -> StandardSheetLayout.build(options)
        TemplateType.EVALBEE -> CompactSheetLayout.build(options)
        // Custom sheets are drawn by CustomSheetRenderer, not by this fixed-layout path.
        TemplateType.CUSTOM -> error("CUSTOM sheets use CustomSheetLayout / CustomSheetRenderer")
    }
}