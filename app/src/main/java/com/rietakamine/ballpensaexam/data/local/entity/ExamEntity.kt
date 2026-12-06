package com.rietakamine.ballpensaexam.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.rietakamine.ballpensaexam.domain.model.ScoringRules
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.omr.template.CustomSheetLayout
import com.rietakamine.ballpensaexam.omr.template.CustomSheetSettings
import com.rietakamine.ballpensaexam.omr.template.TemplateSpec
import com.rietakamine.ballpensaexam.omr.template.spec

@Entity(
    tableName = "exams",
    foreignKeys = [
        // Deleting a subject keeps its exams; they fall back to "Unsorted".
        ForeignKey(SubjectEntity::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("subjectId")],
)
data class ExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val template: TemplateType,
    val questionCount: Int,
    // Legacy columns: unused since points moved into the answer key.
    // They must stay so the entity matches the existing table.
    val correctPoints: Double = 1.0,
    val incorrectPoints: Double = 0.0,
    val unattemptedPoints: Double = 0.0,
    val floorAtZero: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** Null = not in any subject yet (exams made before subjects existed). */
    val subjectId: Long? = null,
    // Custom sheet settings. All null unless template == CUSTOM.
    val customChoices: Int? = null,
    val customIdDigits: Int? = null,
    val customIdMinDigits: Int? = null,
    val customKeyVersions: Int? = null,
    val customRowsPerBlock: Int? = null,
    /** Same on every phone for the same exam (cloud sync). Null until the first sync assigns one. */
    val syncId: String? = null,
)

fun ExamEntity.scoringRules() = ScoringRules(floorAtZero)

/** The sheet options of a custom exam, or null for the fixed templates. */
fun ExamEntity.customSettings(): CustomSheetSettings? {
    if (template != TemplateType.CUSTOM) return null
    val digits = customIdDigits ?: 5
    return CustomSheetSettings(
        choices = customChoices ?: 5,
        idDigits = digits,
        idMinDigits = customIdMinDigits ?: digits,
        keyVersions = customKeyVersions ?: 0,
        rowsPerBlock = customRowsPerBlock ?: 10,
    )
}

/** How many "Key Version" bubbles this exam's sheet prints (0 = none). */
val ExamEntity.keyVersionChoices: Int
    get() = customSettings()?.keyVersions ?: template.keyVersionChoices

/** What the scanner and overlays read this exam's sheet against. Builds the layout for CUSTOM, so remember() it. */
fun ExamEntity.sheetSpec(): TemplateSpec =
    customSettings()?.let { CustomSheetLayout(it.toParams(questionCount)).spec } ?: template.spec()

/** Bubbles per question printed on this exam's sheet. */
val ExamEntity.choiceCount: Int
    get() = customSettings()?.choices ?: template.choicesPerQuestion

/** Short description for headers, e.g. "Custom sheet (A-D)". */
fun ExamEntity.sheetLabel(): String =
    customSettings()?.let { "Custom sheet (A-${'A' + it.choices - 1})" } ?: template.displayName