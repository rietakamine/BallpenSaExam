package com.rietakamine.ballpensaexam.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rietakamine.ballpensaexam.omr.template.CustomSheetSettings

/**
 * Pickers for the parts of a BSE sheet that change its size: choices, roll-ID columns,
 * key-version strip and rows per block. Every option offered is valid.
 * The exam and the printed sheet must use the same values.
 */
@Composable
fun CustomSheetOptions(
    settings: CustomSheetSettings,
    onChange: (CustomSheetSettings) -> Unit,
    modifier: Modifier = Modifier,
    /** The sheet generator already has its own choices picker, so it hides this one. */
    showChoices: Boolean = true,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (showChoices) {
            OptionRow("Choices per question") {
                (3..5).forEach { n ->
                    FilterChip(
                        selected = settings.choices == n,
                        onClick = { onChange(settings.copy(choices = n)) },
                        label = { Text("A\u2013${'A' + (n - 1)}") },
                    )
                }
            }
        }

        OptionRow("Roll ID digits") {
            listOf(0, 2, 3, 4, 5).forEach { n ->
                FilterChip(
                    selected = settings.idDigits == n,
                    onClick = { onChange(settings.withIdDigits(n)) },
                    label = { Text(if (n == 0) "No ID grid" else "$n") },
                )
            }
        }

        OptionRow("Key versions") {
            listOf(0, 2, 3, 4, 5).forEach { n ->
                FilterChip(
                    selected = settings.keyVersions == n,
                    onClick = { onChange(settings.copy(keyVersions = n)) },
                    label = { Text(if (n == 0) "None" else "A\u2013${'A' + (n - 1)}") },
                )
            }
        }

        OptionRow("Questions per block", hint = "Rows in each column of questions. 10 is the usual count.") {
            (5..10).forEach { n ->
                FilterChip(
                    selected = settings.rowsPerBlock == n,
                    onClick = { onChange(settings.copy(rowsPerBlock = n)) },
                    label = { Text("$n") },
                )
            }
        }
    }
}

@Composable
private fun OptionRow(title: String, hint: String? = null, chips: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) { chips() }
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
