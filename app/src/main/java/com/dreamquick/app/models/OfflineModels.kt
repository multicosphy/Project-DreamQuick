package com.dreamquick.app.models

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.dreamquick.app.BuildConfig
import com.dreamquick.core.domain.inference.InferenceGate
import com.google.android.gms.tasks.Task
import com.google.android.play.core.aipacks.AiPackManagerFactory
import com.google.android.play.core.aipacks.AiPackState
import com.google.android.play.core.aipacks.model.AiPackStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Each model has one active source. Keep Play assets in place; retain existing private installs. */
class OfflineModels(context: Context) {
    val enginesIncluded: Boolean = BuildConfig.ENGINES_INCLUDED
    private val app = context.applicationContext
    private val delivery by lazy { AiPackManagerFactory.getInstance(app) }
    private val operations = ModelPack.entries.associateWith { Mutex() }
    private val downloads = ConcurrentHashMap<ModelPack, AiPackState>()
    private val verified = ConcurrentHashMap<ModelPack, Stamp>()

    private data class Stamp(val path: String, val modified: List<Long>)

    private fun privateDir(pack: ModelPack): File = File(app.filesDir, when (pack) {
        ModelPack.SPEECH -> "sherpa-onnx/sherpa-onnx-paraformer-zh-2023-09-14"
        ModelPack.SEMANTICS -> "semantic-models/minilm-l12-v2-e8f8c211"
    })

    private fun deliveredDir(pack: ModelPack): File? =
        if (!enginesIncluded || app.packageName.endsWith(".preview")) null
        else delivery.getPackLocation(pack.playName)?.assetsPath()?.let(::File)

    /** Only check lengths here. Native inference still requires a verified digest. */
    fun availableOnDisk(pack: ModelPack): Boolean = enginesIncluded &&
        listOfNotNull(privateDir(pack), deliveredDir(pack)).any { dir ->
            pack.files.all { spec -> File(dir, spec.name).length() == spec.length }
        }

    /** Call on IO only. A new process revalidates weights before native code can see them. */
    fun directory(pack: ModelPack): File? {
        if (!enginesIncluded) return null
        val local = privateDir(pack)
        if (valid(pack, local)) return local
        return deliveredDir(pack)?.takeIf { valid(pack, it) }
    }

    private fun valid(pack: ModelPack, dir: File): Boolean {
        if (!dir.isDirectory || Files.isSymbolicLink(dir.toPath())) return false
        val stamp = Stamp(dir.absolutePath, pack.files.map { expected ->
            val file = File(dir, expected.name)
            if (!file.isFile || file.length() != expected.length || Files.isSymbolicLink(file.toPath())) return false
            file.lastModified()
        })
        if (verified[pack] == stamp) return true
        return try {
            pack.files.all { expected ->
                File(dir, expected.name).inputStream().use { ModelArchive.matches(it, expected) }
            }.also { if (it) verified[pack] = stamp }
        } catch (_: IOException) {
            // Play can invalidate or remove its directory during an app update.
            false
        }
    }

    suspend fun status(pack: ModelPack): ModelStatus = withContext(Dispatchers.IO) {
        val dir = directory(pack)
        val paths = listOfNotNull(privateDir(pack), deliveredDir(pack)).distinct()
        val size = paths.sumOf { path -> pack.files.sumOf { File(path, it.name).length() } }
        val active = downloads[pack]
        ModelStatus(
            installed = dir != null,
            bytes = size,
            corrupt = dir == null && paths.any { it.exists() },
            downloading = active != null,
            progress = active?.let { state ->
                state.totalBytesToDownload().takeIf { it > 0L }?.let { total ->
                    (state.bytesDownloaded().toFloat() / total).coerceIn(0f, 1f)
                }
            },
        )
    }

    suspend fun importPack(pack: ModelPack, uri: Uri) = withContext(Dispatchers.IO) {
        check(enginesIncluded)
        operations.getValue(pack).withLock {
            if (directory(pack) != null) return@withLock
            val target = privateDir(pack)
            val parent = checkNotNull(target.parentFile)
            check(parent.isDirectory || parent.mkdirs())
            check(parent.usableSpace > pack.bytes) { "Not enough storage" }
            val staging = Files.createTempDirectory(parent.toPath(), ".import-").toFile()
            try {
                val job = currentCoroutineContext()
                checkNotNull(app.contentResolver.openInputStream(uri)).use {
                    ModelArchive.extract(it, staging, pack.files) { job.ensureActive() }
                }
                InferenceGate.mutex.withLock {
                    job.ensureActive()
                    if (directory(pack) == null) {
                        verified.remove(pack)
                        // Existing invalid files can be replaced only after the whole archive verified.
                        if (target.exists()) ModelArchive.discard(target, pack.files)
                        Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
                    }
                }
            } finally {
                if (staging.exists()) ModelArchive.discard(staging, pack.files)
            }
        }
    }

    suspend fun download(pack: ModelPack, activity: Activity) = withContext(Dispatchers.IO) {
        check(enginesIncluded)
        operations.getValue(pack).withLock {
            if (directory(pack) != null) return@withLock
            val request = listOf(pack.playName)
            try {
                var state = checkNotNull(delivery.fetch(request).awaitResult().packStates()[pack.playName])
                var confirmed = false
                while (true) {
                    currentCoroutineContext().ensureActive()
                    downloads[pack] = state
                    when (state.status()) {
                        AiPackStatus.COMPLETED -> {
                            checkNotNull(directory(pack)) { "Invalid Play model" }
                            break
                        }
                        AiPackStatus.PENDING, AiPackStatus.TRANSFERRING, AiPackStatus.DOWNLOADING -> Unit
                        AiPackStatus.WAITING_FOR_WIFI, AiPackStatus.REQUIRES_USER_CONFIRMATION -> {
                            if (!confirmed) {
                                confirmDownload(activity as ComponentActivity, pack)
                                confirmed = true
                            }
                        }
                        else -> error("Play delivery interrupted (code " + state.errorCode() + ")")
                    }
                    delay(900)
                    state = checkNotNull(delivery.getPackStates(request).awaitResult().packStates()[pack.playName])
                }
            } catch (e: CancellationException) {
                delivery.cancel(request)
                throw e
            } finally {
                downloads.remove(pack)
            }
        }
    }

    private suspend fun confirmDownload(activity: ComponentActivity, pack: ModelPack) = withContext(Dispatchers.Main.immediate) {
        val result = kotlinx.coroutines.CompletableDeferred<Int>()
        val launcher = activity.activityResultRegistry.register(
            "confirm-" + pack.playName,
            ActivityResultContracts.StartIntentSenderForResult(),
        ) { result.complete(it.resultCode) }
        try {
            check(delivery.showConfirmationDialog(launcher))
            check(result.await() == Activity.RESULT_OK) { "Model download declined" }
        } finally {
            launcher.unregister()
        }
    }

    suspend fun remove(pack: ModelPack) = withContext(Dispatchers.IO) {
        operations.getValue(pack).withLock {
            InferenceGate.mutex.withLock {
                verified.remove(pack)
                if (deliveredDir(pack) != null) delivery.removePack(pack.playName).awaitResult()
                val target = privateDir(pack)
                if (target.exists()) ModelArchive.discard(target, pack.files)
            }
        }
    }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        when {
            task.isCanceled -> cont.cancel()
            task.isSuccessful -> cont.resume(task.result)
            else -> cont.resumeWithException(task.exception ?: IOException("Play delivery failed"))
        }
    }
}
