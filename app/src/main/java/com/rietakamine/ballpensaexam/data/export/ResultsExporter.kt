package com.rietakamine.ballpensaexam.data.export

import android.content.ContentResolver
import android.net.Uri
import com.rietakamine.ballpensaexam.data.repository.GradingService
import com.rietakamine.ballpensaexam.data.repository.ScanRepository
import com.rietakamine.ballpensaexam.data.repository.StudentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class ResultsExporter(
    private val resolver: ContentResolver,
    private val scans: ScanRepository,
    private val grading: GradingService,
    private val students: StudentRepository,
) {
    /** Writes the exam's verified scans to [uri]. Returns how many rows were written. */
    suspend fun export(examId: Long, uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val setup = grading.loadSetup(examId) ?: error("Exam not found.")
            val rows = scans.observeVerified(examId).first()
            val text = ResultsCsv.build(setup, rows, students.sectionsByStudent())
            val out = resolver.openOutputStream(uri, "wt") ?: error("Couldn't open the file.")
            out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            rows.size
        }
    }
}