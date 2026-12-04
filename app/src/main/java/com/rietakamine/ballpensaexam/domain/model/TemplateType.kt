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
    EVALBEE("EvalBee (60 Q, A-E)", 60, 5, 5, 0),
    ZIPGRADE("ZipGrade (50 Q, A-E)", 50, 5, 5, 5),
    /**
     * Sized per exam (questions, choices, ID digits, key versions). The numbers here are only
     * the upper limits; the exam's own settings decide the real sheet. keyVersionChoices stays 0
     * because the real value lives on the exam (see ExamEntity.keyVersionChoices).
     */
    CUSTOM("Custom sheet (1-100 Q, A-C to A-E)", 100, 5, 5, 0),
}