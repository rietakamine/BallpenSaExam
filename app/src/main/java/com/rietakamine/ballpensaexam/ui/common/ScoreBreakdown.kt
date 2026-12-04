package com.rietakamine.ballpensaexam.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rietakamine.ballpensaexam.domain.model.formatPoints
import com.rietakamine.ballpensaexam.domain.scoring.ScoreReport
import kotlin.math.roundToInt

/** Score and counts. Used by the post-scan sheet and the review screen. */
@Composable
fun ScoreBreakdown(report: ScoreReport, modifier: Modifier = Modifier) {
    val o = report.overall
    val t = o.tally
    val percent = if (o.maxPoints > 0) (o.points * 100 / o.maxPoints).roundToInt() else 0

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(o.points.formatPoints(), style = MaterialTheme.typography.displaySmall)
            Text(" / ${o.maxPoints.formatPoints()}", Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            Text("$percent%", style = MaterialTheme.typography.titleLarge)
        }
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(12.dp)) {
                Stat("Correct", t.correct, Modifier.weight(1f))
                Stat("Incorrect", t.incorrect, Modifier.weight(1f))
                Stat("Unattempted", t.unattempted, Modifier.weight(1f))
            }
        }
        Text(
            buildString {
                append("Marked ${t.attempted} of ${t.total} questions")
                if (t.invalid > 0) append(" • ${t.invalid} with multiple marks (counted incorrect)")
            },
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun Stat(label: String, value: Int, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}