package com.dreamquick.core.audio

import android.content.Context
import com.dreamquick.core.domain.recorder.RecordingRecoveryStore
import com.dreamquick.core.domain.recorder.RecordingRecoveryIndexWriteException
import com.dreamquick.core.domain.recorder.RecoveryScan
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.audio.PendingRecordingRecovery
import com.dreamquick.core.model.audio.SourceAudioState
import com.dreamquick.core.model.dream.DreamSourceType
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class FileRecordingRecoveryStore(
    private val recoveryDirectory: File,
    private val inspectDuration: (File) -> Long? = ::readFinalizedRecordingDuration,
) : RecordingRecoveryStore {
    constructor(context: Context) : this(
        recoveryDirectory = File(context.filesDir, DIRECTORY_NAME),
    )

    private val lock = Any()
    // A failed completion write can be retried in-process; its prepared ticket remains on disk.
    private val pendingWrites = linkedMapOf<String, PendingRecordingRecovery>()

    override fun save(recovery: PendingRecordingRecovery) = synchronized(lock) {
        val target = recoveryFile(recovery.dreamEntryId)
        if (!recovery.finalized) {
            check(!target.exists() && !File(recoveryDirectory, "${recovery.dreamEntryId}.dqretained").exists()) {
                "Recording recovery id already exists."
            }
        }
        pendingWrites[recovery.dreamEntryId] = recovery
        val temporary = File(recoveryDirectory, "${target.name}.tmp")
        try {
            ensureDirectory()
            FileOutputStream(temporary).use { fileOutput ->
                DataOutputStream(BufferedOutputStream(fileOutput)).use { output ->
                    output.writeUTF(FILE_MAGIC)
                    output.writeInt(FILE_VERSION)
                    output.writeBoolean(recovery.finalized)
                    output.writeUTF(recovery.dreamEntryId)
                    output.writeLong(recovery.recordedAt)
                    output.writeLong(recovery.createdAt)
                    output.writeUTF(recovery.sourceType.name)
                    output.writeUTF(recovery.audioAsset.id)
                    output.writeUTF(recovery.audioAsset.dreamEntryId)
                    output.writeUTF(recovery.audioAsset.localUri)
                    output.writeUTF(recovery.audioAsset.fileFormat)
                    output.writeLong(recovery.audioAsset.durationMs)
                    output.writeLong(recovery.audioAsset.fileSizeBytes)
                    output.writeLong(recovery.audioAsset.createdAt)
                    output.writeUTF(recovery.audioAsset.sourceAudioState.name)
                    output.flush()
                    fileOutput.fd.sync()
                }
            }
            replaceAtomically(temporary, target)
            pendingWrites.remove(recovery.dreamEntryId)
            Unit
        } catch (exception: Exception) {
            if (!recovery.finalized) pendingWrites.remove(recovery.dreamEntryId)
            throw RecordingRecoveryIndexWriteException(exception, beforeRecording = !recovery.finalized)
        } finally {
            if (temporary.exists()) {
                temporary.delete()
            }
        }
    }

    override fun get(dreamEntryId: String): PendingRecordingRecovery? = synchronized(lock) {
        pendingWrites[dreamEntryId]?.let { return@synchronized inspect(it) }
        val file = recoveryFile(dreamEntryId)
        if (!file.isFile) return@synchronized null
        inspect(readRecovery(file))
    }

    override fun getAll(): List<PendingRecordingRecovery> = readTickets(strict = true).recordings

    override fun scan(): RecoveryScan = readTickets(strict = false)

    private fun readTickets(strict: Boolean): RecoveryScan = synchronized(lock) {
        val files = if (recoveryDirectory.isDirectory) {
            checkNotNull(recoveryDirectory.listFiles { file ->
                file.isFile && file.name.endsWith(FILE_SUFFIX)
            }) { "无法读取录音恢复目录，请稍后重试。" }
        } else {
            check(!recoveryDirectory.exists() || pendingWrites.isNotEmpty()) { "无法读取录音恢复目录。" }
            emptyArray()
        }
        val available = mutableListOf<PendingRecordingRecovery>()
        var unreadable = 0
        fun include(load: () -> PendingRecordingRecovery) {
            try {
                available += inspect(load())
            } catch (failure: Exception) {
                if (strict || failure is kotlinx.coroutines.CancellationException) throw failure
                // Preserve both the ticket and audio, including when the failure is transient.
                unreadable++
            }
        }
        for (file in files.sortedBy(File::getName)) {
            if (file.name.removeSuffix(FILE_SUFFIX) !in pendingWrites) include { readRecovery(file) }
        }
        pendingWrites.values.forEach { pending -> include { pending } }
        RecoveryScan(available, unreadable)
    }

    override fun archive(dreamEntryId: String) = synchronized(lock) {
        val file = recoveryFile(dreamEntryId)
        if (file.exists()) {
            check(file.isFile) { "无法保留录音索引，请稍后重试。" }
            replaceAtomically(file, File(recoveryDirectory, "$dreamEntryId.dqretained"))
        } else {
            check(dreamEntryId !in pendingWrites) { "恢复信息尚未写入，不能跳过。" }
        }
        pendingWrites.remove(dreamEntryId)
        Unit
    }

    private fun inspect(recovery: PendingRecordingRecovery): PendingRecordingRecovery {
        val audio = File(recovery.audioAsset.localUri)
        if (!audio.isFile || audio.length() == 0L) return recovery.copy(finalized = false)
        check(audio.canRead()) { "无法读取待恢复音频，请稍后重试。" }
        if (recovery.finalized) return recovery
        val duration = inspectDuration(audio)?.takeIf { it > 0 } ?: return recovery
        return recovery.copy(
            finalized = true,
            audioAsset = recovery.audioAsset.copy(durationMs = duration, fileSizeBytes = audio.length()),
        )
    }

    override fun remove(dreamEntryId: String) = synchronized(lock) {
        val file = recoveryFile(dreamEntryId)
        check(!file.exists() || file.delete()) {
            "Failed to remove recording recovery ${file.absolutePath}."
        }
        pendingWrites.remove(dreamEntryId)
        Unit
    }

    private fun ensureDirectory() {
        check(recoveryDirectory.isDirectory || recoveryDirectory.mkdirs()) {
            "Failed to create recording recovery directory ${recoveryDirectory.absolutePath}."
        }
    }

    private fun recoveryFile(dreamEntryId: String): File {
        require(SAFE_ID.matches(dreamEntryId)) { "Invalid recording recovery id." }
        return File(recoveryDirectory, "$dreamEntryId$FILE_SUFFIX")
    }

    private fun readRecovery(file: File): PendingRecordingRecovery {
        return DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
            check(input.readUTF() == FILE_MAGIC) { "Invalid recording recovery file ${file.name}." }
            val version = input.readInt()
            check(version in 1..FILE_VERSION) { "Unsupported recording recovery version." }
            val finalized = if (version >= 2) input.readBoolean() else true
            val dreamEntryId = input.readUTF()
            check(SAFE_ID.matches(dreamEntryId) && file.name == "$dreamEntryId$FILE_SUFFIX") {
                "Recording recovery id does not match its file."
            }
            val recordedAt = input.readLong()
            val createdAt = input.readLong()
            val sourceType = DreamSourceType.valueOf(input.readUTF())
            val audioAsset = DreamAudioAsset(
                id = input.readUTF(),
                dreamEntryId = input.readUTF(),
                localUri = input.readUTF(),
                fileFormat = input.readUTF(),
                durationMs = input.readLong(),
                fileSizeBytes = input.readLong(),
                createdAt = input.readLong(),
                sourceAudioState = SourceAudioState.valueOf(input.readUTF()),
            )
            check(audioAsset.dreamEntryId == dreamEntryId) { "Recovery audio does not match its record." }
            PendingRecordingRecovery(
                dreamEntryId = dreamEntryId,
                recordedAt = recordedAt,
                createdAt = createdAt,
                sourceType = sourceType,
                audioAsset = audioAsset,
                finalized = finalized,
            )
        }
    }

    private fun replaceAtomically(temporary: File, target: File) {
        try {
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private companion object {
        const val DIRECTORY_NAME = "recording_recovery"
        const val FILE_MAGIC = "DREAMQUICK_RECORDING_RECOVERY"
        const val FILE_VERSION = 2
        const val FILE_SUFFIX = ".dqrec"
        val SAFE_ID = Regex("[A-Za-z0-9_-]+")
    }
}
