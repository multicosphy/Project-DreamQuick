package com.dreamquick.feature.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dreamquick.core.common.dream.resolveDreamTitle
import com.dreamquick.core.common.time.formatDuration
import com.dreamquick.core.common.time.formatRecordedAt
import com.dreamquick.core.model.playback.PlaybackState
import com.dreamquick.core.ui.component.AppScaffold

@Composable
fun DetailEditorScreen(
    viewModel: DetailEditorViewModel,
    onOpenReview: () -> Unit,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    AppScaffold(
        title = "详情",
        onBack = onBack,
    ) { paddingValues ->
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(scrollState)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("记录概览", style = MaterialTheme.typography.titleMedium)
                    Text(uiState.statusLabel, style = MaterialTheme.typography.bodyLarge)
                    uiState.dreamEntry?.let { entry ->
                        Text(
                            text = "当前显示标题：${resolveDreamTitle(entry.titleFinal, entry.titleAi, entry.recordedAt)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = uiState.editableTitle,
                            onValueChange = viewModel::updateTitleInput,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("梦记录标题") },
                            supportingText = { Text("留空后会回退到 AI 标题或默认时间标题。") },
                        )
                        Text("录音时间：${formatRecordedAt(entry.recordedAt)}")
                    }
                    uiState.mainAudioAsset?.let { asset ->
                        Text("录音时长：${formatDuration(asset.durationMs)}")
                    }
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("音频", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (uiState.playback.audioExists) {
                            "可以先回听，确认这条记录是否完整。"
                        } else {
                            "当前没有可用音频。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("${formatDuration(uiState.playback.positionMs)} / ${formatDuration(uiState.playback.durationMs)}")
                    uiState.audioFileMessage?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                    uiState.playback.errorMessage?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = viewModel::playAudio,
                            enabled = uiState.playback.canPlay && uiState.playback.playbackState != PlaybackState.PLAYING,
                        ) {
                            Text("播放")
                        }
                        OutlinedButton(
                            onClick = viewModel::pauseAudio,
                            enabled = uiState.playback.playbackState == PlaybackState.PLAYING,
                        ) {
                            Text("暂停")
                        }
                    }
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("转写", style = MaterialTheme.typography.titleMedium)
                    Text(
                        uiState.asrAvailabilityMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    uiState.latestProcessingJob?.errorMessage?.let { message ->
                        Text("失败原因：$message", color = MaterialTheme.colorScheme.error)
                    }
                    if (uiState.hasUnsavedChanges) {
                        Text(
                            "请先保存当前修改，再重新转写。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = viewModel::transcribe,
                        enabled = !uiState.isLoading &&
                            uiState.canTranscribe &&
                            !uiState.hasUnsavedChanges &&
                            !uiState.isSavingEdits,
                    ) {
                        Text(if (uiState.latestTranscript == null) "开始转写" else "重新转写")
                    }

                    uiState.latestTranscript?.let { transcript ->
                        OutlinedTextField(
                            value = uiState.editableTranscript,
                            onValueChange = viewModel::updateTranscriptInput,
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 6,
                            label = { Text("Transcript 文本") },
                            supportingText = {
                                Text("这里保存的是用户最终修正版，不会覆盖原始 transcript。")
                            },
                        )
                        Text(
                            "原始 transcript",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            transcript.transcriptText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } ?: Text(
                        text = "还没有转写结果，回听确认没问题后再开始转写。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("保存状态", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = when {
                            uiState.isSavingEdits -> "正在保存..."
                            uiState.hasUnsavedChanges -> "未保存修改"
                            else -> "已保存"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    uiState.saveMessage?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.primary)
                    }
                    uiState.errorMessage?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = viewModel::saveEdits,
                        enabled = uiState.canSaveEdits,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (uiState.isSavingEdits) "保存中..." else "保存修改")
                    }
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("后续入口", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (uiState.hasUnsavedChanges) {
                            "请先保存当前标题和 transcript，再进入候选确认。"
                        } else {
                            "保存完成后，再进入候选确认。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onOpenReview,
                        enabled = uiState.canOpenReview,
                    ) {
                        Text("进入候选确认")
                    }
                }
            }
        }
    }
}
