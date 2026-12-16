package com.rietakamine.ballpensaexam.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import com.rietakamine.ballpensaexam.ui.account.AuthViewModel
import com.rietakamine.ballpensaexam.ui.account.LoginDialog
import com.rietakamine.ballpensaexam.ui.analysis.ItemAnalysisScreen
import com.rietakamine.ballpensaexam.ui.cloud.CloudSyncScreen
import com.rietakamine.ballpensaexam.ui.exam.CreateExamScreen
import com.rietakamine.ballpensaexam.ui.exam.ExamScreen
import com.rietakamine.ballpensaexam.ui.home.HomeScreen
import com.rietakamine.ballpensaexam.ui.keys.KeyEditorScreen
import com.rietakamine.ballpensaexam.ui.keys.ScannedKeyHandoff
import com.rietakamine.ballpensaexam.ui.keys.KeyScanScreen
import com.rietakamine.ballpensaexam.ui.keys.KeySetsScreen
import com.rietakamine.ballpensaexam.ui.review.ReviewDetailScreen
import com.rietakamine.ballpensaexam.ui.review.ReviewScreen
import com.rietakamine.ballpensaexam.ui.roster.RosterScreen
import com.rietakamine.ballpensaexam.ui.scanner.ScannerScreen
import com.rietakamine.ballpensaexam.ui.send.SendScreen
import com.rietakamine.ballpensaexam.ui.settings.SettingsScreen
import com.rietakamine.ballpensaexam.ui.subject.SubjectScreen
import com.rietakamine.ballpensaexam.ui.sheet.SheetGeneratorScreen

@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    // One for the whole app, so the optional sign-in dialog can be opened from any screen.
    val authVm: AuthViewModel = viewModel(factory = AppViewModelProvider.Factory)
    val account by authVm.user.collectAsStateWithLifecycle()
    val loginOpen by authVm.dialogOpen.collectAsStateWithLifecycle()
    val examArg = listOf(navArgument(Routes.ARG_EXAM_ID) { type = NavType.LongType })
    val subjectArg = listOf(navArgument(Routes.ARG_SUBJECT_ID) { type = NavType.LongType })
    val scanArg = listOf(navArgument(Routes.ARG_SCAN_ID) { type = NavType.LongType })
    val keyEditorArgs = listOf(
        navArgument(Routes.ARG_EXAM_ID) { type = NavType.LongType },
        navArgument(Routes.ARG_KEYSET_ID) { type = NavType.LongType },
    )

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenSubject = { nav.navigate(Routes.subject(it)) },
                onOpenRoster = { nav.navigate(Routes.ROSTER) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenSheetGenerator = { nav.navigate(Routes.SHEET_GENERATOR) },
            )
        }
        composable(Routes.SHEET_GENERATOR) {
            SheetGeneratorScreen(onBack = nav::navigateUp)
        }
        composable(Routes.ROSTER) {
            RosterScreen(onBack = nav::navigateUp, onOpenCloudSync = { nav.navigate(Routes.CLOUD_SYNC) })
        }
        composable(Routes.SUBJECT, arguments = subjectArg) { entry ->
            val subjectId = entry.arguments!!.getLong(Routes.ARG_SUBJECT_ID)
            SubjectScreen(
                onBack = nav::navigateUp,
                onNewExam = { nav.navigate(Routes.createExam(subjectId)) },
                onOpenExam = { nav.navigate(Routes.exam(it)) },
            )
        }
        composable(Routes.CREATE_EXAM, arguments = subjectArg) {
            CreateExamScreen(
                onBack = nav::navigateUp,
                onCreated = { id ->
                    nav.navigate(Routes.exam(id)) {
                        popUpTo(Routes.CREATE_EXAM) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.EXAM, arguments = examArg) {
            ExamScreen(
                onBack = nav::navigateUp,
                onOpenKeys = { nav.navigate(Routes.keys(it)) },
                onScan = { nav.navigate(Routes.scan(it)) },
                onReview = { nav.navigate(Routes.review(it)) },
                onEmail = { nav.navigate(Routes.send(it)) },
                onAnalysis = { nav.navigate(Routes.itemAnalysis(it)) },
            )
        }
        composable(Routes.ITEM_ANALYSIS, arguments = examArg) {
            ItemAnalysisScreen(onBack = nav::navigateUp)
        }
        composable(Routes.KEYS, arguments = examArg) { entry ->
            val examId = entry.arguments!!.getLong(Routes.ARG_EXAM_ID)
            KeySetsScreen(
                onBack = nav::navigateUp,
                onEditKey = { keySetId -> nav.navigate(Routes.keyEditor(examId, keySetId)) },
            )
        }
        composable(Routes.KEY_EDITOR, arguments = keyEditorArgs) { entry ->
            val examId = entry.arguments!!.getLong(Routes.ARG_EXAM_ID)
            KeyEditorScreen(
                onBack = nav::navigateUp,
                onScanKeySheet = { nav.navigate(Routes.keyScan(examId)) },
            )
        }
        composable(Routes.KEY_SCAN, arguments = examArg) { entry ->
            val examId = entry.arguments!!.getLong(Routes.ARG_EXAM_ID)
            KeyScanScreen(
                onBack = nav::navigateUp,
                onUse = { masks ->
                    ScannedKeyHandoff.offer(examId, masks.toList())
                    // Back to the key editor that opened the scanner.
                    if (!nav.popBackStack(Routes.KEY_EDITOR, inclusive = false)) nav.navigateUp()
                },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = nav::navigateUp,
                onOpenCloudSync = { nav.navigate(Routes.CLOUD_SYNC) },
                accountEmail = account?.email,
            )
        }
        composable(Routes.CLOUD_SYNC) {
            CloudSyncScreen(onBack = nav::navigateUp, onSignIn = authVm::openDialog)
        }
        composable(Routes.SEND, arguments = examArg) {
            SendScreen(
                onBack = nav::navigateUp,
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenScan = { nav.navigate(Routes.scanDetail(it)) },
            )
        }
        composable(Routes.SCAN, arguments = examArg) { entry ->
            val examId = entry.arguments!!.getLong(Routes.ARG_EXAM_ID)
            ScannerScreen(
                onBack = nav::navigateUp,
                onOpenReview = { nav.navigate(Routes.review(examId)) },
                onOpenScan = { nav.navigate(Routes.scanDetail(it)) },
            )
        }
        composable(Routes.REVIEW, arguments = examArg) {
            ReviewScreen(
                onBack = nav::navigateUp,
                onOpenScan = { nav.navigate(Routes.scanDetail(it)) },
            )
        }
        composable(Routes.SCAN_DETAIL, arguments = scanArg) {
            ReviewDetailScreen(onBack = nav::navigateUp)
        }
    }

    if (loginOpen) LoginDialog(authVm)
}
