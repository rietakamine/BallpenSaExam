package com.rietakamine.ballpensaexam.ui.answerkey

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnswerKeyScreen(
    onBack: () -> Unit,
    vm: AnswerKeyViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Answer key", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${state.answeredCount} / ${state.choices.size} set",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { vm.save(onBack) }, enabled = state.isComplete) {
                        Icon(Icons.Default.Check, "Save key")
                    }
                },
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                if (!state.isComplete) {
                    Text(
                        "Set every question to enable saving (${state.answeredCount} / ${state.choices.size}).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Button(
                    onClick = { vm.save(onBack) },
                    enabled = state.isComplete,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save answer key") }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            itemsIndexed(state.choices) { index, selected ->
                KeyRow(
                    number = index + 1,
                    choiceCount = state.choiceCount,
                    selected = selected,
                    onSelect = { vm.setChoice(index, it) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeyRow(number: Int, choiceCount: Int, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("$number", Modifier.width(32.dp), style = MaterialTheme.typography.titleMedium)
        repeat(choiceCount) { choice ->
            FilterChip(
                selected = selected == choice,
                onClick = { onSelect(choice) },
                label = { Text(('A' + choice).toString()) },
            )
        }
    }
}