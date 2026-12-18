package com.dreamquick.feature.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dreamquick.core.common.time.formatDuration
import com.dreamquick.core.model.audio.SourceAudioState
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.ui.component.AppScaffold
import com.dreamquick.core.ui.component.tr
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HistoryEditorScreen(
    viewModel: HistoryEditorViewModel,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    semanticResults: (@Composable (String) -> Unit)? = null,
    onWrite: (() -> Unit)? = null,
    onOpenDraft: ((String) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    // Loading the CPU model can take seconds. Never start a session on each keystroke.
    var submitted by remember { mutableStateOf(state.query.trim()) }
    fun submitMeaning() {
        submitted = state.query.trim()
        viewModel.searchByMeaning(true)
        focus.clearFocus()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }

    JournalDialogs(state, viewModel)
    AppScaffold(
        title = tr("梦记", "Journal"),
        onBack = onBack,
        actions = {
            if (onWrite != null) {
                IconButton(onClick = onWrite) {
                    Icon(Icons.Default.Add, contentDescription = tr("写一篇", "Write a dream"))
                }
            }
        },
    ) { paddings ->
        Column(
            Modifier.fillMaxSize().padding(paddings).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 20.dp)) {
                TextField(
                    value = state.query,
                    onValueChange = viewModel::search,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    placeholder = { Text(tr("搜一段梦", "Search dreams")) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.search("") }) {
                                Icon(Icons.Default.Close, contentDescription = tr("清除搜索", "Clear search"))
                            }
                        }
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (state.byMeaning) submitMeaning() else focus.clearFocus()
                    }),
                )
                if (state.query.isNotBlank() && semanticResults != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = !state.byMeaning,
                            onClick = { viewModel.searchByMeaning(false) },
                            label = { Text(tr("原文", "Words")) },
                        )
                        FilterChip(
                            selected = state.byMeaning,
                            onClick = ::submitMeaning,
                            label = { Text(tr("按意思找", "Meaning")) },
                        )
                    }
                }
            }
            if (state.byMeaning && semanticResults != null) {
                Box(Modifier.widthIn(max = 680.dp).fillMaxWidth().weight(1f)) {
                    if (submitted == state.query.trim()) {
                        semanticResults(submitted)
                    } else {
                        TextButton(onClick = ::submitMeaning, modifier = Modifier.padding(horizontal = 16.dp)) {
                            Text(tr("查找相似片段", "Find similar passages"))
                        }
                    }
                }
            } else {
                key(state.query) {
                    Timeline(state, viewModel, onWrite, onOpenDraft, onOpenDetail)
                }
            }
        }
    }
}

@Composable
private fun Timeline(
    state: HistoryEditorUiState,
    viewModel: HistoryEditorViewModel,
    onWrite: (() -> Unit)?,
    onOpenDraft: ((String) -> Unit)?,
    onOpenDetail: (String) -> Unit,
) {
    val english = LocalConfiguration.current.locales[0].language != "zh"
    val zone = ZoneId.systemDefault()
    val locale = if (english) Locale.ENGLISH else Locale.SIMPLIFIED_CHINESE
    val month = remember(locale) { DateTimeFormatter.ofPattern(if (english) "MMMM yyyy" else "yyyy年 M月", locale) }
    val weekday = remember(locale) { DateTimeFormatter.ofPattern("EEE", locale) }
    val clock = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val list = rememberLazyListState()
    LazyColumn(
        state = list,
        modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 12.dp, bottom = 32.dp),
    ) {
        if (state.error == JournalError.READ || state.error == JournalError.DRAFTS) {
            item {
                val message = if (state.error == JournalError.DRAFTS) {
                    tr("暂时打不开草稿。", "Drafts couldn't be loaded.")
                } else {
                    tr("暂时读不到梦记。", "Your journal couldn't be loaded.")
                }
                Column(Modifier.padding(top = 20.dp)) {
                    Text(message, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = viewModel::load) { Text(tr("重试", "Try again")) }
                }
            }
        }
        if (state.drafts.isNotEmpty() && onOpenDraft != null) {
            item { SectionTitle(tr("草稿", "Drafts")) }
            items(state.drafts, key = { "draft/" + it.draftId }) { draft ->
                Text(
                    draft.title.ifBlank { draft.body.ifBlank { tr("未命名", "Untitled") } },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clickable { onOpenDraft(draft.draftId) }
                        .heightIn(min = 48.dp).padding(vertical = 14.dp),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        if (state.isEmpty || (state.items.isEmpty() && onOpenDraft == null && !state.isLoading && state.error == null)) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = 64.dp, end = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val searching = state.query.isNotBlank()
                    Text(
                        if (searching) tr("没找到这一段", "No matches") else tr("还没有梦记", "No dreams yet"),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    if (searching) {
                        TextButton(onClick = { viewModel.search("") }) { Text(tr("查看全部", "Show all dreams")) }
                    } else if (onWrite != null) {
                        TextButton(onClick = onWrite) { Text(tr("写下第一个梦", "Write your first dream")) }
                    }
                }
            }
        }
        itemsIndexed(state.items, key = { _, item -> "entry/" + item.id }) { index, entry ->
            val date = Instant.ofEpochMilli(entry.recordedAt).atZone(zone)
            val previous = state.items.getOrNull(index - 1)?.let { Instant.ofEpochMilli(it.recordedAt).atZone(zone) }
            if (previous == null || previous.year != date.year || previous.month != date.month) {
                SectionTitle(month.format(date))
            }
            var showMenu by remember { mutableStateOf(false) }
            val title = entryLabel(entry)
            Row(Modifier.fillMaxWidth().clickable { onOpenDetail(entry.id) }.padding(vertical = 14.dp)) {
                Column(Modifier.widthIn(min = 56.dp).padding(end = 10.dp)) {
                    Text(date.dayOfMonth.toString().padStart(2, '0'), style = MaterialTheme.typography.headlineSmall)
                    Text(weekday.format(date), color = muted, style = MaterialTheme.typography.labelMedium)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        emphasize(title, state.query),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!entry.title.isNullOrBlank() && entry.bodyPreview.isNotBlank()) {
                        Text(
                            emphasize(entry.bodyPreview, state.query),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = muted,
                        )
                    }
                    val audio = when {
                        entry.isTextOnly -> tr("文字", "Written")
                        entry.sourceAudioState == SourceAudioState.DeletedByUser -> tr("原声已删除", "Audio deleted")
                        entry.sourceAudioState == SourceAudioState.MissingUnexpectedly -> tr("找不到原声", "Audio missing")
                        else -> formatDuration(entry.durationMs)
                    }
                    Text(clock.format(date) + "   ·   " + audio, color = muted, style = MaterialTheme.typography.labelMedium)
                }
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = tr("更多操作", "More options"), tint = muted)
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(tr("改标题", "Rename")) },
                            onClick = { showMenu = false; viewModel.startTitleEdit(entry) },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("删除这篇", "Delete dream"), color = MaterialTheme.colorScheme.error) },
                            onClick = { showMenu = false; viewModel.requestDelete(entry) },
                        )
                    }
                }
            }
            HorizontalDivider(Modifier.padding(end = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (state.isLoading) {
            item { Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            } }
        } else if (state.hasMore && state.error != JournalError.READ) {
            item {
                if (state.error == JournalError.MORE) {
                    TextButton(onClick = viewModel::loadMore) { Text(tr("重试加载早些的梦", "Retry loading earlier dreams")) }
                } else {
                    LaunchedEffect(state.items.size) { viewModel.loadMore() }
                    Box(Modifier.fillMaxWidth().heightIn(min = 1.dp))
                }
            }
        }
    }
}

@Composable
private fun emphasize(value: String, query: String): AnnotatedString {
    val needle = query.trim()
    val style = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    return buildAnnotatedString {
        append(value)
        if (needle.isNotEmpty()) {
            var index = value.indexOf(needle, ignoreCase = true)
            while (index >= 0) {
                addStyle(style, index, index + needle.length)
                index = value.indexOf(needle, startIndex = index + needle.length, ignoreCase = true)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 6.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            modifier = Modifier.semantics { heading() }.padding(end = 14.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun entryLabel(entry: DreamEntrySummary): String = entry.title?.takeIf { it.isNotBlank() }
    ?: entry.bodyPreview.takeIf { it.isNotBlank() }
    ?: tr("无题", "Untitled")

@Composable
private fun JournalDialogs(state: HistoryEditorUiState, viewModel: HistoryEditorViewModel) {
    if (state.editingItemId != null) {
        AlertDialog(
            onDismissRequest = viewModel::cancelTitleEdit,
            title = { Text(tr("改标题", "Rename dream")) },
            text = {
                OutlinedTextField(
                    value = state.editingTitle,
                    onValueChange = viewModel::updateEditingTitle,
                    label = { Text(tr("标题", "Title")) },
                    enabled = !state.writing,
                    singleLine = true,
                    isError = state.error == JournalError.RENAME,
                    supportingText = {
                        if (state.error == JournalError.RENAME) Text(tr("没保存成功，请重试。", "Couldn't save. Try again."))
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::saveTitleEdit, enabled = !state.writing) { Text(tr("保存", "Save")) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelTitleEdit, enabled = !state.writing) { Text(tr("取消", "Cancel")) }
            },
        )
    }
    state.pendingDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteDialog,
            title = { Text(tr("删除这篇梦记？", "Delete this dream?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(entryLabel(item), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (!item.isTextOnly && item.sourceAudioState == SourceAudioState.Available) {
                            tr("文字和原声都会删除，无法恢复。", "The entry and its recording will be permanently deleted.")
                        } else {
                            tr("删除后无法恢复。", "This can't be undone.")
                        },
                    )
                    if (state.error == JournalError.DELETE) {
                        Text(tr("没能删除，请重试。", "Couldn't delete. Try again."), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDelete, enabled = !state.writing) {
                    Text(tr("删除", "Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeleteDialog, enabled = !state.writing) { Text(tr("取消", "Cancel")) }
            },
        )
    }
}
