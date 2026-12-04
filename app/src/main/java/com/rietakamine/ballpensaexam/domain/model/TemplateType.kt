package com.rietakamine.ballpensaexam.domain.model

/** Add a new sheet here, then add its bubble map in the omr package (Phase 3). */
enum class TemplateType(
    val displayName: String,
    val maxQuestions: Int,
    val choicesPerQuestion: Int,
    val idDigits: Int,
    /** Number of "Key Version" bubbles printed on the sheet (0 = none). */
    val keyVersionChoices: Int,
) {
    EVALBEE("EvalBee (60 Q, A-D)", 60, 4, 5, 0),
    ZIPGRADE("ZipGrade (50 Q, A-E)", 50, 5, 5, 5),
}