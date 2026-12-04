package com.rietakamine.ballpensaexam.sheet

import com.rietakamine.ballpensaexam.omr.template.CompactSheetTemplate as T

/** The compact sheet: up to 60 questions in twelve runs over three columns, A-C or A-D, with a 5-digit ID grid. */
object CompactSheetLayout {

    /** Darker than the standard sheet's outline: the stroke is only about 1 px in reference space. */
    const val BUBBLE_GRAY = 110

    /** Everything printed lies inside this box. It sets the A4 print scale. */
    val CONTENT = ContentBox(left = 85.0, top = 47.0, right = 468.0, bottom = 618.0)

    private const val NUMBER_SIZE = 9.0
    private const val NUMBER_GAP = 12.0     // question number's right edge sits this far left of A
    private const val LETTER_SIZE = 8.5

    // Right edge of the marker squares; the instruction note lines up with it.
    private const val NOTE_RIGHT = 464.5

    fun build(options: SheetOptions): SheetPlan {
        val markers = mutableListOf<Marker>()
        val bubbles = mutableListOf<Bubble>()
        val rects = mutableListOf<RectShape>()
        val lines = mutableListOf<LineShape>()
        val texts = mutableListOf<TextShape>()

        // The scanner flattens the page with all 28 squares, so they are always printed.
        T.markers.forEach { markers += Marker(it, T.MARKER_SIZE) }

        addAnswerRuns(options, bubbles, texts)
        addStudentId(bubbles, rects, lines, texts)
        addNote(texts)
        addFooter(options, texts)

        return SheetPlan(
            options = options,
            page = SheetPage.a4(CONTENT),
            content = CONTENT,
            bubbleRadius = T.BUBBLE_RADIUS,
            bubbleStroke = T.BUBBLE_STROKE,
            bubbleGray = BUBBLE_GRAY,
            markers = markers, bubbles = bubbles, rects = rects, lines = lines, texts = texts,
        )
    }

    /** Questions 1..questionCount of the full layout. Later rows, and headers over them, are never added. */
    private fun addAnswerRuns(o: SheetOptions, bubbles: MutableList<Bubble>, texts: MutableList<TextShape>) {
        for (q in 0 until o.questionCount) {
            val run = T.run(q)
            val rowInRun = q - (run.first - 1)
            val y = T.rowY(q)

            T.questionRow(q, o.choiceCount).forEachIndexed { c, centre -> bubbles += Bubble(BubbleKind.ANSWER, q, c, centre) }
            texts += TextShape((q + 1).toString(), run.x0 - NUMBER_GAP, y, NUMBER_SIZE, SheetTextAlign.RIGHT)

            // The A-B-C(-D) header takes the slot just above the run's first row.
            if (rowInRun == 0) {
                val headerY = T.slotY(run.firstSlot - 1)
                for (c in 0 until o.choiceCount) {
                    texts += TextShape(('A' + c).toString(), run.x0 + c * T.PITCH, headerY, LETTER_SIZE, SheetTextAlign.CENTER)
                }
            }
        }
        // Label for the answer area, in the free slots between the ID grid and question 1.
        texts += TextShape("Answers", T.X_COL1 + 1.5 * T.PITCH, T.Y0 + T.SLOT * 12.5, 8.0, SheetTextAlign.CENTER, gray = 60)
    }

    /** The scanner always reads the ID grid, so it is always printed. */
    private fun addStudentId(
        bubbles: MutableList<Bubble>,
        rects: MutableList<RectShape>,
        lines: MutableList<LineShape>,
        texts: MutableList<TextShape>,
    ) {
        for (c in 0 until T.ID_COLUMNS) for (r in 0 until T.ID_ROWS) {
            bubbles += Bubble(BubbleKind.STUDENT_ID, r, c, T.idBubble(c, r))
        }
        T.ID_ROW_DIGITS.forEachIndexed { r, digit ->
            texts += TextShape(digit.toString(), T.X_COL1 - NUMBER_GAP, T.idBubble(0, r).y, NUMBER_SIZE, SheetTextAlign.RIGHT)
        }

        texts += TextShape("ID number", T.X_COL1 + 2 * T.PITCH, T.slotY(0), 8.0, SheetTextAlign.CENTER, gray = 60)

        // Write-in boxes one slot above the digit rows, one per column. Kept short so the
        // line stays clear of the first row of bubbles.
        val boxY = T.slotY(1)
        val left = T.X_COL1 - T.PITCH / 2
        val right = T.X_COL1 + (T.ID_COLUMNS - 1) * T.PITCH + T.PITCH / 2
        rects += RectShape(left, boxY - 6.2, right, boxY + 6.2, 0.8, SheetLayout.FRAME_GRAY)
        for (k in 1 until T.ID_COLUMNS) {
            val x = left + k * T.PITCH
            lines += LineShape(x, boxY - 6.2, x, boxY + 6.2, 0.8, SheetLayout.FRAME_GRAY)
        }
    }

    /**
     * No Name / Exam / Date table: the space above the answer area is left blank so anyone can
     * add their own header or place the sheet inside their own template.
     */
    private fun addNote(texts: MutableList<TextShape>) {
        texts += TextShape("Shade circles fully. Erase mistakes cleanly.", NOTE_RIGHT, 110.0, 7.0, SheetTextAlign.RIGHT, gray = 70)
    }

    private fun addFooter(o: SheetOptions, texts: MutableList<TextShape>) {
        texts += TextShape(SheetLayout.PRINT_NOTE, 92.0, 603.0, 7.5)
        texts += TextShape("${o.questionCount} questions  \u2022  A\u2013${o.lastChoiceLetter}", 92.0, 612.0, 6.5, gray = 70)
        texts += TextShape(SheetLayout.BRAND, 459.0, 606.0, 11.0, SheetTextAlign.RIGHT, bold = true, letterSpacing = 0.06f)
    }
}