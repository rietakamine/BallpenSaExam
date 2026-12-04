package com.rietakamine.ballpensaexam.omr.template

/**
 * Single source of truth for the compact sheet (up to 60 questions, A-E).
 *
 * Reference space: the 551 x 640 image the scanner's EvalBeeTemplate was measured from.
 * Origin top-left, y pointing down. Rows sit on a uniform "slot" grid: slot n is at
 * Y0 + SLOT * n, and every "A B C D" header takes one slot.
 *
 * Read by:
 *  - CompactSheetLayout, to draw the sheet
 *  - EvalBeeTemplate, to build the scanner's TemplateSpec (see NOT_APPLIED_scanner_proposal)
 */
object CompactSheetTemplate {

    // ---- Grid -------------------------------------------------------------------------
    const val Y0 = 128.0
    const val SLOT = 15.26
    const val PITCH = 15.25          // distance between A, B, C, D and between ID columns
    const val X_COL1 = 131.0
    const val X_COL2 = 252.0
    const val X_COL3 = 375.0

    fun slotY(slot: Int): Double = Y0 + SLOT * slot

    // ---- Registration squares ---------------------------------------------------------
    /** All 28 squares are the same size. Measured at about 10-11 px on the reference image. */
    const val MARKER_SIZE = 11.0
    const val MARKER_ROWS = 7
    const val MARKER_PITCH_Y = 76.33
    val markerColumns: List<Double> = listOf(92.0, 214.33, 336.67, 459.0)

    /** TL, TR, BR, BL, exactly as the scanner expects. */
    val corners: List<Pt> = listOf(Pt(92.0, 128.0), Pt(459.0, 128.0), Pt(459.0, 586.0), Pt(92.0, 586.0))

    /** Every square, column by column, in the scanner's order. All 28 are always printed. */
    val markers: List<Pt> = markerColumns.flatMap { x -> List(MARKER_ROWS) { row -> Pt(x, Y0 + row * MARKER_PITCH_Y) } }

    // ---- Answer bubbles ---------------------------------------------------------------
    /** Outer radius of a printed bubble, stroke included. This is the scanner's bubbleRadius. */
    const val BUBBLE_RADIUS = 6.0
    const val BUBBLE_STROKE = 1.2
    const val BUBBLE_OUTLINE_RADIUS = BUBBLE_RADIUS - BUBBLE_STROKE / 2

    /** The widest row: A-E. Narrower sheets (A-C, A-D) just leave the right-hand positions unprinted. */
    const val CHOICES = 5
    const val MIN_CHOICES = 3
    const val MAX_QUESTIONS = 60

    /** A run of consecutive questions. [first] is 1-based, [firstSlot] is the slot of its first row. */
    class Run(val first: Int, val count: Int, val x0: Double, val firstSlot: Int)

    val runs: List<Run> = listOf(
        Run(1, 5, X_COL1, 15), Run(6, 5, X_COL1, 21), Run(11, 4, X_COL1, 27),
        Run(15, 6, X_COL2, 1), Run(21, 5, X_COL2, 8), Run(26, 5, X_COL2, 14),
        Run(31, 5, X_COL2, 20), Run(36, 5, X_COL2, 26),
        Run(41, 5, X_COL3, 1), Run(46, 5, X_COL3, 7),
        Run(51, 5, X_COL3, 13), Run(56, 5, X_COL3, 19),
    )

    private val runsByNumber: List<Run> = runs.sortedBy { it.first }

    /** The run holding [question] (0-based). */
    fun run(question: Int): Run {
        require(question in 0 until MAX_QUESTIONS) { "question index out of range: $question" }
        return runsByNumber.last { it.first - 1 <= question }
    }

    fun rowY(question: Int): Double {
        val r = run(question)
        return slotY(r.firstSlot + (question - (r.first - 1)))
    }

    /**
     * Bubble centres of one question, A first. The scanner always asks for all [CHOICES];
     * the sheet generator passes 3 or 4 to print an A-C or A-D sheet (the rest stays blank paper).
     */
    fun questionRow(question: Int, choices: Int = CHOICES): List<Pt> {
        require(choices in MIN_CHOICES..CHOICES) { "choices must be $MIN_CHOICES..$CHOICES, was $choices" }
        return bubbleRow(run(question).x0, PITCH, choices, rowY(question))
    }

    // ---- ID grid ----------------------------------------------------------------------
    const val ID_COLUMNS = 5
    const val ID_ROWS = 10
    const val ID_FIRST_SLOT = 2

    /** Digits 0..9 from top to bottom. */
    val ID_ROW_DIGITS: List<Int> = (0..9).toList()

    fun idBubble(column: Int, row: Int): Pt = Pt(X_COL1 + column * PITCH, slotY(ID_FIRST_SLOT + row))
}