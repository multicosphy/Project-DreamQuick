package com.dreamquick.feature.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dreamquick.core.common.time.formatDuration
import com.dreamquick.core.common.time.formatRecordedAt
import com.dreamquick.core.model.playback.PlaybackState
import com.dreamquick.core.ui.component.AppScaffold

@Composable
fun DetailScreen(
    viewModel: DetailViewModel,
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
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "记录概览",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = uiState.statusLabel,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    uiState.dreamEntry?.let { entry ->
                        Text(
                            text = "录音时间：${formatRecordedAt(entry.recordedAt)}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    uiState.mainAudioAsset?.let { asset ->
                        Text(
                            text = "录音时长：${formatDuration(asset.durationMs)}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "音频",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (uiState.playback.audioExists) {
                            "可以先回听，确认这条记录是否完整。"
                        } else {
                            "当前没有可用音频。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${formatDuration(uiState.playback.positionMs)} / ${formatDuration(uiState.playback.durationMs)}",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    uiState.audioFileMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    uiState.playback.errorMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = viewModel::playAudio,
                            enabled = uiState.playback.canPlay && uiState.playback.playbackState != PlaybackState.PLAYING,
                        ) {
                            Text(text = "播放")
                        }
                        OutlinedButton(
                            onClick = viewModel::pauseAudio,
                            enabled = uiState.playback.playbackState == PlaybackState.PLAYING,
                        ) {
                            Text(text = "暂停")
                        }
                    }
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "转写",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = uiState.asrAvailabilityMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    uiState.errorMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    uiState.latestProcessingJob?.errorMessage?.let { message ->
                        Text(
                            text = "失败原因：$message",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Button(
                        onClick = viewModel::transcribe,
                        enabled = !uiState.isLoading && uiState.canTranscribe,
                    ) {
                        Text(text = if (uiState.latestTranscript == null) "开始转写" else "重新转写")
                    }

                    uiState.latestTranscript?.let { transcript ->
                        Text(
                            text = transcript.transcriptTextNormalized.ifBlank {
                                transcript.transcriptText
                            },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        if (transcript.transcriptTextNormalized.isNotBlank() &&
                            transcript.transcriptTextNormalized != transcript.transcriptText
                        ) {
                            Text(
                                text = "原始转写",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = transcript.transcriptText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } ?: Text(
                        text = "还没有转写结果，回听没问题后再开始转写。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "后续入口",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "转写完成后，再进入候选确认。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onOpenReview,
                        enabled = uiState.latestTranscript != null,
                    ) {
                        Text(text = "进入候选确认")
                    }
                }
            }
        }
    }
}
