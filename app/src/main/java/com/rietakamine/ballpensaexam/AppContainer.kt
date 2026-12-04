package com.rietakamine.ballpensaexam

import android.content.Context
import androidx.room.Room
import com.rietakamine.ballpensaexam.data.export.ItemAnalysisExporter
import com.rietakamine.ballpensaexam.data.export.ResultsExporter
import com.rietakamine.ballpensaexam.data.local.AppDatabase
import com.rietakamine.ballpensaexam.data.local.MIGRATION_2_3
import com.rietakamine.ballpensaexam.data.local.MIGRATION_3_4
import com.rietakamine.ballpensaexam.data.local.MIGRATION_4_5
import com.rietakamine.ballpensaexam.data.local.MIGRATION_5_6
import com.rietakamine.ballpensaexam.data.local.MIGRATION_6_7
import com.rietakamine.ballpensaexam.data.local.ScanImageStore
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.data.repository.GradingService
import com.rietakamine.ballpensaexam.data.repository.KeyRepository
import com.rietakamine.ballpensaexam.data.repository.ScanRepository
import com.rietakamine.ballpensaexam.data.repository.StudentRepository
import com.rietakamine.ballpensaexam.data.repository.SubjectRepository
import com.rietakamine.ballpensaexam.data.settings.MailSettingsStore
import com.rietakamine.ballpensaexam.data.settings.StudentSyncStore
import com.rietakamine.ballpensaexam.mail.MarkedSheetRenderer
import com.rietakamine.ballpensaexam.mail.ResultMailer
import com.rietakamine.ballpensaexam.omr.OmrEngine

class AppContainer(context: Context) {
    private val db = Room.databaseBuilder(
        context.applicationContext, AppDatabase::class.java, "ballpensaexam.db"
    )
        .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
        .fallbackToDestructiveMigration() // only used if no migration path exists (e.g. an old v1 install)
        .build()

    val scanImageStore = ScanImageStore(context)
    val omrEngine = OmrEngine()
    val markedSheetRenderer = MarkedSheetRenderer(omrEngine)
    val mailSettingsStore = MailSettingsStore(context)
    val resultMailer = ResultMailer()
    val studentSyncStore = StudentSyncStore(context)

    val examRepository = ExamRepository(db)
    val subjectRepository = SubjectRepository(db.subjectDao())
    val keyRepository = KeyRepository(db)
    val studentRepository = StudentRepository(db.studentDao(), db.classSectionDao(), context.contentResolver)
    val scanRepository = ScanRepository(db.scanDao(), scanImageStore)
    val gradingService = GradingService(examRepository, keyRepository, scanRepository)
    val resultsExporter = ResultsExporter(context.contentResolver, scanRepository, gradingService, studentRepository)
    val itemAnalysisExporter = ItemAnalysisExporter(context.contentResolver)
}