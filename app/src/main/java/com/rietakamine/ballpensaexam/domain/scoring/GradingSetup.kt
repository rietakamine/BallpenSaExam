package com.rietakamine.ballpensaexam.domain.scoring

import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import com.rietakamine.ballpensaexam.domain.model.KeySetInfo
import com.rietakamine.ballpensaexam.domain.model.ScoringRules
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.omr.template.CustomSheetLayout
import com.rietakamine.ballpensaexam.omr.template.CustomSheetParams
import com.rietakamine.ballpensaexam.omr.template.TemplateSpec
import com.rietakamine.ballpensaexam.omr.template.spec

class GradingSetup(
    val examName: String,
    val template: TemplateType,
    val questionCount: Int,
    val rules: ScoringRules,
    /** Ordered; never empty. The first is the default. */
    val keySets: List<KeySetInfo>,
    private val keys: Map<Long, AnswerKey>,
    /** Set only for CUSTOM exams: the sheet's own size and options. */
    val customParams: CustomSheetParams? = null,
) {
    /** What the scanner reads this exam's sheet against. */
    val spec: TemplateSpec by lazy {
        customParams?.let { CustomSheetLayout(it).spec } ?: template.spec()
    }

    /** "Key Version" bubbles printed on this exam's sheet (0 = none). */
    val keyVersionChoices: Int get() = customParams?.keyVersions ?: template.keyVersionChoices

    val defaultKeySetId: Long get() = keySets.first().id

    /** Scanning needs every key set filled in. */
    val isReady: Boolean get() = keySets.all { keys[it.id]?.isComplete == true }

    /** Unknown or null ids fall back to the default key. */
    fun key(keySetId: Long?): AnswerKey = keys[keySetId] ?: keys.getValue(defaultKeySetId)

    fun report(answers: List<Int>, keySetId: Long?): ScoreReport =
        ScoreCalculator.report(answers, key(keySetId), rules)
    class Choice(val keySetId: Long, val versionMismatch: Boolean)

    /**
     * Which key grades a freshly read sheet:
     * 0. only one key exists: it grades everything, whatever letter is shaded,
     * 1. else the key whose version matches the sheet's "Key Version" bubble,
     * 2. else the key picked in the scanner,
     * 3. else the default key.
     * A version bubble that matches no key (with several keys) is flagged for review.
     */
    fun choose(versionRead: Int?, preferredId: Long?): Choice {
        if (keySets.size == 1) return Choice(defaultKeySetId, versionMismatch = false)
        val byVersion = versionRead?.let { v -> keySets.firstOrNull { it.versionIndex == v } }
        if (byVersion != null) return Choice(byVersion.id, versionMismatch = false)
        val id = preferredId?.takeIf { p -> keySets.any { it.id == p } } ?: defaultKeySetId
        return Choice(id, versionMismatch = versionRead != null && keySets.size > 1)
    }
}