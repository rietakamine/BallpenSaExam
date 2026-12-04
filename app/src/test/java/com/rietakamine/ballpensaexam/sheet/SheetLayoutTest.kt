package com.rietakamine.ballpensaexam.sheet

import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.omr.template.CompactSheetTemplate
import com.rietakamine.ballpensaexam.omr.template.CustomSheetLayout
import com.rietakamine.ballpensaexam.omr.template.CustomSheetParams
import com.rietakamine.ballpensaexam.omr.template.CustomSheetSettings
import com.rietakamine.ballpensaexam.omr.template.EvalBeeTemplate
import com.rietakamine.ballpensaexam.omr.template.KeyShading
import com.rietakamine.ballpensaexam.omr.template.Pt
import com.rietakamine.ballpensaexam.omr.template.SheetTemplate
import com.rietakamine.ballpensaexam.omr.template.TemplateSpec
import com.rietakamine.ballpensaexam.omr.template.ZipGradeTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Local JVM test. It never touches PdfDocument: it checks the plan the PDF is drawn from,
 * against the scanner's own TemplateSpec objects, which is exactly what the scanner reads.
 *
 * The fixed sheets (standard, compact) go through SheetLayout. The BSE sheet (TemplateType.CUSTOM)
 * has no fixed spec and is drawn by CustomSheetRenderer, so it is covered separately at the end.
 *
 * Put this at app/src/test/java/com/rietakamine/ballpensaexam/sheet/SheetLayoutTest.kt.
 */
class SheetLayoutTest {

    private val eps = 1e-9

    private val standard = TemplateType.ZIPGRADE
    private val compact = TemplateType.EVALBEE

    /** Sheets with a fixed layout. CUSTOM (BSE) is sized per exam and is tested separately. */
    private val fixedTemplates = listOf(standard, compact)

    private fun specOf(t: TemplateType): TemplateSpec =
        if (t == compact) EvalBeeTemplate.spec else ZipGradeTemplate.spec

    // ---- Questions 1-15 match the scanner, on both sheets --------------------------------

    @Test
    fun standardBubbleCentresMatchScannerForQuestions1To15() {
        for (choices in 4..5) {
            checkQuestions(SheetOptions(standard, questionCount = 15, choiceCount = choices))
        }
    }

    @Test
    fun compactBubbleCentresMatchScannerForQuestions1To15() {
        checkQuestions(SheetOptions(compact, questionCount = 15))
    }

    @Test
    fun compactFiveChoicesMatchScanner() {
        checkQuestions(SheetOptions(compact, questionCount = 15, choiceCount = 5))
    }

    private fun checkQuestions(options: SheetOptions) {
        val plan = SheetLayout.build(options)
        val spec = specOf(options.template)
        val drawn = plan.answerBubbles
        assertEquals(options.questionCount * options.choiceCount, drawn.size)
        for (b in drawn) {
            val expected = spec.questions[b.row][b.column]
            val label = "${options.template} Q${b.row + 1} choice ${'A' + b.column}"
            assertEquals("$label x", expected.x, b.centre.x, eps)
            assertEquals("$label y", expected.y, b.centre.y, eps)

            // The same position survives the trip onto the A4 page and back.
            val onPage = plan.page.toPage(b.centre)
            assertEquals("$label page x", expected.x * plan.page.scale + plan.page.offsetX, onPage.x, eps)
            assertEquals("$label page y", expected.y * plan.page.scale + plan.page.offsetY, onPage.y, eps)
            val back = plan.page.toRef(onPage)
            assertEquals("$label back x", expected.x, back.x, 1e-7)
            assertEquals("$label back y", expected.y, back.y, 1e-7)
        }
    }

    @Test
    fun everyQuestionCountMatchesScanner() {
        for (t in fixedTemplates) {
            val spec = specOf(t)
            for (n in 1..t.maxQuestions) {
                val drawn = SheetLayout.build(SheetOptions(t, n)).answerBubbles
                assertEquals(n * t.choicesPerQuestion, drawn.size)
                for (b in drawn) assertEquals(spec.questions[b.row][b.column], b.centre)
            }
        }
    }

    @Test
    fun fifteenQuestionSheetIsFirstFifteenRowsOfTwenty() {
        for (t in fixedTemplates) {
            val fifteen = SheetLayout.build(SheetOptions(t, 15)).answerBubbles
            val firstFifteenOfTwenty = SheetLayout.build(SheetOptions(t, 20)).answerBubbles.filter { it.row < 15 }
            assertEquals(firstFifteenOfTwenty, fifteen)
        }
    }

    // ---- Unused rows and choices ---------------------------------------------------------

    @Test
    fun standardUnusedRowsAreNotDrawn() {
        val plan = SheetLayout.build(SheetOptions(standard, 15))
        assertTrue(plan.answerBubbles.none { it.row >= 15 })
        assertTrue(plan.texts.none { it.text == "16" })
        // Questions 1-15 sit in the lower-left and upper-middle blocks only, so no header
        // letters may appear over the lower-middle block.
        assertTrue(plan.texts.none { it.y == StandardSheetLayout.HEADER_Y_BOTTOM && it.x > 700.0 })
    }

    @Test
    fun compactUnusedRowsAndHeadersAreNotDrawn() {
        val plan = SheetLayout.build(SheetOptions(compact, 15))
        assertTrue(plan.answerBubbles.none { it.row >= 15 })
        assertTrue(plan.texts.none { it.text == "16" })
        // Question 16 starts nothing, and run 21-25 (first slot 8, header slot 7) is unused.
        val unusedHeaderY = CompactSheetTemplate.slotY(7)
        assertTrue(plan.texts.none { it.y == unusedHeaderY && it.x > 240.0 && it.x < 330.0 })
    }

    @Test
    fun fourChoiceStandardSheetOmitsColumnE() {
        val plan = SheetLayout.build(SheetOptions(standard, questionCount = 10, choiceCount = 4))
        assertTrue(plan.answerBubbles.none { it.column == 4 })
        assertTrue(plan.texts.none { it.text == "E" && it.y == StandardSheetLayout.HEADER_Y_BOTTOM })
    }

    @Test
    fun compactSheetRejectsTooManyChoices() {
        val tooMany = compact.choicesPerQuestion + 1
        var rejected = false
        try {
            SheetOptions(compact, questionCount = 10, choiceCount = tooMany)
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    // ---- Everything the scanner reads besides answers ------------------------------------

    @Test
    fun allRegistrationSquaresAreAlwaysPrinted() {
        for (t in fixedTemplates) {
            val spec = specOf(t)
            for (n in intArrayOf(1, 10, 15, 20, t.maxQuestions)) {
                val markers = SheetLayout.build(SheetOptions(t, n)).markers
                assertEquals(spec.markers, markers.map { it.centre })
            }
        }
        // Standard: the six edge squares are the scanner's markerSize, the inner six are smaller.
        val std = SheetLayout.build(SheetOptions(standard, 10)).markers
        std.take(6).forEach { assertEquals(ZipGradeTemplate.spec.markerSize, it.size, eps) }
        // Compact: all 28 are the scanner's markerSize.
        SheetLayout.build(SheetOptions(compact, 10)).markers
            .forEach { assertEquals(EvalBeeTemplate.spec.markerSize, it.size, eps) }
    }

    @Test
    fun studentIdGridsMatchScanner() {
        for (t in fixedTemplates) {
            val ids = SheetLayout.build(SheetOptions(t, 10)).bubbles.filter { it.kind == BubbleKind.STUDENT_ID }
            assertEquals(50, ids.size)
            for (b in ids) assertEquals(specOf(t).idColumns[b.column][b.row], b.centre)
        }
    }

    @Test
    fun standardVersionBubblesMatchScanner() {
        val versions = SheetLayout.build(SheetOptions(standard, 10)).bubbles.filter { it.kind == BubbleKind.VERSION }
        assertEquals(ZipGradeTemplate.spec.keyVersion, versions.sortedBy { it.row }.map { it.centre })
    }

    @Test
    fun compactSheetHasNoVersionBubbles() {
        assertTrue(SheetLayout.build(SheetOptions(compact, 10)).bubbles.none { it.kind == BubbleKind.VERSION })
        assertTrue(EvalBeeTemplate.spec.keyVersion.isEmpty())
    }

    // ---- Shared templates agree with the scanner's current specs -------------------------

    @Test
    fun sharedStandardTemplateAgreesWithScannerSpec() {
        val spec = ZipGradeTemplate.spec
        assertEquals(spec.corners, SheetTemplate.corners)
        assertEquals(spec.markers, SheetTemplate.markers)
        assertEquals(spec.markerSize, SheetTemplate.EDGE_MARKER_SIZE, eps)
        assertEquals(spec.bubbleRadius, SheetTemplate.BUBBLE_RADIUS, eps)
        assertEquals(spec.idRowDigits, SheetTemplate.ID_ROW_DIGITS)
    }

    @Test
    fun sharedCompactTemplateAgreesWithScannerSpec() {
        val spec = EvalBeeTemplate.spec
        assertEquals(spec.corners, CompactSheetTemplate.corners)
        assertEquals(spec.markers, CompactSheetTemplate.markers)
        assertEquals(spec.markerSize, CompactSheetTemplate.MARKER_SIZE, eps)
        assertEquals(spec.bubbleRadius, CompactSheetTemplate.BUBBLE_RADIUS, eps)
        assertEquals(spec.idRowDigits, CompactSheetTemplate.ID_ROW_DIGITS)
        assertEquals(spec.questions.size, CompactSheetTemplate.MAX_QUESTIONS)
    }

    // ---- A4 ------------------------------------------------------------------------------

    @Test
    fun pagesAreA4() {
        for (t in fixedTemplates) {
            val page = SheetLayout.build(SheetOptions(t, 10)).page
            assertEquals(595, page.widthPt)
            assertEquals(842, page.heightPt)
        }
    }

    @Test
    fun contentStaysInsideA4MarginsAndIsCentred() {
        for (t in fixedTemplates) {
            val plan = SheetLayout.build(SheetOptions(t, 10))
            val c = plan.content
            val topLeft = plan.page.toPage(Pt(c.left, c.top))
            val bottomRight = plan.page.toPage(Pt(c.right, c.bottom))
            val m = SheetPage.MARGIN_PT
            assertTrue("$t left", topLeft.x >= m - 1e-6)
            assertTrue("$t top", topLeft.y >= m - 1e-6)
            assertTrue("$t right", bottomRight.x <= SheetPage.A4_WIDTH_PT - m + 1e-6)
            assertTrue("$t bottom", bottomRight.y <= SheetPage.A4_HEIGHT_PT - m + 1e-6)
            // Centred.
            assertEquals("$t centre x", SheetPage.A4_WIDTH_PT / 2.0, (topLeft.x + bottomRight.x) / 2, 1e-6)
            assertEquals("$t centre y", SheetPage.A4_HEIGHT_PT / 2.0, (topLeft.y + bottomRight.y) / 2, 1e-6)
        }
    }

    @Test
    fun everyPrintedShapeLiesInsideItsContentBox() {
        for (t in fixedTemplates) {
            val plan = SheetLayout.build(SheetOptions(t, t.maxQuestions))
            val c = plan.content
            for (m in plan.markers) {
                val h = m.size / 2
                assertTrue("$t marker", c.contains(m.centre.x - h, m.centre.y - h) && c.contains(m.centre.x + h, m.centre.y + h))
            }
            for (b in plan.bubbles) {
                val r = plan.bubbleRadius
                assertTrue("$t bubble", c.contains(b.centre.x - r, b.centre.y - r) && c.contains(b.centre.x + r, b.centre.y + r))
            }
            for (r in plan.rects) assertTrue("$t rect", c.contains(r.left, r.top) && c.contains(r.right, r.bottom))
            for (l in plan.lines) assertTrue("$t line", c.contains(l.x1, l.y1) && c.contains(l.x2, l.y2))
        }
    }

    @Test
    fun uniformScaleKeepsTheScannersAspectRatio() {
        for (t in fixedTemplates) {
            val spec = specOf(t)
            val page = SheetLayout.build(SheetOptions(t, 10)).page
            val tl = page.toPage(spec.corners[0])
            val tr = page.toPage(spec.corners[1])
            val bl = page.toPage(spec.corners[3])
            assertEquals("$t aspect", spec.aspect, (tr.x - tl.x) / (bl.y - tl.y), 1e-9)
        }
    }

    @Test
    fun everySheetCarriesThePrintNote() {
        for (t in fixedTemplates) {
            assertTrue(SheetLayout.build(SheetOptions(t, 20)).texts.any { it.text == SheetLayout.PRINT_NOTE })
        }
    }

    // ---- BSE (TemplateType.CUSTOM) -------------------------------------------------------

    @Test
    fun fixedLayoutRefusesTheBseSheet() {
        var refused = false
        try {
            SheetLayout.build(SheetOptions(TemplateType.CUSTOM, questionCount = 10, choiceCount = 4))
        } catch (e: IllegalStateException) {
            refused = true
        }
        assertTrue(refused)
    }

    @Test
    fun bseSheetAlwaysAcceptsAnyIdLength() {
        for (digits in intArrayOf(2, 3, 4, 5)) {
            val spec = CustomSheetLayout(CustomSheetParams(questions = 20, choices = 4, idDigits = digits)).spec
            assertEquals("$digits columns", digits, spec.idColumns.size)
            assertEquals("$digits columns accept 1 digit", 1, spec.idMinDigits)
        }
    }

    @Test
    fun bseSheetIgnoresAnOldFullLengthIdSetting() {
        // Exams saved before the "shortest ID" option was removed stored the full length.
        val spec = CustomSheetLayout(CustomSheetParams(questions = 20, choices = 4, idDigits = 5, idMinDigits = 5)).spec
        assertEquals(1, spec.idMinDigits)
    }

    @Test
    fun bseSheetWithoutIdGridHasNoIdColumns() {
        val spec = CustomSheetLayout(CustomSheetParams(questions = 10, choices = 4, idDigits = 0)).spec
        assertTrue(spec.idColumns.isEmpty())
        assertEquals(0, spec.idMinDigits)
    }

    @Test
    fun bseSettingsAlwaysProduceAnyLengthParams() {
        for (digits in intArrayOf(0, 2, 3, 4, 5)) {
            val settings = CustomSheetSettings(choices = 4, idDigits = digits)
            assertEquals(if (digits == 0) 0 else 1, settings.toParams(20).idMinDigits)
            assertEquals(digits, settings.withIdDigits(digits).idDigits)
        }
        // A stale value passed by older callers changes nothing.
        assertEquals(1, CustomSheetSettings(idDigits = 5, idMinDigits = 5).toParams(20).idMinDigits)
    }

    @Test
    fun bseSheetHasOneBubbleRowPerQuestionAndChoice() {
        val spec = CustomSheetLayout(CustomSheetParams(questions = 37, choices = 5, idDigits = 4)).spec
        assertEquals(37, spec.questions.size)
        assertTrue(spec.questions.all { it.size == 5 })
    }

    // ---- Answer key sheets ---------------------------------------------------------------

    @Test
    fun keyShadingMarksTheRightBubbles() {
        // Q1 = A, Q2 = B or D (either accepted), Q3 blank.
        val shading = KeyShading(masks = listOf(0b0001, 0b1010, 0), versionIndex = 1)
        assertTrue(shading.isMarked(0, 0))
        assertFalse(shading.isMarked(0, 1))
        assertTrue(shading.isMarked(1, 1))
        assertTrue(shading.isMarked(1, 3))
        assertFalse(shading.isMarked(1, 0))
        for (c in 0..4) assertFalse(shading.isMarked(2, c))
    }

    @Test
    fun keyShadingIgnoresQuestionsPastTheKey() {
        val shading = KeyShading(masks = listOf(0b0001))
        assertFalse(shading.isMarked(5, 0))
        assertFalse(shading.isMarked(-1, 0))
    }

    @Test
    fun everyKeyShadingTargetExistsOnTheFixedSheets() {
        // What the key sheet fills must be a bubble that is actually printed (and that the scanner reads).
        for (t in fixedTemplates) {
            val plan = SheetLayout.build(SheetOptions(t, 20))
            val shading = KeyShading(masks = List(20) { 1 shl (it % plan.options.choiceCount) }, versionIndex = 0)
            val filled = plan.bubbles.filter {
                when (it.kind) {
                    BubbleKind.ANSWER -> shading.isMarked(it.row, it.column)
                    BubbleKind.VERSION -> shading.versionIndex == it.row
                    BubbleKind.STUDENT_ID -> false
                }
            }
            val answers = filled.filter { it.kind == BubbleKind.ANSWER }
            assertEquals("$t one filled bubble per question", 20, answers.size)
            if (t == standard) assertEquals(1, filled.count { it.kind == BubbleKind.VERSION })
        }
    }
}