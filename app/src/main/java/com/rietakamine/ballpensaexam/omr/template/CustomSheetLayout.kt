package com.rietakamine.ballpensaexam.omr.template

import com.rietakamine.ballpensaexam.domain.model.TemplateType
import kotlin.math.ceil

/**
 * What one exam needs printed. Every field changes the sheet's size; nothing else is fixed.
 *
 * @param questions     1..100.
 * @param choices       3 = A-C, 4 = A-D, 5 = A-E.
 * @param idDigits      printed roll-ID columns, 2..5 (0 = no ID grid at all).
 * @param idMinDigits   no longer a choice: the sheet always accepts any ID length. The student
 *                      may leave columns blank at the left or right end ("12" on a 5-column grid
 *                      reads "12"). The layout ignores this value and uses 1 (0 with no ID grid).
 * @param keyVersions   0 = no key-version strip (hidden), otherwise 2..5 (A, B, C...).
 * @param rowsPerBlock  rows in one question block (5..10). 10 matches ZipGrade-style counting.
 */
data class CustomSheetParams(
    val questions: Int,
    val choices: Int,
    val idDigits: Int = 5,
    val idMinDigits: Int = if (idDigits == 0) 0 else 1,
    val keyVersions: Int = 0,
    val rowsPerBlock: Int = 10,
) {
    init {
        require(questions in 1..CustomSheetLayout.MAX_QUESTIONS) { "questions must be 1..100" }
        require(choices in 3..5) { "choices must be 3..5" }
        require(idDigits == 0 || idDigits in 2..5) { "idDigits must be 0 or 2..5" }
        require(idMinDigits in (if (idDigits == 0) 0 else 1)..idDigits) { "idMinDigits must be 1..idDigits" }
        require(keyVersions == 0 || keyVersions in 2..5) { "keyVersions must be 0 or 2..5" }
        require(rowsPerBlock in 5..10) { "rowsPerBlock must be 5..10" }
    }
}

/** Everything the sheet drawer has to paint, in reference units (y down, origin top-left). */
sealed interface SheetItem {
    data class Marker(val centre: Pt, val size: Double) : SheetItem
    data class Bubble(val centre: Pt, val radius: Double, val stroke: Double) : SheetItem

    /** [align]: -1 = text ends at [at], 0 = centred on it, 1 = starts at it. */
    data class Label(val at: Pt, val text: String, val align: Int) : SheetItem
}

/**
 * Builds a sheet from [CustomSheetParams]. One object feeds BOTH the printer (items) and the
 * scanner (spec), so they can never disagree.
 *
 * Layout idea
 *  - The sheet is a grid of PANELS: [roll ID] [key version] [questions 1-10] [11-20] ...
 *    At most 5 panels per row, balanced so the sheet stays roughly square/page-like.
 *    10 questions -> two panels side by side -> a sheet far smaller than a page.
 *  - Registration squares sit only in the empty LANES between panels (never on top of
 *    bubbles). They form a lattice, with two extra squares per lane inside every panel row,
 *    so any point on the sheet is never far from a square: that is what lets the scanner
 *    straighten a bent or crumpled sheet (thin-plate spline in SheetWarper).
 *  - The extra squares are deliberately NOT mirror-symmetric, so the engine can tell an
 *    upside-down sheet from a right-way-up one by how many squares line up.
 */
class CustomSheetLayout(val params: CustomSheetParams) {

    companion object {
        const val MAX_QUESTIONS = 100

        /** Centre-to-centre distance of bubbles, x and y. */
        const val PITCH = 24.0
        const val BUBBLE_RADIUS = 8.5
        const val BUBBLE_STROKE = 1.5
        const val MARKER_SIZE = 16.0

        /** Width of the empty lane that carries registration squares. */
        const val GUTTER = 30.0

        /** Room left of each panel for question numbers / digit labels. */
        const val LABEL_W = 28.0

        private const val MAX_PANELS_PER_ROW = 5

        /** Where the extra squares sit inside a panel row (fraction of its height). 0.25 and 0.60 are not mirror images. */
        private val INNER_MARKER_FRACTIONS = doubleArrayOf(0.25, 0.60)

        /** Wanted bubble radius in the flattened image, in pixels. */
        private const val TARGET_BUBBLE_PX = 14.0
    }

    // ---- Panels -----------------------------------------------------------------------

    private sealed class Panel(val width: Double, val rows: Int) {
        class Id(digits: Int) : Panel(LABEL_W + digits * PITCH, 10)
        class Version(count: Int) : Panel(LABEL_W + PITCH, count)
        class Block(val first: Int, val count: Int, choices: Int) : Panel(LABEL_W + choices * PITCH, count)
    }

    private val panels: List<Panel> = buildList {
        if (params.idDigits > 0) add(Panel.Id(params.idDigits))
        if (params.keyVersions > 0) add(Panel.Version(params.keyVersions))
        var first = 0
        while (first < params.questions) {
            val n = minOf(params.rowsPerBlock, params.questions - first)
            add(Panel.Block(first, n, params.choices))
            first += n
        }
    }

    private val gridRows = ceil(panels.size / MAX_PANELS_PER_ROW.toDouble()).toInt()
    private val gridCols = ceil(panels.size / gridRows.toDouble()).toInt()

    private val colW = List(gridCols) { c ->
        panels.filterIndexed { i, _ -> i % gridCols == c }.maxOf { it.width }
    }

    /** One header row (A B C... / ID) plus the tallest panel in the grid row. */
    private val rowH = List(gridRows) { r ->
        (panels.filterIndexed { i, _ -> i / gridCols == r }.maxOf { it.rows } + 1) * PITCH
    }

    private val colX = ArrayList<Double>()
    private val rowY = ArrayList<Double>()

    /** Size of the whole sheet in reference units, registration squares' lanes included. */
    val width: Double
    val height: Double

    init {
        var x = GUTTER
        for (w in colW) { colX += x; x += w + GUTTER }
        width = x
        var y = GUTTER
        for (h in rowH) { rowY += y; y += h + GUTTER }
        height = y
    }

    // ---- Registration squares ---------------------------------------------------------

    private val laneX: List<Double> =
        listOf(GUTTER / 2) + (1 until gridCols).map { colX[it] - GUTTER / 2 } + (width - GUTTER / 2)

    private val laneY: List<Double> = buildList {
        add(GUTTER / 2)
        for (r in 0 until gridRows) {
            INNER_MARKER_FRACTIONS.forEach { add(rowY[r] + rowH[r] * it) }
            add(rowY[r] + rowH[r] + GUTTER / 2)
        }
    }

    /** Every square, corners included. */
    val markers: List<Pt> = laneX.flatMap { x -> laneY.map { y -> Pt(x, y) } }

    /** TL, TR, BR, BL, exactly as the scanner expects. */
    val corners: List<Pt> = listOf(
        Pt(laneX.first(), laneY.first()), Pt(laneX.last(), laneY.first()),
        Pt(laneX.last(), laneY.last()), Pt(laneX.first(), laneY.last()),
    )

    // ---- Bubbles + labels -------------------------------------------------------------

    private class Built(
        val questions: List<List<Pt>>,
        val idColumns: List<List<Pt>>,
        val version: List<Pt>,
        val items: List<SheetItem>,
    )

    private val built: Built = build()

    private fun origin(i: Int, p: Panel): Pt {
        val c = i % gridCols
        val r = i / gridCols
        return Pt(colX[c] + (colW[c] - p.width) / 2, rowY[r])
    }

    private fun cell(o: Pt, col: Int, row: Int) =
        Pt(o.x + LABEL_W + PITCH * (col + 0.5), o.y + PITCH * (row + 1.5))

    private fun build(): Built {
        val questions = arrayOfNulls<List<Pt>>(params.questions)
        var idColumns: List<List<Pt>> = emptyList()
        var version: List<Pt> = emptyList()
        val items = mutableListOf<SheetItem>()

        markers.forEach { items += SheetItem.Marker(it, MARKER_SIZE) }
        fun bubble(c: Pt) { items += SheetItem.Bubble(c, BUBBLE_RADIUS, BUBBLE_STROKE) }
        fun rowLabel(o: Pt, row: Int, text: String) {
            items += SheetItem.Label(Pt(o.x + LABEL_W - 6, o.y + PITCH * (row + 1.5)), text, -1)
        }

        panels.forEachIndexed { i, p ->
            val o = origin(i, p)
            val headerY = o.y + PITCH * 0.5
            when (p) {
                is Panel.Id -> {
                    items += SheetItem.Label(Pt(o.x + LABEL_W + (p.width - LABEL_W) / 2, headerY), "ROLL ID", 0)
                    idColumns = List(params.idDigits) { c ->
                        List(10) { r -> cell(o, c, r).also(::bubble) }
                    }
                    for (r in 0 until 10) rowLabel(o, r, r.toString())
                }
                is Panel.Version -> {
                    items += SheetItem.Label(Pt(o.x + LABEL_W + PITCH / 2, headerY), "VER", 0)
                    version = List(p.rows) { r -> cell(o, 0, r).also(::bubble) }
                    for (r in 0 until p.rows) rowLabel(o, r, ('A' + r).toString())
                }
                is Panel.Block -> {
                    for (j in 0 until params.choices) {
                        items += SheetItem.Label(Pt(cell(o, j, 0).x, headerY), ('A' + j).toString(), 0)
                    }
                    for (r in 0 until p.count) {
                        questions[p.first + r] = List(params.choices) { j -> cell(o, j, r).also(::bubble) }
                        rowLabel(o, r, (p.first + r + 1).toString())
                    }
                }
            }
        }
        return Built(questions.map { it!! }, idColumns, version, items)
    }

    /** Paint these and you have the sheet. */
    val items: List<SheetItem> get() = built.items

    // ---- Scanner spec -----------------------------------------------------------------

    /** Flatten at the size that gives a ~14 px bubble radius (multiple of 20, see OmrConfig.warpWidth). */
    private fun preferredWarpWidth(): Int {
        val markerWidth = corners[1].x - corners[0].x
        val raw = markerWidth * 1.06 * TARGET_BUBBLE_PX / BUBBLE_RADIUS
        return (ceil(raw / 20.0).toInt() * 20).coerceIn(600, 1800)
    }

    val spec: TemplateSpec = TemplateSpec(
        type = TemplateType.CUSTOM,
        corners = corners,
        markers = markers,
        markerSize = MARKER_SIZE,
        bubbleRadius = BUBBLE_RADIUS,
        questions = built.questions,
        idColumns = built.idColumns,
        idRowDigits = (0..9).toList(),
        keyVersion = built.version,
        warpWidth = preferredWarpWidth(),
        // Any ID length is accepted, whatever an older exam stored.
        idMinDigits = if (params.idDigits == 0) 0 else 1,
    )
}
