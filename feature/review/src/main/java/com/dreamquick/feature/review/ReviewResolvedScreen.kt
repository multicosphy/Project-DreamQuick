package com.dreamquick.feature.review

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dreamquick.core.model.dream.ReviewStatus
import com.dreamquick.core.ui.component.AppScaffold
import com.dreamquick.core.ui.component.tr

@Composable
fun ReviewResolvedScreen(viewModel: ReviewViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var leaveDialog by remember { mutableStateOf(false) }
    var addTag by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val back: () -> Unit = {
        if (!state.isSaving && !state.isGenerating) {
            if (state.dirty) leaveDialog = true else onBack()
        }
    }
    BackHandler(onBack = back)
    LaunchedEffect(viewModel) { viewModel.load() }

    if (leaveDialog) {
        AlertDialog(
            onDismissRequest = { leaveDialog = false },
            title = { Text(tr("还有改动没保存", "Unsaved changes")) },
            confirmButton = {
                TextButton(onClick = { leaveDialog = false }) { Text(tr("继续编辑", "Keep editing")) }
            },
            dismissButton = {
                TextButton(onClick = onBack) {
                    Text(tr("放弃改动", "Discard changes"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
    if (addTag) {
        NewTagDialog(
            onDismiss = { addTag = false },
            onAdd = { type, text ->
                viewModel.toggleCandidate(type, text, true)
                addTag = false
            },
        )
    }

    AppScaffold(
        title = tr("整理", "Reflect"),
        onBack = back,
        actions = {
            TextButton(onClick = viewModel::confirmReview, enabled = state.editable) {
                Text(if (state.isSaving) tr("保存中…", "Saving…") else tr("保存", "Save"))
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(Modifier.padding(28.dp))
                return@Column
            }
            if (state.error == ReviewError.READ) {
                Text(tr("暂时打不开这篇梦记。", "Couldn't open this dream."), Modifier.padding(20.dp))
                TextButton(onClick = viewModel::load) { Text(tr("重试", "Try again")) }
                return@Column
            }
            // Save failures must stay visible even if the keyboard covers the bottom of a long dream.
            if (state.error == ReviewError.SAVE || state.error == ReviewError.CHANGED) {
                Text(
                    if (state.error == ReviewError.CHANGED) {
                        tr("这篇梦记已经改过。请保留你的改动，重新打开后再试。", "The entry changed. Copy your edits before reopening it.")
                    } else {
                        tr("还没保存，改动留在这里了。请再试一次。", "Couldn't save. Your edits are still here. Try again.")
                    },
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                )
            }
            if (state.saved) {
                Text(
                    if (state.dreamEntry?.reviewStatus == ReviewStatus.PARTIAL) {
                        tr("已存好，下次可以接着整理。", "Saved for later.")
                    } else tr("已保存", "Saved"),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            LazyColumn(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
                contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (state.body.isNotBlank()) {
                    item {
                        Column {
                            var clipped by remember(state.body) { mutableStateOf(false) }
                            Text(
                                state.body,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = if (expanded) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { if (!expanded) clipped = it.didOverflowHeight },
                            )
                            if (expanded || clipped) {
                                TextButton(onClick = { expanded = !expanded }) {
                                    Text(if (expanded) tr("收起", "Show less") else tr("读完这一篇", "Read more"))
                                }
                            }
                        }
                    }
                    item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
                }
                item {
                    OutlinedTextField(
                        value = state.editableTitle,
                        onValueChange = viewModel::updateTitle,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = state.editable,
                        singleLine = true,
                        label = { Text(tr("标题", "Title")) },
                        textStyle = MaterialTheme.typography.titleLarge,
                        shape = MaterialTheme.shapes.medium,
                    )
                }
                item {
                    OutlinedTextField(
                        value = state.editableSummary,
                        onValueChange = viewModel::updateSummary,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = state.editable,
                        label = { Text(tr("随记", "Notes")) },
                        placeholder = { Text(tr("醒来时还记得什么？", "What stayed with you?")) },
                        minLines = 3,
                        maxLines = 10,
                        shape = MaterialTheme.shapes.medium,
                    )
                }
                item { SelectedTags(state, viewModel, onAdd = { addTag = true }) }
                if (state.canSuggest || state.isGenerating) {
                    item {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Suggestions(state, viewModel)
                    }
                }
                if (state.dreamEntry?.reviewStatus != ReviewStatus.CONFIRMED) {
                    item {
                        TextButton(onClick = viewModel::savePartial, enabled = state.editable) {
                            Text(tr("先存下，改天再整理", "Save for later"))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedTags(state: ReviewUiState, viewModel: ReviewViewModel, onAdd: () -> Unit) {
    Column {
        Text(tr("标签", "Tags"), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.confirmedTags().filter { it.type in journalTagTypes }.forEach { tag ->
                InputChip(
                    selected = true,
                    onClick = { viewModel.toggleCandidate(tag.type, tag.value, false) },
                    enabled = state.editable,
                    label = {
                        Text(
                            tagName(tag.type) + " · " + tag.value,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingIcon = { Icon(Icons.Default.Close, contentDescription = tr("移除", "Remove")) },
                )
            }
            TextButton(onClick = onAdd, enabled = state.editable) { Text(tr("添加标签", "Add tag")) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestions(state: ReviewUiState, viewModel: ReviewViewModel) {
    val result = state.latestAiResult
    if (result == null) {
        if (state.error == ReviewError.SUGGESTIONS) {
            Text(
                tr("暂时找不到线索，仍可手动整理。", "Suggestions are unavailable. You can still add your own notes."),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = viewModel::generateCandidates, enabled = state.canSuggest) {
            Text(if (state.isGenerating) tr("查找中…", "Looking…") else tr("从原文找线索", "Look for clues in the text"))
        }
        return
    }
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("原文摘录", "From the recording"), style = MaterialTheme.typography.titleMedium)
        val title = result.titleCandidate?.value
        val excerpt = result.summaryCandidate?.value
        if (excerpt != null) {
            Text(excerpt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (title != null && state.editableTitle.isBlank()) {
                TextButton(onClick = { viewModel.updateTitle(title) }, enabled = state.editable) {
                    Text(tr("用开头作标题", "Use opening as title"))
                }
            }
            if (excerpt != null && state.editableSummary.isBlank()) {
                TextButton(onClick = { viewModel.updateSummary(excerpt) }, enabled = state.editable) {
                    Text(tr("摘到随记里", "Copy to notes"))
                }
            }
        }
        val offered = result.emotionCandidates + result.sceneCandidates + result.characterCandidates + result.motifCandidates
        if (offered.isNotEmpty()) {
            Text(
                tr("原文里提到的词，点选后加入标签。", "Tap a suggestion to keep it as a tag."),
                style = MaterialTheme.typography.bodyMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                offered.forEach { tag ->
                    val selected = state.tags(tag.type).any { it.value == tag.value && it.confirmed }
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.toggleCandidate(tag.type, tag.value, !selected) },
                        enabled = state.editable,
                        label = { Text(tag.value) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewTagDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var type by remember { mutableStateOf("motif") }
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("添加标签", "Add tag")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    journalTagTypes.forEach { category ->
                        FilterChip(
                            selected = category == type,
                            label = { Text(tagName(category)) },
                            onClick = { type = category },
                        )
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(tagName(type)) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(type, text) }, enabled = text.isNotBlank()) { Text(tr("添加", "Add")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } },
    )
}

@Composable
private fun tagName(type: String) = when (type) {
    "emotion" -> tr("情绪", "Feeling")
    "character" -> tr("人物", "Person")
    "scene" -> tr("地点", "Place")
    else -> tr("主题", "Theme")
}
