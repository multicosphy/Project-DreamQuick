package com.dreamquick.feature.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.ui.component.AppScaffold

@Composable
fun HistoryEditorScreen(
    viewModel: HistoryEditorViewModel,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    AppScaffold(
        title = "历史",
        onBack = onBack,
    ) { paddingValues ->
        uiState.pendingDeleteItem?.let { pendingItem ->
            AlertDialog(
                onDismissRequest = viewModel::dismissDeleteDialog,
                title = { Text("确认删除这条梦记录？") },
                text = {
                    Text("将删除“${resolveItemTitle(pendingItem)}”，删除后将无法恢复。")
                },
                confirmButton = {
                    Button(
                        onClick = viewModel::confirmDelete,
                        enabled = uiState.deletingItemId == null,
                    ) {
                        Text("删除")
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = viewModel::dismissDeleteDialog,
                        enabled = uiState.deletingItemId == null,
                    ) {
                        Text("取消")
                    }
                },
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = "保留真正想回看的内容。",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            item {
                uiState.errorMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (uiState.isLoading) {
                item { CircularProgressIndicator() }
            }

            if (!uiState.isLoading && uiState.isEmpty) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("还没有梦记录", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "先录下一条，历史会自动出现。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            items(uiState.items, key = { it.id }) { item ->
                val isEditing = uiState.editingItemId == item.id
                val isSavingTitle = uiState.savingTitleItemId == item.id

                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isEditing) { onOpenDetail(item.id) },
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (isEditing) {
                            OutlinedTextField(
                                value = uiState.editingTitle,
                                onValueChange = viewModel::updateEditingTitle,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("梦记录标题") },
                                supportingText = {
                                    Text("留空后会回退到 AI 标题或默认时间标题。")
                                },
                            )
                        } else {
                            Text(
                                text = resolveItemTitle(item),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }

                        Text(
                            text = "${formatRecordedAt(item.recordedAt)}  ·  ${formatDuration(item.durationMs)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        if (isEditing) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = viewModel::saveTitleEdit,
                                    enabled = !isSavingTitle,
                                ) {
                                    Text(if (isSavingTitle) "保存中..." else "保存")
                                }
                                OutlinedButton(
                                    onClick = viewModel::cancelTitleEdit,
                                    enabled = !isSavingTitle,
                                ) {
                                    Text("取消")
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onOpenDetail(item.id) }) {
                                    Text("查看详情")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.startTitleEdit(item) },
                                    enabled = uiState.deletingItemId != item.id,
                                ) {
                                    Text("改标题")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.requestDelete(item) },
                                    enabled = uiState.deletingItemId != item.id,
                                ) {
                                    Text(if (uiState.deletingItemId == item.id) "删除中..." else "删除")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun resolveItemTitle(item: DreamEntrySummary): String {
    return resolveDreamTitle(
        titleFinal = item.title,
        titleAi = null,
        recordedAt = item.recordedAt,
    )
}
