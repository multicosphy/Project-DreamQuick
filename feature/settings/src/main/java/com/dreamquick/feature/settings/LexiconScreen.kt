package com.dreamquick.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dreamquick.core.model.lexicon.LexiconCategory
import com.dreamquick.core.ui.component.AppScaffold
import com.dreamquick.core.ui.component.tr

@Composable
fun LexiconScreen(viewModel: LexiconViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(viewModel) { viewModel.load() }

    state.pendingDeleteItem?.let { word ->
        AlertDialog(
            onDismissRequest = { viewModel.requestDelete(null) },
            title = { Text(tr("删除这个词？", "Delete this word?")) },
            text = {
                Text(
                    tr(
                        "以后不再自动纠正「${word.phrase}」。过去的梦记不会改变。",
                        "New transcripts won’t use “${word.phrase}”. Past entries won’t change.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDelete, enabled = !state.isSaving) {
                    Text(tr("删除", "Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.requestDelete(null) }, enabled = !state.isSaving) {
                    Text(tr("取消", "Cancel"))
                }
            },
        )
    }
    state.editorState?.let { draft ->
        Editor(draft, state.isSaving, viewModel::edit, viewModel::saveEditor)
    }

    AppScaffold(
        title = tr("我的词表", "Dictionary"),
        onBack = onBack,
        actions = {
            IconButton(onClick = { viewModel.openEditor() }, enabled = !state.isSaving) {
                Icon(Icons.Outlined.Add, tr("添加词条", "Add word"))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        ) {
            item {
                Text(
                    tr("常听错的名字，在这里写一遍。只会改正以后的转写。",
                        "Teach the recorder how to spell a name. This only affects new transcripts."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = state.query, onValueChange = viewModel::updateQuery,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    placeholder = { Text(tr("查找词条", "Search words")) },
                    trailingIcon = if (state.query.isBlank()) null else ({
                        IconButton(onClick = { viewModel.updateQuery("") }) {
                            Icon(Icons.Outlined.Clear, tr("清空搜索", "Clear search"))
                        }
                    }),
                    singleLine = true,
                )
            }
            state.issue?.let { issue ->
                item {
                    IssueLabel(issue)
                    if (issue == LexiconIssue.LOAD) {
                        TextButton(onClick = viewModel::load) { Text(tr("再试一次", "Try again")) }
                    }
                }
            }
            if (state.isLoading) {
                item { CircularProgressIndicator() }
            } else if (state.items.isEmpty() && state.issue == null) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 30.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            if (state.query.isBlank()) tr("词表还是空的", "No words yet")
                            else tr("没有找到这个词", "No matching words"),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Button(onClick = { viewModel.openEditor() }) { Text(tr("添加词条", "Add word")) }
                    }
                }
            } else {
                items(state.items, key = { it.id }) { word ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).clickable(
                                enabled = !state.isSaving,
                                role = Role.Button,
                                onClickLabel = tr("编辑", "Edit"),
                                onClick = { viewModel.openEditor(word) },
                            ).padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(word.category.label(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(word.phrase, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (word.aliases.isEmpty()) tr("还没有要纠正的写法", "No corrections added")
                                else word.aliases.joinToString(tr("、", ", ")),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val toggle = tr("纠正为${word.phrase}", "Correct to ${word.phrase}")
                        Switch(
                            checked = word.enabled,
                            enabled = !state.isSaving,
                            onCheckedChange = { viewModel.toggleEnabled(word, it) },
                            modifier = Modifier.semantics { contentDescription = toggle },
                        )
                        IconButton(onClick = { viewModel.requestDelete(word) }, enabled = !state.isSaving) {
                            Icon(Icons.Outlined.Delete, tr("删除${word.phrase}", "Delete ${word.phrase}"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Editor(
    state: LexiconEditorState,
    busy: Boolean,
    edit: (LexiconEditorState?) -> Unit,
    save: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { edit(null) },
        title = { Text(if (state.id == null) tr("添加词条", "Add word") else tr("编辑词条", "Edit word")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = state.phraseInput, onValueChange = { edit(state.copy(phraseInput = it)) },
                    label = { Text(tr("正确写法", "Correct spelling")) },
                    placeholder = { Text(tr("例如，南锣鼓巷", "For example, Leila")) },
                    singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.aliasesInput, onValueChange = { edit(state.copy(aliasesInput = it)) },
                    label = { Text(tr("常见错字，每行一种", "Misheard spellings, one per line")) },
                    placeholder = { Text(tr("南罗鼓巷", "Layla")) },
                    minLines = 2, maxLines = 5, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                )
                if (state.aliases.isEmpty() && state.phraseInput.isNotBlank()) {
                    Text(
                        tr("可以先保存。填入错字后，才会自动纠正。", "You can save now. Add a misheard spelling to enable corrections."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.issue?.let { IssueLabel(it) }
                Column(Modifier.selectableGroup()) {
                    LexiconCategory.entries.forEach { category ->
                        val selected = state.category == category
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                                selected = selected,
                                enabled = !busy,
                                role = Role.RadioButton,
                                onClick = { edit(state.copy(category = category)) },
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = selected, onClick = null, enabled = !busy)
                            Text(category.label())
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("自动纠正", "Autocorrect"), Modifier.weight(1f))
                    val toggle = tr("自动纠正", "Autocorrect")
                    Switch(
                        checked = state.enabled, enabled = !busy, onCheckedChange = { edit(state.copy(enabled = it)) },
                        modifier = Modifier.semantics { contentDescription = toggle },
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = save, enabled = !busy && state.phraseInput.isNotBlank()) {
                Text(if (busy) tr("保存中…", "Saving…") else tr("保存", "Save"))
            }
        },
        dismissButton = {
            TextButton(onClick = { edit(null) }, enabled = !busy) { Text(tr("取消", "Cancel")) }
        },
    )
}

@Composable
private fun LexiconCategory.label() = when (this) {
    LexiconCategory.PERSON -> tr("人名", "Person")
    LexiconCategory.PLACE -> tr("地点", "Place")
    LexiconCategory.ORGANIZATION -> tr("机构", "Organization")
    LexiconCategory.CUSTOM -> tr("其他", "Other")
}

@Composable
private fun IssueLabel(issue: LexiconIssue) {
    Text(
        when (issue) {
            LexiconIssue.CONFLICT -> tr("这个词或错字已在词表里。请换一种写法。", "This spelling is already in your dictionary.")
            LexiconIssue.SAVE -> tr("没能保存这个词，请重试。", "Couldn’t save this word. Try again.")
            LexiconIssue.LOAD -> tr("暂时读不到词表。", "Couldn’t open your dictionary.")
            LexiconIssue.UPDATE -> tr("没能更新这个词，请重试。", "Couldn’t update this word. Try again.")
            LexiconIssue.DELETE -> tr("没能删除这个词，请重试。", "Couldn’t delete this word. Try again.")
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
}
