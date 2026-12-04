package com.rietakamine.ballpensaexam.omr.template

/**
 * Single source of truth for the standard sheet (up to 50 questions, A-E).
 *
 * Reference space: a 1700 x 2200 canvas, origin top-left, y pointing down.
 *
 * Read by:
 *  - StandardSheetLayout, to draw the sheet
 *  - ZipGradeTemplate, to build the scanner's TemplateSpec (see NOT_APPLIED_scanner_proposal)
 *
 * Only numbers the scanner depends on live here. Purely cosmetic furniture (header box,
 * labels, footer) is positioned in SheetLayout because the scanner never reads it.
 */
object SheetTemplate {

    // ---- Reference space --------------------------------------------------------------
    // Page size and print scale are not part of the template: the scanner works from the
    // marker squares and their aspect ratio only. SheetPage maps this space onto A4.
    const val REF_WIDTH = 1700.0
    const val REF_HEIGHT = 2200.0

    // ---- Registration squares ---------------------------------------------------------
    /** The six squares on the left and right page edges (top, middle, bottom). */
    const val EDGE_MARKER_SIZE = 46.0

    /**
     * The six smaller squares in the inner columns. Measured from the reference sheet at
     * about 35 px; the scanner accepts anything from 0.55x to 1.7x of EDGE_MARKER_SIZE.
     */
    const val INNER_MARKER_SIZE = 35.5

    /** TL, TR, BR, BL, exactly as the scanner expects. */
    val corners: List<Pt> = listOf(
        Pt(175.0, 158.0), Pt(1529.0, 158.0), Pt(1529.0, 2006.0), Pt(175.0, 2006.0),
    )

    val edgeMarkers: List<Pt> = listOf(
        Pt(175.0, 158.0), Pt(1529.0, 158.0),
        Pt(175.0, 1083.0), Pt(1529.0, 1083.0),
        Pt(175.0, 2006.0), Pt(1529.0, 2006.0),
    )

    val innerMarkers: List<Pt> = listOf(
        Pt(708.0, 410.0), Pt(1085.0, 412.0),
        Pt(708.0, 1177.0), Pt(1085.0, 1177.0),
        Pt(708.0, 1932.0), Pt(1085.0, 1932.0),
    )

    /** Every square, in the scanner's order. All twelve are always printed. */
    val markers: List<Pt> = edgeMarkers + innerMarkers

    // ---- Answer bubbles ---------------------------------------------------------------
    /** Outer radius of a printed bubble, stroke included. This is the scanner's bubbleRadius. */
    const val BUBBLE_RADIUS = 24.0
    const val BUBBLE_STROKE = 4.0

    /** Radius of the stroke's centre line. */
    const val BUBBLE_OUTLINE_RADIUS = BUBBLE_RADIUS - BUBBLE_STROKE / 2

    const val ROW_PITCH = 69.95
    const val Y_TOP = 471.0       // first row of the upper blocks and of the ID grid
    const val Y_BOTTOM = 1242.0   // first row of the lower blocks

    const val ROWS_PER_BLOCK = 10
    const val MIN_CHOICES = 3
    const val MAX_CHOICES = 5
    const val MAX_QUESTIONS = 50

    /** A run of 10 questions. [first] is the 1-based number of its first question. */
    class Block(val first: Int, val x0: Double, val pitch: Double, val y0: Double) {
        val isUpper: Boolean get() = y0 == Y_TOP
    }

    /** Questions run 1-10 bottom-left, 11-20 top-middle, 21-30 bottom-middle, 31-40 top-right, 41-50 bottom-right. */
    val blocks: List<Block> = listOf(
        Block(1, 390.0, 60.0, Y_BOTTOM),
        Block(11, 773.0, 59.6, Y_TOP),
        Block(21, 773.0, 59.6, Y_BOTTOM),
        Block(31, 1152.0, 59.8, Y_TOP),
        Block(41, 1152.0, 59.8, Y_BOTTOM),
    )

    /** [question] is 0-based. */
    fun block(question: Int): Block = blocks[question / ROWS_PER_BLOCK]

    fun rowY(question: Int): Double = block(question).y0 + (question % ROWS_PER_BLOCK) * ROW_PITCH

    /** Bubble centres of one question, A first. Pass 3 for an A-C row, 4 for A-D. */
    fun questionRow(question: Int, choices: Int = MAX_CHOICES): List<Pt> {
        require(question in 0 until MAX_QUESTIONS) { "question index out of range: $question" }
        val b = block(question)
        return bubbleRow(b.x0, b.pitch, choices, rowY(question))
    }

    // ---- Student ID grid --------------------------------------------------------------
    const val ID_COLUMNS = 5
    const val ID_ROWS = 10
    const val ID_X0 = 390.0
    const val ID_COLUMN_PITCH = 60.0

    /** Rows are printed 1,2,...,9,0 from top to bottom. */
    val ID_ROW_DIGITS: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 0)

    fun idBubble(column: Int, row: Int): Pt = Pt(ID_X0 + column * ID_COLUMN_PITCH, Y_TOP + row * ROW_PITCH)

    // ---- Version bubbles (left strip) -------------------------------------------------
    const val KEY_CHOICES = 5
    const val KEY_X = 213.0
    const val KEY_Y0 = 467.0
    const val KEY_PITCH = 87.5

    fun versionBubble(index: Int): Pt = Pt(KEY_X, KEY_Y0 + index * KEY_PITCH)
}