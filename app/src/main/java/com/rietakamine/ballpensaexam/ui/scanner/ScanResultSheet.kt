package com.rietakamine.ballpensaexam.ui.scanner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rietakamine.ballpensaexam.ui.common.ScoreBreakdown
import com.rietakamine.ballpensaexam.ui.review.SheetOverlayView

/**
 * Shown after every capture. Closing it any way other than "Retake" keeps the scan,
 * because it is already saved in the review queue.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanResultSheet(
    result: ScanResultUi,
    onRetake: () -> Unit,
    onContinue: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    val scan = result.scan
    val t = result.report.overall.tally
    val warnings = buildList {
        if (scan.studentId == null) add("No student ID was read.")
        else if ('?' in scan.studentId) add("One or more ID digits couldn't be read.")
        else if (result.studentName == null) add("ID ${scan.studentId} isn't in the student list.")
        if (t.invalid > 0) add("${t.invalid} question(s) have more than one mark.")
        if (scan.needsAttention && isEmpty()) add("Flagged for a check (duplicate ID, key mismatch or page not fully flat).")
    }

    ModalBottomSheet(
        onDismissRequest = onContinue,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(result.studentName ?: "Unknown student", style = MaterialTheme.typography.titleLarge)
                Text(
                    "ID ${scan.studentId ?: "none"} • ${result.keySetName}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            if (warnings.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Check this scan", style = MaterialTheme.typography.titleSmall)
                        warnings.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }

            ScoreBreakdown(result.report)

            SheetOverlayView(
                imagePath = scan.imagePath,
                spec = result.spec,
                grid = result.grid,
                questionCount = result.questionCount,
                answers = scan.answers,
                key = result.key,
                studentId = scan.studentId,
                shaded = result.shaded,
            )
            TextButton(onClick = onOpenDetails) { Text("Open details and fix answers") }
        }

        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = onRetake, modifier = Modifier.weight(1f)) { Text("Retake") }
            Button(onClick = onContinue, modifier = Modifier.weight(1f)) { Text("Scan next") }
        }
    }
}