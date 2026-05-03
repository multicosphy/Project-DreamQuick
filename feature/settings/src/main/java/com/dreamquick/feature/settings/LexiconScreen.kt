package com.dreamquick.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dreamquick.core.model.lexicon.LexiconCategory
import com.dreamquick.core.model.lexicon.UserLexiconItem
import com.dreamquick.core.ui.component.AppScaffold

@Composable
fun LexiconScreen(
    viewModel: LexiconViewModel,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    uiState.pendingDeleteItem?.let { pendingItem ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteDialog,
            title = { Text(text = "确认删除词条？") },
            text = { Text(text = "将删除“${pendingItem.phrase}”，删除后不再参与纠错。") },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmDelete,
                    enabled = !uiState.isSaving,
                ) {
                    Text(text = "删除")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = viewModel::dismissDeleteDialog,
                    enabled = !uiState.isSaving,
                ) {
                    Text(text = "取消")
                }
            },
        )
    }

    uiState.editorState?.let { editorState ->
        LexiconEditorDialog(
            state = editorState,
            isSaving = uiState.isSaving,
            onDismiss = viewModel::dismissEditor,
            onPhraseChange = viewModel::updatePhraseInput,
            onAliasesChange = viewModel::updateAliasesInput,
            onCategoryChange = viewModel::updateCategory,
            onEnabledChange = viewModel::updateEnabled,
            onSave = viewModel::saveEditor,
        )
    }

    AppScaffold(
        title = "用户词表",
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
                Text(
                    text = "只维护会影响转写可读性的私人词条。",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            item {
                OutlinedTextField(
                    value = uiState.query,
                    onValueChange = viewModel::updateQuery,
                    label = { Text(text = "搜索标准词或 alias") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Button(
                    onClick = viewModel::openCreateEditor,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "新增词条")
                }
            }

            uiState.errorMessage?.let { message ->
                item {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (uiState.isLoading) {
                item {
                    CircularProgressIndicator()
                }
            }

            if (!uiState.isLoading && uiState.items.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "还没有词条",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "先新增一个常见错词或专有名词，让后续新转写更稳定。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            items(uiState.items, key = { it.id }) { item ->
                LexiconItemCard(
                    item = item,
                    onEdit = { viewModel.openEditEditor(item) },
                    onDelete = { viewModel.requestDelete(item) },
                    onToggleEnabled = { enabled ->
                        viewModel.toggleEnabled(item, enabled)
                    },
                )
            }
        }
    }
}

@Composable
private fun LexiconItemCard(
    item: UserLexiconItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = item.phrase,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "分类：${item.category.name.lowercase()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (item.aliases.isEmpty()) {
                    "未配置有效 alias，不参与纠错。"
                } else {
                    "alias：${item.aliases.joinToString("、")}"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.aliases.isEmpty()) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onEdit) {
                        Text(text = "编辑")
                    }
                    OutlinedButton(onClick = onDelete) {
                        Text(text = "删除")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (item.enabled) "启用中" else "已停用",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = item.enabled,
                        onCheckedChange = onToggleEnabled,
                    )
                }
            }
        }
    }
}

@Composable
private fun LexiconEditorDialog(
    state: LexiconEditorState,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onPhraseChange: (String) -> Unit,
    onAliasesChange: (String) -> Unit,
    onCategoryChange: (LexiconCategory) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = if (state.isEditMode) "编辑词条" else "新增词条")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = state.phraseInput,
                    onValueChange = onPhraseChange,
                    label = { Text(text = "标准词") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.aliasesInput,
                    onValueChange = onAliasesChange,
                    label = { Text(text = "Alias（每行一个）") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                state.aliasHintMessage?.let { hint ->
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hint.contains("不会参与纠错")) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Text(
                    text = "分类",
                    style = MaterialTheme.typography.labelLarge,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LexiconCategory.entries.forEach { category ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RadioButton(
                                selected = state.category == category,
                                onClick = { onCategoryChange(category) },
                            )
                            Text(
                                text = category.name.lowercase(),
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "启用该词条",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = onEnabledChange,
                    )
                }
                state.errorMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
                enabled = !isSaving,
            ) {
                Text(text = if (isSaving) "保存中" else "保存")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !isSaving,
            ) {
                Text(text = "取消")
            }
        },
    )
}
