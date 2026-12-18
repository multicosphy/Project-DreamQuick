package com.dreamquick.app.connections

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dreamquick.core.domain.inference.Connection
import com.dreamquick.core.domain.inference.DreamConnections
import com.dreamquick.core.domain.inference.Matches
import com.dreamquick.core.domain.repository.RelationRepository
import com.dreamquick.core.model.dream.JournalDocument
import com.dreamquick.core.ui.component.AppScaffold
import com.dreamquick.core.ui.component.tr
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
private fun date(instant: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    val pattern = tr("yyyy 年 M 月 d 日   ·   HH:mm", "d MMM yyyy   ·   HH:mm")
    return Instant.ofEpochMilli(instant).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern, locale))
}

@Composable
private fun PassageRow(doc: JournalDocument, excerpt: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(date(doc.recordedAt), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        doc.title?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(excerpt, style = MaterialTheme.typography.bodyMedium, maxLines = 3,
            overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Lookup(
    key: String,
    load: suspend ((Int, Int) -> Unit) -> Matches,
    storage: () -> Unit,
    searchingByClue: Boolean = false,
    show: @Composable (List<Connection>) -> Unit,
) {
    var attempt by remember(key) { mutableIntStateOf(0) }
    var results by remember(key, attempt) { mutableStateOf<Matches?>(null) }
    var failed by remember(key, attempt) { mutableStateOf(false) }
    var progress by remember(key, attempt) { mutableStateOf("") }
    LaunchedEffect(key, attempt) {
        try {
            results = load { done, total -> progress = " $done / $total" }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        } catch (_: LinkageError) {
            failed = true
        }
    }
    Column(Modifier.fillMaxWidth()) {
        when {
            failed -> TextButton(onClick = { attempt++ }) {
                Text(tr("没能完成查找，点此重试", "Couldn’t finish. Try again"))
            }
            results == null -> Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(tr("在本机查找", "Searching on this device") + progress, style = MaterialTheme.typography.bodySmall)
            }
            results?.needsPack == true -> TextButton(onClick = storage) {
                Text(tr("安装离线语义模型", "Add the offline search model"))
            }
            results?.items?.isEmpty() == true -> Text(tr("没找到相近的片段。", "No close passages found."),
                style = MaterialTheme.typography.bodyMedium)
        }
        results?.items?.takeIf { it.isNotEmpty() }?.let {
            Text(if (searchingByClue) tr("按线索找到了这些片段，点开对照原文。", "Found by your clue. Tap to compare passages.")
                else tr("有时只是场景相似。点开读读原文。", "The setting alone may be similar. Read the passages to compare."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            show(it)
        }
    }
}

@Composable
fun SemanticResults(query: String, engine: DreamConnections, open: (String) -> Unit, storage: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        if (query.isBlank()) {
            Text(tr("试试「一直赶不上车」", "Try “always missing the train”"),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Lookup(query, { report -> engine.search(query, report) }, storage) { rows ->
            LazyColumn {
                items(rows, key = { it.other.id }) { row ->
                    PassageRow(row.other, row.excerpt) { open(row.other.id) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
fun RelatedPassages(
    id: String, engine: DreamConnections, repository: RelationRepository,
    open: (String) -> Unit, storage: () -> Unit, semanticEnabled: Boolean = true,
) {
    var explore by remember(id) { mutableStateOf(false) }
    var choosing by remember(id) { mutableStateOf(false) }
    var selected by remember(id) { mutableStateOf<Connection?>(null) }
    var docs by remember(id) { mutableStateOf(emptyList<JournalDocument>()) }
    var decisions by remember(id) { mutableStateOf(emptyMap<String, String>()) }
    var refresh by remember(id) { mutableIntStateOf(0) }
    var updating by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(id, refresh, choosing) {
        try {
            val feedback = repository.feedback().mapNotNull {
                when (id) {
                    it.leftId -> it.rightId to it.decision
                    it.rightId -> it.leftId to it.decision
                    else -> null
                }
            }.toMap()
            decisions = feedback
            if (choosing || feedback.isNotEmpty() || explore) docs = repository.documents()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        }
    }
    val source = docs.firstOrNull { it.id == id }
    fun save(other: String, decision: String?) {
        if (updating) return
        updating = true
        failed = false
        scope.launch {
            try {
                repository.setFeedback(id, other, decision)
                selected = null
                refresh++
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                failed = true
            } finally {
                updating = false
            }
        }
    }
    fun compare(row: Connection) {
        selected = row
        if (source == null) refresh++
    }
    val linked = docs.filter { decisions[it.id] == "link" }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (linked.isEmpty()) tr("梦与梦", "Other dreams") else tr("以前也梦到过", "From another night"), Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = { choosing = true }) { Text(tr("手动关联", "Link a dream")) }
        }
        if (failed) Text(tr("操作没有完成，请重试。", "Couldn’t finish. Please try again."), color = MaterialTheme.colorScheme.error)
        for (doc in linked) {
            PassageRow(doc, doc.body) { compare(Connection(doc, source?.body.orEmpty(), doc.body, true)) }
        }
        if (explore) {
            var editingClue by remember(id) { mutableStateOf(false) }
            var clue by remember(id) { mutableStateOf("") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { explore = false }) { Text(tr("收起查找", "Close search")) }
                TextButton(onClick = {
                    editingClue = !editingClue
                    if (!editingClue) clue = ""
                }) {
                    Text(if (editingClue) tr("按整篇找", "Use whole entry") else tr("换条线索", "Try a clue"))
                }
            }
            if (editingClue) {
                var input by remember(id) { mutableStateOf("") }
                val focus = LocalFocusManager.current
                fun submit() {
                    if (input.isBlank()) return
                    focus.clearFocus()
                    clue = input.trim()
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(tr("还想找哪种经历？", "What felt familiar?")) },
                    placeholder = { Text(tr("比如，怎么也停不下来", "I couldn't make it stop")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                    trailingIcon = {
                        TextButton(onClick = { submit() }, enabled = input.isNotBlank()) {
                            Text(tr("查找", "Find"))
                        }
                    },
                )
                if (input.trim() != clue || clue.isEmpty()) {
                    Text(tr("这句话只用来查找，不会写进梦里。", "This clue won’t be saved in your journal."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!editingClue || clue.isNotBlank()) key(refresh, clue) {
                Lookup(id, { report ->
                    if (clue.isEmpty()) engine.related(id, report) else engine.byClue(id, clue, report)
                }, storage, searchingByClue = clue.isNotEmpty()) { rows ->
                    rows.filterNot { it.linked }.forEach { row ->
                        PassageRow(row.other, row.excerpt) { compare(row) }
                        TextButton(onClick = { compare(row) }, modifier = Modifier.align(Alignment.End)) {
                            Text(tr("对照原文 →", "Compare →"))
                        }
                    }
                }
            }
        } else if (semanticEnabled) {
            OutlinedButton(onClick = { explore = true; refresh++ }) {
                Text(tr("找相似片段", "Find similar passages"))
            }
        }
    }
    if (choosing) {
        FullPage(tr("关联梦记", "Link a dream"), { choosing = false }) {
            var query by remember { mutableStateOf("") }
            val choices = docs.filter { it.id != id &&
                (it.body.contains(query, true) || it.title.orEmpty().contains(query, true)) }
            OutlinedTextField(query, { query = it }, label = { Text(tr("搜标题或原文", "Search title or text")) },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            LazyColumn {
                if (choices.isEmpty()) item { Text(tr("没有其他可选的梦。", "No other dreams found."), Modifier.padding(vertical = 24.dp)) }
                items(choices, key = { it.id }) { doc ->
                    val link = decisions[doc.id]
                    when (link) {
                        "hide" -> TextButton(onClick = { save(doc.id, null) }) { Text(tr("已隐藏 · 恢复", "Hidden · Restore")) }
                        "link" -> Text(tr("已关联", "Linked"), color = MaterialTheme.colorScheme.primary)
                    }
                    PassageRow(doc, doc.body) {
                        choosing = false
                        compare(Connection(doc, source?.body.orEmpty(), doc.body, link == "link"))
                    }
                    HorizontalDivider()
                }
            }
        }
    }
    selected?.let { row ->
        if (source != null) {
            FullPage(tr("对照原文", "Side by side"), { selected = null }) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    Excerpt(source, row.original.ifBlank { source.body }) { selected = null }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Excerpt(row.other, row.excerpt) { selected = null; open(row.other.id) }
                    if (failed) Text(tr("没有保存，请重试。", "Couldn’t save. Try again."), color = MaterialTheme.colorScheme.error)
                }
                Button({ save(row.other.id, if (row.linked) null else "link") },
                    Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp), enabled = !updating,
                    shape = MaterialTheme.shapes.medium) {
                    Text(if (row.linked) tr("取消关联", "Unlink") else tr("把这两篇连起来", "Link these dreams"))
                }
                TextButton({ save(row.other.id, "hide") }, Modifier.fillMaxWidth(), enabled = !updating) {
                    Text(tr("隐藏这次关联", "Hide this match"))
                }
            }
        }
    }
}

@Composable
private fun Excerpt(doc: JournalDocument, text: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(date(doc.recordedAt), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text((doc.title?.takeIf { it.isNotBlank() } ?: tr("查看这一篇", "Open entry")) + "   ↗",
            style = MaterialTheme.typography.titleMedium)
        Text("“$text”", style = MaterialTheme.typography.titleLarge, lineHeight = 38.sp)
    }
}

@Composable
private fun FullPage(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        AppScaffold(title = title, onBack = close) { insets ->
            Column(Modifier.fillMaxSize().padding(insets).imePadding().padding(horizontal = 24.dp, vertical = 12.dp),
                content = content)
        }
    }
}
