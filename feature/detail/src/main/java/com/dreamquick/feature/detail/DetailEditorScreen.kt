package com.dreamquick.feature.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dreamquick.core.common.time.formatDuration
import com.dreamquick.core.model.audio.SourceAudioState
import com.dreamquick.core.model.playback.PlaybackState
import com.dreamquick.core.model.processing.ProcessingJobStatus
import com.dreamquick.core.ui.component.tr
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailEditorScreen(
    model: DetailEditorViewModel,
    onOpenReview: () -> Unit,
    onManageModels: () -> Unit,
    speechAvailable: (() -> Boolean)?,
    relatedContent: @Composable (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by model.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.load() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { model.stopListening() }
    DisposableEffect(model) { onDispose { model.stopListening() } }

    val editor = state.editor
    if (editor != null) {
        JournalEditorScreen(editor, model::finishEdit)
        return
    }
    val entry = state.dreamEntry
    if (state.isLoading || state.loadFailed || entry == null) {
        LoadingPage(!state.isLoading, model::load, onBack)
        return
    }

    var deleting by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    val requestText: () -> Unit = {
        if (speechAvailable != null && !checking) {
            checking = true
            scope.launch {
                try {
                    if (withContext(Dispatchers.IO) { speechAvailable() }) model.transcribe()
                    else onManageModels()
                } finally {
                    checking = false
                }
            }
        }
    }
    val scroll = rememberScrollState()
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(tr("删除这段录音？", "Delete this recording?")) },
            text = {
                Text(
                    if (state.savedBody.isBlank()) tr(
                        "这篇梦还没有文字。删除后将无法回听或转写，录音也无法恢复。",
                        "This entry has no text yet. You won’t be able to play, transcribe or recover the recording.",
                    ) else tr(
                        "文字会保留，录音无法恢复。",
                        "Your text will stay. The recording can’t be recovered.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { deleting = false; model.deleteSourceAudio() },
                    enabled = state.canDeleteSourceAudio,
                ) { Text(tr("删除录音", "Delete recording"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = false }) { Text(tr("取消", "Cancel")) }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { BackButton(onBack) },
                actions = {
                    TextButton(onClick = model::beginEdit, enabled = state.canEdit) {
                        Text(if (state.draft != null) tr("继续编辑", "Resume edit") else tr("编辑", "Edit"))
                    }
                    if (state.audioAvailable || state.deletionIncomplete) {
                        Box {
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = tr("录音选项", "Audio options"))
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                if (speechAvailable != null && state.audioAvailable && !state.exceedsLimit) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (state.latestTranscript == null) tr("转成文字", "Transcribe")
                                                else tr("重新转写", "Transcribe again"),
                                            )
                                        },
                                        enabled = state.canTranscribe,
                                        onClick = { menu = false; requestText() },
                                    )
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (state.deletionIncomplete) tr("重试删除", "Retry deletion")
                                            else tr("删除录音", "Delete recording"),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    enabled = state.canDeleteSourceAudio,
                                    onClick = { menu = false; deleting = true },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (state.audioAvailable && !state.isDeleting) PlayerBar(state, model)
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(scroll)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val zh = LocalConfiguration.current.locales[0].language == "zh"
            val time = Instant.ofEpochMilli(entry.recordedAt).atZone(ZoneId.systemDefault())
            val date = if (zh) DateTimeFormatter.ofPattern("yyyy年M月d日  EEEE  ·  HH:mm", Locale.CHINA)
            else DateTimeFormatter.ofPattern("EEE, MMM d, yyyy  ·  HH:mm", Locale.ENGLISH)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    date.format(time),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                entry.titleFinal?.takeIf(String::isNotBlank)?.let { title ->
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 30.sp, lineHeight = 40.sp),
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }

            if (state.draft != null) {
                TextButton(onClick = model::beginEdit) {
                    Text(tr("有一份草稿，接着写", "Continue your draft"))
                }
            }
            if (state.savedBody.isNotBlank()) {
                SelectionContainer {
                    Text(
                        state.savedBody,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 32.sp),
                    )
                }
            } else if (!state.processing) {
                TextButton(onClick = model::beginEdit) {
                    Text(tr("补写几句", "Add a few words"))
                }
            }
            if (!entry.isTextOnly) RecordingNote(state, model, speechAvailable != null, requestText)
            state.issue?.let { issue ->
                Text(
                    when (issue) {
                        DetailIssue.QUEUE -> tr("转写操作失败，请重试。", "Couldn’t update transcription. Try again.")
                        DetailIssue.DELETE -> tr("录音未能删除，请重试。", "Couldn’t delete this recording. Try again.")
                        DetailIssue.OBSERVE -> tr("转写状态暂时无法更新。", "Can’t refresh transcription right now.")
                        DetailIssue.PLAYBACK -> tr("录音暂时无法播放。", "Can’t play this recording right now.")
                    },
                    color = MaterialTheme.colorScheme.error,
                )
                if (issue == DetailIssue.OBSERVE) {
                    TextButton(onClick = model::load) { Text(tr("刷新", "Refresh")) }
                }
            }
            entry.summaryFinal?.takeIf { it.isNotBlank() && it != state.savedBody }?.let { note ->
                Text(
                    tr("醒后随记", "On waking"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (entry.confirmedTags.isNotEmpty()) {
                Text(
                    entry.confirmedTags.joinToString("  ·  ") { it.value },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (state.savedBody.isNotBlank()) {
                key(state.savedBody) { relatedContent(entry.id) }
            }
            state.latestTranscript?.transcriptText?.takeIf(String::isNotBlank)?.let { raw ->
                var expanded by remember { mutableStateOf(false) }
                HorizontalDivider()
                TextButton(onClick = { expanded = !expanded }) {
                    Text(tr("原始转写", "Original transcript"))
                    Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
                }
                if (expanded) {
                    SelectionContainer {
                        Text(raw, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (state.canOpenReview) {
                TextButton(onClick = onOpenReview) { Text(tr("整理这篇梦", "Reflect")) }
            }
        }
    }
}

@Composable
private fun RecordingNote(state: DetailEditorUiState, model: DetailEditorViewModel, hasEngine: Boolean, requestText: () -> Unit) {
    val job = state.latestJob
    val message = when {
        state.deletionIncomplete -> tr("录音未能彻底删除，请重试。", "Recording deletion is incomplete. Try again.")
        state.sourceAudioState == SourceAudioState.DeletedByUser -> tr("录音已删除", "Recording deleted")
        !state.audioAvailable -> tr("找不到录音文件。", "Recording file missing.")
        !hasEngine -> null
        state.cancelling -> tr("正在取消转写…", "Stopping transcription…")
        state.requesting || job?.status == ProcessingJobStatus.QUEUED -> tr("等待转写", "Waiting to transcribe")
        state.processing -> tr("正在转成文字，可以先离开。", "Transcribing. You can leave this page.")
        job?.status == ProcessingJobStatus.CANCELED -> tr("已取消转写。", "Transcription canceled.")
        state.exceedsLimit -> tr("录音超过十分钟，暂时只能回听。", "Recordings over ten minutes can only be played back.")
        job?.status == ProcessingJobStatus.FAILED -> when (job.errorCode) {
            "ModelNotReady", "ModelMissing", "MODEL_DIR_UNAVAILABLE" -> tr(
                "原声已保存。安装离线语音包后就能转成文字。",
                "Your recording is saved. Add the speech pack to transcribe it.",
            )
            "RecognitionReturnedEmpty", "RECOGNITION_RETURNED_EMPTY" -> tr("没听清这段录音。", "No clear speech was found.")
            "SCHEDULER" -> tr("暂时无法在后台转写，请稍后再试。", "Background transcription is unavailable. Try again later.")
            "CANCELED" -> tr("已取消转写。", "Transcription canceled.")
            "INTERRUPTED" -> tr("转写中断，录音已保留。", "Transcription was interrupted. Your audio is safe.")
            else -> tr("转写没能完成，录音已保留。", "Transcription failed. Your audio is safe.")
        }
        state.latestTranscript == null -> tr("原声已保存。", "Your recording is saved.")
        else -> null
    }
    if (message != null) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.processing) {
                TextButton(enabled = !state.cancelling && !state.requesting, onClick = model::cancelTranscription) {
                    Text(tr("取消转写", "Cancel transcription"))
                }
            } else if (state.canTranscribe) {
                TextButton(onClick = requestText) {
                    Text(if (job == null || job.errorCode == "ModelNotReady") tr("转成文字", "Transcribe") else tr("重新转写", "Retry transcription"))
                }
            }
        }
    }
}

@Composable
private fun PlayerBar(state: DetailEditorUiState, model: DetailEditorViewModel) {
    val status = state.playback
    val duration = status.durationMs.takeIf { it > 0 } ?: state.mainAudioAsset?.durationMs ?: 0L
    val playing = status.playbackState == PlaybackState.PLAYING
    val playLabel = if (playing) tr("暂停", "Pause") else tr("回听", "Play recording")
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    val trackLabel = tr("播放进度", "Playback position")
    Surface {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                IconButton(
                    onClick = model::togglePlayback,
                    enabled = status.playbackState != PlaybackState.PREPARING,
                    modifier = Modifier.size(52.dp).background(MaterialTheme.colorScheme.primary, CircleShape)
                        .semantics { contentDescription = playLabel },
                ) {
                    val tint = MaterialTheme.colorScheme.onPrimary
                    if (playing) {
                        Canvas(Modifier.size(24.dp)) {
                            for (left in listOf(.22f, .60f)) {
                                drawRect(tint, Offset(left * size.width, .16f * size.height), Size(.18f * size.width, .68f * size.height))
                            }
                        }
                    } else {
                        Icon(Icons.Default.PlayArrow, null, tint = tint)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Slider(
                        value = dragPosition ?: status.positionMs.coerceIn(0, duration).toFloat(),
                        onValueChange = { dragPosition = it },
                        onValueChangeFinished = {
                            dragPosition?.let { model.seekTo(it.toLong()) }
                            dragPosition = null
                        },
                        valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                        enabled = status.durationMs > 0 && status.playbackState != PlaybackState.ERROR &&
                            status.playbackState != PlaybackState.COMPLETED,
                        modifier = Modifier.semantics { contentDescription = trackLabel },
                    )
                    val time = formatDuration(dragPosition?.toLong() ?: status.positionMs) + "  /  " + formatDuration(duration)
                    val failed = status.playbackState == PlaybackState.ERROR
                    Text(
                        if (failed) tr("无法播放，再试一次。", "Playback failed. Try again.") else time,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
