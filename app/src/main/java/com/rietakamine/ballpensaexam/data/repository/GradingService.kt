package com.rietakamine.ballpensaexam.data.repository

import com.rietakamine.ballpensaexam.data.local.entity.customSettings
import com.rietakamine.ballpensaexam.data.local.entity.scoringRules
import com.rietakamine.ballpensaexam.domain.model.KeySetInfo
import com.rietakamine.ballpensaexam.domain.scoring.GradingSetup

/** Loads everything needed to grade an exam, and re-grades scans when that changes. */
class GradingService(
    private val exams: ExamRepository,
    private val keys: KeyRepository,
    private val scans: ScanRepository,
) {
    suspend fun loadSetup(examId: Long): GradingSetup? {
        val exam = exams.getExam(examId) ?: return null
        val keySets = keys.getKeySets(examId)
        if (keySets.isEmpty()) return null
        return GradingSetup(
            examName = exam.name,
            template = exam.template,
            questionCount = exam.questionCount,
            rules = exam.scoringRules(),
            keySets = keySets.map { KeySetInfo(it.id, it.name, it.versionIndex) },
            keys = keys.getAllKeys(examId, exam.questionCount),
            customParams = exam.customSettings()?.toParams(exam.questionCount),
        )
    }

    /** Call after any change to keys or the floor option. */
    suspend fun regrade(examId: Long) {
        val setup = loadSetup(examId) ?: return
        scans.regradeAll(examId, setup)
    }
}