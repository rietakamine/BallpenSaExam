package com.rietakamine.ballpensaexam.data.repository

import com.rietakamine.ballpensaexam.data.local.entity.ScanEntity
import com.rietakamine.ballpensaexam.domain.analysis.AnalysisScan

fun ScanEntity.toAnalysisScan() = AnalysisScan(answers, keySetId, score, maxScore)
