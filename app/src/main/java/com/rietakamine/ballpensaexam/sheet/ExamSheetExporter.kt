package com.rietakamine.ballpensaexam.sheet

import android.content.Context
import android.net.Uri
import com.rietakamine.ballpensaexam.data.local.entity.ExamEntity
import com.rietakamine.ballpensaexam.data.local.entity.choiceCount
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.omr.template.CustomSheetLayout
import com.rietakamine.ballpensaexam.omr.template.CustomSheetRenderer
import com.rietakamine.ballpensaexam.omr.template.CustomSheetSettings
import com.rietakamine.ballpensaexam.omr.template.KeyShading
import com.rietakamine.ballpensaexam.omr.template.SheetTemplate
import java.io.IOException

/**
 * Writes the printable answer sheet that matches an exam, using the exam's own template,
 * question count and options, so the printed sheet is exactly what the scanner expects.
 */
object ExamSheetExporter {

    /** Call from a background dispatcher. [uri] comes from the CreateDocument picker. */
    fun writeTo(context: Context, uri: Uri, exam: ExamEntity): Result<Unit> = write(context, uri, exam, null, exam.name)

    /**
     * The same sheet with one answer key printed in: the key's bubbles (and its Key Version
     * bubble, when the sheet has one) are filled. [masks] is index 0 = question 1, bit 0 = A.
     */
    fun writeKeyTo(
        context: Context,
        uri: Uri,
        exam: ExamEntity,
        keyName: String,
        masks: List<Int>,
        versionIndex: Int?,
    ): Result<Unit> = write(context, uri, exam, KeyShading(masks, versionIndex), "${exam.name} - $keyName (answer key)")

    private fun write(context: Context, uri: Uri, exam: ExamEntity, shading: KeyShading?, title: String): Result<Unit> = runCatching {
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Could not open the destination file.")
        stream.use { out ->
            if (exam.template == TemplateType.CUSTOM) {
                val settings = CustomSheetSettings(
                    choices = exam.customChoices ?: exam.choiceCount,
                    idDigits = exam.customIdDigits ?: 5,
                    keyVersions = exam.customKeyVersions ?: 0,
                    rowsPerBlock = exam.customRowsPerBlock ?: 10,
                )
                CustomSheetRenderer.writePdf(CustomSheetLayout(settings.toParams(exam.questionCount)), out, shading = shading)
            } else {
                val choices = exam.choiceCount.coerceIn(SheetTemplate.MIN_CHOICES, exam.template.choicesPerQuestion)
                SheetPdfGenerator().write(SheetOptions(exam.template, exam.questionCount, choices, title), out, shading)
            }
        }
    }
}
