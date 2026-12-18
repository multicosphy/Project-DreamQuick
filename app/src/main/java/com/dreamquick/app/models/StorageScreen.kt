package com.dreamquick.app.models

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dreamquick.core.domain.repository.RelationRepository
import com.dreamquick.core.ui.component.AppScaffold
import com.dreamquick.core.ui.component.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class Action { IMPORT, DOWNLOAD, REMOVE }
internal enum class Notice { READY, REMOVED, INTERRUPTED, BAD_FILE, NO_SPACE, STORE_FAILED, REMOVE_FAILED, CLEANUP_FAILED, NO_PICKER }

/** Activity scope survives temporary disposal of the private navigation subtree during SAF. */
internal class StorageJobs(private val saved: SavedStateHandle) : ViewModel() {
    var active by mutableStateOf<Pair<ModelPack, Action>?>(null)
        private set
    var notice by mutableStateOf(if (saved.remove<Boolean>("installing") == true) Notice.INTERRUPTED else null)
        private set
    var revision by mutableStateOf(0)
        private set
    private var job: Job? = null

    fun noPicker() { notice = Notice.NO_PICKER }
    fun cancel() { job?.cancel() }

    fun run(pack: ModelPack, action: Action, models: OfflineModels, relations: RelationRepository,
            activity: ComponentActivity? = null, archive: Uri? = null) {
        if (active != null) return
        notice = null
        active = pack to action
        saved["installing"] = true
        job = viewModelScope.launch {
            var removed = false
            try {
                when (action) {
                    Action.IMPORT -> models.importPack(pack, checkNotNull(archive))
                    Action.DOWNLOAD -> models.download(pack, checkNotNull(activity))
                    Action.REMOVE -> {
                        models.remove(pack)
                        removed = true
                        if (pack == ModelPack.SEMANTICS) relations.clearVectors()
                    }
                }
                notice = if (removed) Notice.REMOVED else Notice.READY
            } catch (cancelled: CancellationException) {
                notice = Notice.INTERRUPTED
                throw cancelled
            } catch (error: Exception) {
                notice = when {
                    removed -> Notice.CLEANUP_FAILED
                    action == Action.REMOVE -> Notice.REMOVE_FAILED
                    error.message == "Not enough storage" -> Notice.NO_SPACE
                    action == Action.DOWNLOAD -> Notice.STORE_FAILED
                    else -> Notice.BAD_FILE
                }
            } finally {
                saved.remove<Boolean>("installing")
                revision++
                active = null
            }
        }
    }
}

@Composable
fun StorageScreen(models: OfflineModels, relations: RelationRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.hostActivity() }
    val jobs = remember(activity) { ViewModelProvider(activity)[StorageJobs::class.java] }
    var stats by remember { mutableStateOf<DiskStats?>(null) }
    var statuses by remember { mutableStateOf<Map<ModelPack, ModelStatus>>(emptyMap()) }
    var readFailed by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var removing by remember { mutableStateOf<ModelPack?>(null) }
    LaunchedEffect(models, jobs.active, jobs.revision, reload) {
        readFailed = false
        try {
            stats = DiskStats.read(context.applicationContext)
            do {
                statuses = ModelPack.entries.associateWith { models.status(it) }
                if (jobs.active?.second != Action.DOWNLOAD) break
                delay(850)
            } while (true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            readFailed = true
        }
    }
    // Stable pack-specific keys let the registry deliver a pending result after re-authentication.
    val pickers = remember(activity) { mutableMapOf<ModelPack, ActivityResultLauncher<Array<String>>>() }
    if (models.enginesIncluded) {
        DisposableEffect(activity, models, relations) {
            ModelPack.entries.forEach { pack ->
                pickers[pack] = activity.activityResultRegistry.register(
                    "dreamquick.model." + pack.name, ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) jobs.run(pack, Action.IMPORT, models, relations, archive = uri)
                }
            }
            onDispose { pickers.values.forEach { it.unregister() } }
        }
    }

    AppScaffold(title = tr("离线模型和存储", "Offline models and storage"), onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 14.dp),
        ) {
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            val footprint = stats?.footprint
            val modelBytes = statuses.takeIf { it.size == ModelPack.entries.size }?.values?.sumOf { it.bytes }
            val heading = when {
                footprint != null -> tr("应用占用", "App storage")
                stats != null -> tr("下列文件合计", "Files listed below")
                else -> tr("正在检查存储", "Checking storage")
            }
            Text(heading, style = MaterialTheme.typography.titleMedium, color = muted)
            Text(stats?.displayedBytes(modelBytes).formatted(), style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(10.dp))
            if (footprint != null) {
                StorageLine(tr("应用程序", "App"), footprint.program)
                StorageLine(tr("用户数据（不含缓存）", "Data excluding cache"), footprint.dataExcludingCache)
                StorageLine(tr("缓存", "Cache"), footprint.cache)
                Spacer(Modifier.height(12.dp))
                Text(tr("其中", "Included files"), style = MaterialTheme.typography.labelMedium, color = muted)
            } else if (stats != null) {
                Text(tr("暂时读不到系统统计，以下仅计算录音、梦记和模型。",
                    "System totals are unavailable. Only recordings, entries and models are counted."),
                    style = MaterialTheme.typography.bodySmall, color = muted)
            }
            StorageLine(tr("原声", "Recordings"), stats?.audio)
            StorageLine(tr("梦记与索引", "Journal and index"), stats?.database)
            StorageLine(tr("模型文件", "Model files"), modelBytes)
            if (models.enginesIncluded) {
                Text(tr("下载目录里的 ZIP 另占空间。导入完成后，应用只使用已安装的模型。",
                    "ZIP files in Downloads take extra space. Once imported, the app uses its installed copy."),
                    style = MaterialTheme.typography.bodySmall, color = muted)
            }
            if (readFailed) {
                TextButton(onClick = { reload++ }) { Text(tr("读取失败，点此重试", "Couldn’t check storage. Retry")) }
            }
            Spacer(Modifier.height(22.dp))
            Text(tr("离线模型", "Offline models"), style = MaterialTheme.typography.headlineSmall)
            if (!models.enginesIncluded) {
                Text(
                    tr("轻量版可以录音、写梦、回听和搜原文。想用本机转写和相似片段，可直接升级到增强版。请保留当前应用。",
                        "Lite includes recording, writing, playback and keyword search. Upgrade for optional offline transcription and similar passages. Keep this app installed when upgrading."),
                    style = MaterialTheme.typography.bodyMedium, color = muted,
                )
            } else Text(
                tr("录音、写字、回听和搜原文都不用装模型。", "Record, write, listen and search by keyword without installing a model."),
                style = MaterialTheme.typography.bodyMedium, color = muted,
            )
            jobs.notice?.let { NoticeText(it) }
            ModelPack.entries.forEach { pack ->
                val status = statuses[pack]
                // A previous preview may already have stored models before the Lite upgrade.
                if (!models.enginesIncluded && (status?.bytes ?: 0L) == 0L) return@forEach
                Spacer(Modifier.height(18.dp))
                HorizontalDivider()
                Spacer(Modifier.height(18.dp))
                val active = jobs.active
                Text(pack.title(), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (pack == ModelPack.SPEECH) tr("把中文或英文录音转成文字。", "Turn Chinese and English recordings into text.")
                    else tr("找出两篇梦里相似的片段，也可以跨语言查找。", "Find similar passages, even across languages."),
                    color = muted, style = MaterialTheme.typography.bodyMedium,
                )
                val label = when {
                    active?.first == pack -> when (active.second) {
                        Action.DOWNLOAD -> tr("正在下载", "Downloading")
                        Action.IMPORT -> tr("正在校验文件", "Checking files")
                        Action.REMOVE -> tr("正在移除", "Removing")
                    }
                    status == null -> tr("正在检查", "Checking")
                    !models.enginesIncluded -> tr("旧版留下的文件，轻量版未使用", "Kept from an earlier version. Unused in Lite")
                    status.corrupt -> tr("文件不完整，请重新导入", "Incomplete files. Import again")
                    status.installed -> tr("已安装", "Installed")
                    else -> tr("未安装", "Not installed")
                }
                val size = when {
                    active?.first == pack || status == null -> pack.bytes.formatted()
                    status.installed || !models.enginesIncluded -> tr("占用 ", "Using ") + status.bytes.formatted()
                    status.corrupt -> tr("重新安装需 ", "Reinstall needs ") + pack.bytes.formatted()
                    else -> tr("安装后增加约 ", "Adds about ") + pack.bytes.formatted()
                }
                Text(label + "  ·  " + size, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 8.dp))
                when {
                    active?.first == pack -> {
                        val fraction = status?.progress
                        if (fraction != null) LinearProgressIndicator({ fraction }, Modifier.fillMaxWidth())
                        else LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (active.second != Action.REMOVE) {
                            TextButton(onClick = jobs::cancel) { Text(tr("取消", "Cancel")) }
                        }
                    }
                    status?.installed == true || status?.corrupt == true -> {
                        TextButton(onClick = { removing = pack }, enabled = active == null) {
                            Text(tr("移除模型", "Remove model"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                if (models.enginesIncluded && status?.installed == false && active?.first != pack) {
                    InstallButtons(
                        enabled = active == null,
                        playDelivery = stats?.playDelivery == true,
                        onImport = {
                            try {
                                pickers.getValue(pack).launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                            } catch (_: android.content.ActivityNotFoundException) { jobs.noPicker() }
                        },
                        onDownload = { jobs.run(pack, Action.DOWNLOAD, models, relations, activity = activity) },
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            if (models.enginesIncluded && statuses.values.any { !it.installed }) {
                Text(tr("导入时直接选对应的 ZIP 文件，无需解压。", "Choose the matching ZIP file without unzipping it."),
                    color = muted, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(28.dp))
        }
    }
    removing?.let { pack ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(tr("移除", "Remove ") + pack.title() + tr("？", "?")) },
            text = {
                Text(if (pack == ModelPack.SEMANTICS) tr("相似梦索引也会清空。已标记的关联、原声和文字都会保留。", "The search index will be cleared. Links you saved, recordings and text will stay.")
                    else tr("已保存的原声和文字都会保留。重新安装后可以继续转写。", "Your recordings and text will stay. Install again to resume transcription."))
            },
            confirmButton = {
                TextButton(onClick = { removing = null; jobs.run(pack, Action.REMOVE, models, relations) }) {
                    Text(tr("移除", "Remove"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(tr("取消", "Cancel")) } },
        )
    }
}

@Composable
private fun StorageLine(label: String, bytes: Long?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(bytes.formatted(), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun InstallButtons(enabled: Boolean, playDelivery: Boolean, onImport: () -> Unit, onDownload: () -> Unit) {
    if (!playDelivery) {
        Button(onClick = onImport, enabled = enabled) { Text(tr("导入 ZIP", "Import ZIP")) }
        return
    }
    val buttons: @Composable () -> Unit = {
        Button(onClick = onDownload, enabled = enabled) { Text(tr("从 Google Play 下载", "Get from Google Play")) }
        OutlinedButton(onClick = onImport, enabled = enabled) { Text(tr("导入 ZIP", "Import ZIP")) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 370.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { buttons() }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { buttons() }
        }
    }
}

@Composable
private fun NoticeText(notice: Notice) {
    val message = when (notice) {
        Notice.READY -> tr("已安装，可以离线使用了。", "Ready to use offline.")
        Notice.REMOVED -> tr("已移除。原声和文字已保留。", "Removed. Your recordings and text are unchanged.")
        Notice.INTERRUPTED -> tr("安装中断，请重新选择文件或下载。", "Installation stopped. Choose the file again or download it.")
        Notice.BAD_FILE -> tr("未能导入。请检查 ZIP 文件是否完整，并选对模型。", "Couldn’t import. Choose the complete ZIP for this model.")
        Notice.NO_SPACE -> tr("空间不足，请腾出空间后重试。", "Free up some space and try again.")
        Notice.STORE_FAILED -> tr("Google Play 未能下载。请检查网络，或直接导入 ZIP。", "Google Play couldn’t download. Check your connection or import a ZIP.")
        Notice.REMOVE_FAILED -> tr("没能移除，请稍后重试。", "Couldn’t remove the model. Try again.")
        Notice.CLEANUP_FAILED -> tr("模型已移除，索引清理失败。", "Model removed, but the index could not be cleared.")
        Notice.NO_PICKER -> tr("请启用手机的文件选择器后重试。", "Enable the system file picker and try again.")
    }
    Text(
        message, modifier = Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        color = if (notice in listOf(Notice.READY, Notice.REMOVED)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun Long?.formatted() = this?.let { Formatter.formatShortFileSize(LocalContext.current, it) } ?: "…"

@Composable
private fun ModelPack.title() = when (this) {
    ModelPack.SPEECH -> tr("中英转写", "Transcription")
    ModelPack.SEMANTICS -> tr("相似梦", "Related dreams")
}

private tailrec fun Context.hostActivity(): ComponentActivity = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.hostActivity()
    else -> error("No host activity")
}
