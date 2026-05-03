package com.dreamquick.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dreamquick.core.common.dream.resolvePreferredTranscriptText
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.ui.component.AppScaffold

@Composable
fun ReviewResolvedScreen(
    viewModel: ReviewViewModel,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    AppScaffold(
        title = "Review",
        onBack = onBack,
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = uiState.generationStatusLabel)
                    uiState.latestTranscript?.let {
                        Text(
                            text = "Transcript：${
                                resolvePreferredTranscriptText(
                                    editedText = it.transcriptTextEdited,
                                    normalizedText = it.transcriptTextNormalized,
                                    rawText = it.transcriptText,
                                )
                            }",
                        )
                    }
                    uiState.errorMessage?.let { message ->
                        Text(text = message)
                    }
                    Button(
                        onClick = viewModel::generateCandidates,
                        enabled = !uiState.isLoading && !uiState.isGenerating && uiState.latestTranscript != null,
                    ) {
                        Text(text = if (uiState.latestAiResult == null) "生成候选" else "重新生成候选")
                    }
                    OutlinedTextField(
                        value = uiState.editableTitle,
                        onValueChange = viewModel::updateTitle,
                        label = { Text("标题候选") },
                    )
                    OutlinedTextField(
                        value = uiState.editableSummary,
                        onValueChange = viewModel::updateSummary,
                        label = { Text("摘要候选") },
                    )
                }
            }

            if (uiState.emotionCandidates.isNotEmpty()) {
                item { Text(text = "情绪标签候选") }
                items(uiState.emotionCandidates, key = { "emotion-${it.value}" }) { candidate ->
                    ReviewCandidateRow(
                        candidate = candidate,
                        onToggle = { confirmed ->
                            viewModel.toggleCandidate("emotion", candidate.value, confirmed)
                        },
                    )
                }
            }

            if (uiState.characterCandidates.isNotEmpty()) {
                item { Text(text = "人物标签候选") }
                items(uiState.characterCandidates, key = { "character-${it.value}" }) { candidate ->
                    ReviewCandidateRow(
                        candidate = candidate,
                        onToggle = { confirmed ->
                            viewModel.toggleCandidate("character", candidate.value, confirmed)
                        },
                    )
                }
            }

            if (uiState.sceneCandidates.isNotEmpty()) {
                item { Text(text = "场景标签候选") }
                items(uiState.sceneCandidates, key = { "scene-${it.value}" }) { candidate ->
                    ReviewCandidateRow(
                        candidate = candidate,
                        onToggle = { confirmed ->
                            viewModel.toggleCandidate("scene", candidate.value, confirmed)
                        },
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = viewModel::savePartial,
                        enabled = !uiState.isSaving && uiState.dreamEntry != null,
                    ) {
                        Text(text = "保存为部分确认")
                    }
                    Button(
                        onClick = viewModel::confirmReview,
                        enabled = !uiState.isSaving && uiState.dreamEntry != null,
                    ) {
                        Text(text = "确认完成")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCandidateRow(
    candidate: AiCandidateTag,
    onToggle: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = candidate.value)
        Checkbox(
            checked = candidate.confirmed,
            onCheckedChange = onToggle,
        )
    }
}
