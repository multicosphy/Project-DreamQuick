package com.dreamquick.feature.detail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dreamquick.core.ui.component.tr

@Composable
internal fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("返回", "Back"))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LoadingPage(failed: Boolean, retry: () -> Unit, onBack: () -> Unit) {
    Scaffold(topBar = { TopAppBar(title = {}, navigationIcon = { BackButton(onBack) }) }) { padding ->
        Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
            if (failed) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(tr("这篇暂时打不开。", "Couldn’t open this entry."))
                    TextButton(onClick = retry) { Text(tr("再试一次", "Try again")) }
                }
            } else {
                CircularProgressIndicator()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JournalEditorScreen(editor: JournalEditor, onDone: () -> Unit) {
    val state by editor.state.collectAsStateWithLifecycle()
    var askToLeave by remember(editor) { mutableStateOf(false) }
    val requestBack = {
        if (!state.busy) {
            if (state.changed) askToLeave = true else editor.keep()
        }
    }
    val bodyFocus = remember { FocusRequester() }
    BackHandler(onBack = requestBack)
    LaunchedEffect(state.finished) { if (state.finished) onDone() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { editor.flush() }
    DisposableEffect(editor) { onDispose { editor.flush() } }

    if (askToLeave) {
        AlertDialog(
            onDismissRequest = { askToLeave = false },
            title = { Text(tr("下次接着写？", "Finish writing later?")) },
            text = {
                Text(
                    if (state.newEntry) tr("可以从梦记里找到这份草稿。", "You’ll find this draft in your journal.")
                    else tr("原来的内容会保留。", "Your saved entry will stay as it is."),
                )
            },
            confirmButton = {
                TextButton(onClick = { askToLeave = false; editor.keep() }) {
                    Text(tr("保留草稿", "Keep draft"))
                }
            },
            dismissButton = {
                TextButton(onClick = { askToLeave = false; editor.discard() }) {
                    Text(tr("放弃修改", "Discard changes"), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(requestBack) },
                title = {
                    if (state.draftSaved && state.changed) {
                        Text(
                            tr("草稿已保存", "Draft saved"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    TextButton(onClick = editor::save, enabled = state.canSave) {
                        Text(if (state.busy) tr("保存中…", "Saving…") else tr("保存", "Save"))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            state.issue?.let { issue ->
                Text(
                    when (issue) {
                        EditIssue.SAVE -> tr("没能保存，请再试一次。", "Couldn’t save. Please try again.")
                        EditIssue.DRAFT -> tr("草稿未能保存，请先别关闭。", "Draft wasn’t saved. Keep this page open.")
                        EditIssue.DISCARD -> tr("没能移除草稿。", "Couldn’t remove this draft.")
                    },
                    color = MaterialTheme.colorScheme.error,
                )
            }
            PaperField(
                value = state.title,
                onChange = { editor.update(title = it) },
                hint = tr("标题（选填）", "Title (optional)"),
                style = MaterialTheme.typography.headlineLarge,
                enabled = !state.busy,
                singleLine = true,
                actions = KeyboardActions(onNext = { bodyFocus.requestFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
            PaperField(
                value = state.body,
                onChange = { editor.update(body = it) },
                hint = tr("还记得什么？", "What do you remember?"),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 32.sp),
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 280.dp).focusRequester(bodyFocus),
            )
            LaunchedEffect(editor) { bodyFocus.requestFocus() }
        }
    }
}

@Composable
private fun PaperField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    style: TextStyle,
    enabled: Boolean,
    modifier: Modifier,
    singleLine: Boolean = false,
    actions: KeyboardActions = KeyboardActions.Default,
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.semantics { contentDescription = hint },
        enabled = enabled,
        singleLine = singleLine,
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = if (singleLine) ImeAction.Next else ImeAction.Default),
        keyboardActions = actions,
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(hint, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                inner()
            }
        },
    )
}
