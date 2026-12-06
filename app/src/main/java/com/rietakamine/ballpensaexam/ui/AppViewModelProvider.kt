package com.rietakamine.ballpensaexam.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rietakamine.ballpensaexam.AppContainer
import com.rietakamine.ballpensaexam.BallpenSaExam
import com.rietakamine.ballpensaexam.ui.account.AuthViewModel
import com.rietakamine.ballpensaexam.ui.analysis.ItemAnalysisViewModel
import com.rietakamine.ballpensaexam.ui.cloud.CloudSyncViewModel
import com.rietakamine.ballpensaexam.ui.exam.CreateExamViewModel
import com.rietakamine.ballpensaexam.ui.exam.ExamViewModel
import com.rietakamine.ballpensaexam.ui.home.HomeViewModel
import com.rietakamine.ballpensaexam.ui.keys.KeyEditorViewModel
import com.rietakamine.ballpensaexam.ui.keys.KeyScanViewModel
import com.rietakamine.ballpensaexam.ui.keys.KeySetsViewModel
import com.rietakamine.ballpensaexam.ui.review.ReviewDetailViewModel
import com.rietakamine.ballpensaexam.ui.review.ReviewViewModel
import com.rietakamine.ballpensaexam.ui.roster.RosterViewModel
import com.rietakamine.ballpensaexam.ui.scanner.ScannerViewModel
import com.rietakamine.ballpensaexam.ui.send.SendViewModel
import com.rietakamine.ballpensaexam.ui.settings.SettingsViewModel
import com.rietakamine.ballpensaexam.ui.subject.SubjectViewModel

object AppViewModelProvider {
    val Factory: ViewModelProvider.Factory = viewModelFactory {

        initializer { HomeViewModel(container().subjectRepository, container().examRepository) }
        initializer {
            val c = container()
            SubjectViewModel(createSavedStateHandle(), c.subjectRepository, c.examRepository)
        }
        initializer { RosterViewModel(container().studentRepository, container().studentSyncStore) }
        initializer { CreateExamViewModel(createSavedStateHandle(), container().examRepository) }
        initializer {
            val c = container()
            KeySetsViewModel(
                createSavedStateHandle(),
                c.examRepository,
                c.keyRepository,
                c.gradingService
            )
        }
        initializer {
            val c = container()
            KeyEditorViewModel(
                createSavedStateHandle(),
                c.examRepository,
                c.keyRepository,
                c.gradingService
            )
        }
        initializer {
            val c = container()
            ExamViewModel(
                createSavedStateHandle(), c.examRepository, c.subjectRepository, c.keyRepository, c.scanRepository, c.resultsExporter,
            )
        }
        initializer {
            val c = container()
            KeyScanViewModel(createSavedStateHandle(), c.examRepository, c.omrEngine)
        }
        initializer {
            val c = container()
            ScannerViewModel(createSavedStateHandle(), c.gradingService, c.scanRepository, c.studentRepository, c.omrEngine)
        }
        initializer { ReviewViewModel(createSavedStateHandle(), container().scanRepository) }
        initializer {
            val c = container()
            ReviewDetailViewModel(
                createSavedStateHandle(), c.examRepository, c.scanRepository, c.studentRepository,
                c.gradingService, c.omrEngine,
            )
        }
        initializer {
            val c = container()
            ItemAnalysisViewModel(
                createSavedStateHandle(), c.scanRepository, c.gradingService, c.studentRepository, c.itemAnalysisExporter,
            )
        }
        initializer { SettingsViewModel(container().mailSettingsStore, container().resultMailer) }
        initializer { AuthViewModel(container().authRepository, container().cloudSyncStore) }
        initializer {
            val c = container()
            CloudSyncViewModel(c.authRepository, c.cloudSyncStore, c.syncCoordinator, c.googleAuthorizer, c.googleSheetsApi)
        }
        initializer {
            val c = container()
            SendViewModel(
                createSavedStateHandle(), c.examRepository, c.scanRepository, c.mailSettingsStore,
                c.resultMailer, c.markedSheetRenderer, c.gradingService,
            )
        }
    }
}

private fun CreationExtras.container(): AppContainer =
    (this[APPLICATION_KEY] as BallpenSaExam).container