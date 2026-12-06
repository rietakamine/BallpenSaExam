package com.rietakamine.ballpensaexam.ui.navigation

object Routes {
    const val ARG_EXAM_ID = "examId"

    const val HOME = "home"
    const val ROSTER = "roster"
    const val ARG_SUBJECT_ID = "subjectId"

    const val SUBJECT = "subject/{$ARG_SUBJECT_ID}"
    const val CREATE_EXAM = "subject/{$ARG_SUBJECT_ID}/create_exam"

    fun subject(id: Long) = "subject/$id"
    fun createExam(subjectId: Long) = "subject/$subjectId/create_exam"
    const val EXAM = "exam/{$ARG_EXAM_ID}"
    const val ARG_KEYSET_ID = "keySetId"

    const val KEYS = "exam/{$ARG_EXAM_ID}/keys"
    const val KEY_EDITOR = "exam/{$ARG_EXAM_ID}/keys/{$ARG_KEYSET_ID}"

    fun keys(examId: Long) = "exam/$examId/keys"
    fun keyEditor(examId: Long, keySetId: Long) = "exam/$examId/keys/$keySetId"

    fun exam(id: Long) = "exam/$id"

    const val ARG_SCAN_ID = "scanId"

    const val SCAN = "exam/{$ARG_EXAM_ID}/scan"
    const val REVIEW = "exam/{$ARG_EXAM_ID}/review"
    const val SCAN_DETAIL = "scan/{$ARG_SCAN_ID}"

    fun scan(examId: Long) = "exam/$examId/scan"
    fun review(examId: Long) = "exam/$examId/review"
    fun scanDetail(scanId: Long) = "scan/$scanId"

    const val SETTINGS = "settings"
    const val CLOUD_SYNC = "cloud_sync"
    const val SHEET_GENERATOR = "sheet_generator"
    const val SEND = "exam/{$ARG_EXAM_ID}/send"
    fun send(examId: Long) = "exam/$examId/send"
    const val ITEM_ANALYSIS = "exam/{$ARG_EXAM_ID}/analysis"
    fun itemAnalysis(examId: Long) = "exam/$examId/analysis"
    const val KEY_SCAN = "exam/{$ARG_EXAM_ID}/key-scan"
    fun keyScan(examId: Long) = "exam/$examId/key-scan"
}