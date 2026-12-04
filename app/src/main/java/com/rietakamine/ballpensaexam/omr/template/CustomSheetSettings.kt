package com.rietakamine.ballpensaexam.omr.template

/**
 * The sheet options a person picks for a custom sheet, apart from the question count
 * (which the exam already has). Every value here is one the UI offers, so [toParams] is safe.
 *
 * The roll ID is never forced to full length: a student may fill any number of columns
 * (blank columns at the left or right end are fine), so there is no "shortest ID" setting.
 */
data class CustomSheetSettings(
    val choices: Int = 5,
    val idDigits: Int = 5,
    /** Kept only so older callers (ExamEntity) still compile. Ignored: any ID length is accepted. */
    @Suppress("unused") val idMinDigits: Int = 1,
    val keyVersions: Int = 0,
    val rowsPerBlock: Int = 10,
) {
    fun withIdDigits(n: Int): CustomSheetSettings = copy(idDigits = n)

    fun toParams(questions: Int) = CustomSheetParams(
        questions = questions,
        choices = choices,
        idDigits = idDigits,
        idMinDigits = if (idDigits == 0) 0 else 1,
        keyVersions = keyVersions,
        rowsPerBlock = rowsPerBlock,
    )
}
