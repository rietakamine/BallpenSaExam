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
import com.rietakamine.ballpensaexam.data.local.MIGRATION_7_8
import com.rietakamine.ballpensaexam.data.local.ScanImageStore
import com.rietakamine.ballpensaexam.data.repository.ExamRepository
import com.rietakamine.ballpensaexam.data.repository.GradingService
import com.rietakamine.ballpensaexam.data.repository.KeyRepository
import com.rietakamine.ballpensaexam.data.repository.ScanRepository
import com.rietakamine.ballpensaexam.data.repository.StudentRepository
import com.rietakamine.ballpensaexam.data.repository.SubjectRepository
import com.rietakamine.ballpensaexam.data.auth.AuthRepository
import com.rietakamine.ballpensaexam.data.auth.GoogleAuthorizer
import com.rietakamine.ballpensaexam.data.settings.CloudSyncStore
import com.rietakamine.ballpensaexam.data.settings.MailSettingsStore
import com.rietakamine.ballpensaexam.data.settings.StudentSyncStore
import com.rietakamine.ballpensaexam.data.sync.BaselineStore
import com.rietakamine.ballpensaexam.data.sync.CloudExamSync
import com.rietakamine.ballpensaexam.data.sync.GoogleSheetsApi
import com.rietakamine.ballpensaexam.data.sync.StudentSheetSync
import com.rietakamine.ballpensaexam.data.sync.SyncCoordinator
import com.rietakamine.ballpensaexam.mail.MarkedSheetRenderer
import com.rietakamine.ballpensaexam.mail.ResultMailer
import com.rietakamine.ballpensaexam.omr.OmrEngine
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    private val db = Room.databaseBuilder(
        context.applicationContext, AppDatabase::class.java, "ballpensaexam.db"
    )
        .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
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

    // ---- optional account: login, Google Sheet sync for students, Firestore sync for subjects and exams ----
    val authRepository = AuthRepository(context.applicationContext)
    val cloudSyncStore = CloudSyncStore(context.applicationContext)
    val googleAuthorizer = GoogleAuthorizer(context.applicationContext)
    val googleSheetsApi = GoogleSheetsApi()
    private val studentSheetSync = StudentSheetSync(
        studentRepository, googleSheetsApi, BaselineStore(File(context.filesDir, "sync_students.json")),
    )
    private val cloudExamSync = CloudExamSync(db, BaselineStore(File(context.filesDir, "sync_exams.json")))
    val syncCoordinator = SyncCoordinator(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        auth = authRepository,
        authorizer = googleAuthorizer,
        store = cloudSyncStore,
        examSync = cloudExamSync,
        studentSync = studentSheetSync,
        syncDao = db.syncDao(),
    )
}