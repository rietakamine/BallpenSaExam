package com.rietakamine.ballpensaexam.ui.exam

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import com.rietakamine.ballpensaexam.ui.AppViewModelProvider
import com.rietakamine.ballpensaexam.ui.common.CustomSheetOptions
import com.rietakamine.ballpensaexam.ui.common.sheetName

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateExamScreen(
    onBack: () -> Unit,
    onCreated: (Long) -> Unit,
    vm: CreateExamViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New exam") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = vm::onNameChange,
                label = { Text("Exam name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Answer sheet", style = MaterialTheme.typography.titleSmall)
            Column(Modifier.selectableGroup()) {
                TemplateType.entries.forEach { type ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(state.template == type, role = Role.RadioButton) { vm.onTemplateChange(type) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = state.template == type, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(type.sheetName())
                    }
                }
            }

            OutlinedTextField(
                value = state.questionCountText,
                onValueChange = vm::onQuestionCountChange,
                label = { Text("Number of questions (1-${state.template.maxQuestions})") },
                isError = state.questionCountText.isNotEmpty() &&
                        state.questionCount?.let { it in 1..state.template.maxQuestions } != true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.template == TemplateType.CUSTOM) {
                CustomSheetOptions(settings = state.custom, onChange = vm::onCustomChange)
                Text(
                    "Print the sheet from \"Make an answer sheet\" with these same settings, or use Export answer sheet inside the exam. " +
                            "The scanner reads each sheet against the options chosen here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Button(
                onClick = { vm.create(onCreated) },
                enabled = state.isValid,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Create exam") }
        }
    }
}