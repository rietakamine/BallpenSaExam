package com.rietakamine.ballpensaexam.sheet

import com.rietakamine.ballpensaexam.omr.template.SheetTemplate

/** The standard sheet: up to 50 questions in five blocks of ten, A-D or A-E, with ID grid and version strip. */
object StandardSheetLayout {

    const val BUBBLE_GRAY = 179

    /** Vertical centre of the A-B-C-D-E header letters above the upper and lower blocks. */
    const val HEADER_Y_TOP = 411.0
    const val HEADER_Y_BOTTOM = 1177.0

    /** Everything printed lies inside this box. It sets the A4 print scale. */
    val CONTENT = ContentBox(left = 152.0, top = 135.0, right = 1552.0, bottom = 2075.0)

    private const val NUMBER_SIZE = 44.0
    private const val NUMBER_GAP = 38.0     // question number's right edge sits this far left of A
    private const val LETTER_SIZE = 42.0

    // Right edge the instruction note lines up with.
    private const val NOTE_RIGHT = 1420.0

    fun build(options: SheetOptions): SheetPlan {
        val markers = mutableListOf<Marker>()
        val bubbles = mutableListOf<Bubble>()
        val rects = mutableListOf<RectShape>()
        val lines = mutableListOf<LineShape>()
        val texts = mutableListOf<TextShape>()

        // The scanner flattens the page with all twelve squares, so they are always printed.
        SheetTemplate.edgeMarkers.forEach { markers += Marker(it, SheetTemplate.EDGE_MARKER_SIZE) }
        SheetTemplate.innerMarkers.forEach { markers += Marker(it, SheetTemplate.INNER_MARKER_SIZE) }

        addAnswerRows(options, bubbles, texts)
        addStudentId(bubbles, rects, lines, texts)
        addVersionStrip(bubbles, rects, texts)
        addNote(texts)
        addFooter(options, texts)

        return SheetPlan(
            options = options,
            page = SheetPage.a4(CONTENT),
            content = CONTENT,
            bubbleRadius = SheetTemplate.BUBBLE_RADIUS,
            bubbleStroke = SheetTemplate.BUBBLE_STROKE,
            bubbleGray = BUBBLE_GRAY,
            markers = markers, bubbles = bubbles, rects = rects, lines = lines, texts = texts,
        )
    }

    /** Rows 1..questionCount of the full layout. Rows past that are never added. */
    private fun addAnswerRows(o: SheetOptions, bubbles: MutableList<Bubble>, texts: MutableList<TextShape>) {
        for (q in 0 until o.questionCount) {
            val block = SheetTemplate.block(q)
            val y = SheetTemplate.rowY(q)

            SheetTemplate.questionRow(q, o.choiceCount).forEachIndexed { c, centre ->
                bubbles += Bubble(BubbleKind.ANSWER, q, c, centre)
            }
            texts += TextShape((q + 1).toString(), block.x0 - NUMBER_GAP, y, NUMBER_SIZE, SheetTextAlign.RIGHT)

            // Column letters go above the first row of each block that has any rows.
            if (q % SheetTemplate.ROWS_PER_BLOCK == 0) {
                val headerY = if (block.isUpper) HEADER_Y_TOP else HEADER_Y_BOTTOM
                for (c in 0 until o.choiceCount) {
                    texts += TextShape(('A' + c).toString(), block.x0 + c * block.pitch, headerY, LETTER_SIZE, SheetTextAlign.CENTER)
                }
            }
        }
    }

    /** The scanner always reads the ID grid, so it is always printed. */
    private fun addStudentId(
        bubbles: MutableList<Bubble>,
        rects: MutableList<RectShape>,
        lines: MutableList<LineShape>,
        texts: MutableList<TextShape>,
    ) {
        for (c in 0 until SheetTemplate.ID_COLUMNS) for (r in 0 until SheetTemplate.ID_ROWS) {
            bubbles += Bubble(BubbleKind.STUDENT_ID, r, c, SheetTemplate.idBubble(c, r))
        }
        SheetTemplate.ID_ROW_DIGITS.forEachIndexed { r, digit ->
            texts += TextShape(digit.toString(), SheetTemplate.ID_X0 - NUMBER_GAP, SheetTemplate.idBubble(0, r).y, NUMBER_SIZE, SheetTextAlign.RIGHT)
        }

        val lastColumnX = SheetTemplate.ID_X0 + (SheetTemplate.ID_COLUMNS - 1) * SheetTemplate.ID_COLUMN_PITCH
        val frameLeft = SheetTemplate.ID_X0 - 32.0
        val frameRight = lastColumnX + 32.0
        val frameTop = SheetTemplate.Y_TOP - 41.0
        val frameBottom = SheetTemplate.Y_TOP + (SheetTemplate.ID_ROWS - 1) * SheetTemplate.ROW_PITCH + 40.0
        rects += RectShape(frameLeft, frameTop, frameRight, frameBottom, 4.0, SheetLayout.FRAME_GRAY)

        // Write-in boxes above the grid, one per digit column.
        val boxLeft = SheetTemplate.ID_X0 - SheetTemplate.ID_COLUMN_PITCH / 2
        val boxRight = lastColumnX + SheetTemplate.ID_COLUMN_PITCH / 2
        val boxTop = frameTop - 70.0
        rects += RectShape(boxLeft, boxTop, boxRight, frameTop, 4.0, SheetLayout.FRAME_GRAY)
        for (k in 1 until SheetTemplate.ID_COLUMNS) {
            val x = boxLeft + k * SheetTemplate.ID_COLUMN_PITCH
            lines += LineShape(x, boxTop, x, frameTop, 4.0, SheetLayout.FRAME_GRAY)
        }
        texts += TextShape("Student ID", frameLeft, 340.0, 32.0, gray = 60)
    }

    private fun addVersionStrip(
        bubbles: MutableList<Bubble>,
        rects: MutableList<RectShape>,
        texts: MutableList<TextShape>,
    ) {
        for (i in 0 until SheetTemplate.KEY_CHOICES) {
            val centre = SheetTemplate.versionBubble(i)
            bubbles += Bubble(BubbleKind.VERSION, i, 0, centre)
            texts += TextShape(('A' + i).toString(), centre.x, centre.y - 43.0, 30.0, SheetTextAlign.CENTER)
        }
        val bottom = SheetTemplate.KEY_Y0 + (SheetTemplate.KEY_CHOICES - 1) * SheetTemplate.KEY_PITCH + 36.0
        rects += RectShape(SheetTemplate.KEY_X - 48.0, 352.0, SheetTemplate.KEY_X + 51.0, bottom, 4.0, SheetLayout.FRAME_GRAY)
        texts += TextShape("Version", SheetTemplate.KEY_X, 376.0, 22.0, SheetTextAlign.CENTER, gray = 60)
    }

    /**
     * No Name / Exam / Date table: the space above the answer area is left blank so anyone can
     * add their own header or place the sheet inside their own template.
     */
    private fun addNote(texts: MutableList<TextShape>) {
        texts += TextShape("Shade circles fully. Erase mistakes cleanly.", NOTE_RIGHT, 350.0, 26.0, SheetTextAlign.RIGHT, gray = 70)
    }

    private fun addFooter(o: SheetOptions, texts: MutableList<TextShape>) {
        texts += TextShape(SheetLayout.PRINT_NOTE, 282.0, 2022.0, 30.0)
        texts += TextShape("${o.questionCount} questions  \u2022  A\u2013${o.lastChoiceLetter}", 282.0, 2060.0, 24.0, gray = 70)
        texts += TextShape(SheetLayout.BRAND, 1405.0, 2034.0, 44.0, SheetTextAlign.RIGHT, bold = true, letterSpacing = 0.06f)
    }
}