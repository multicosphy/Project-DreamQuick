package com.dreamquick.core.domain.recorder

import com.dreamquick.core.model.audio.PendingRecordingRecovery

data class RecoveryScan(
    val recordings: List<PendingRecordingRecovery>,
    val unreadableCount: Int = 0,
)

interface RecordingRecoveryStore {
    // Failed completion writes retain retry metadata; a failed preparation must never start the microphone.
    fun save(recovery: PendingRecordingRecovery)

    fun get(dreamEntryId: String): PendingRecordingRecovery?

    fun getAll(): List<PendingRecordingRecovery>

    /** A malformed ticket should not hide healthy recordings. A directory failure still throws. */
    fun scan(): RecoveryScan = RecoveryScan(getAll())

    fun remove(dreamEntryId: String)

    // Remove from the pending queue while retaining the ticket and audio for the user.
    fun archive(dreamEntryId: String)
}

class RecordingRecoveryIndexWriteException(cause: Exception, beforeRecording: Boolean = false) : IllegalStateException(
    if (beforeRecording) "无法保存录音准备信息，本次尚未开始录音。请检查存储后重试。"
    else "录音文件仍保留，但完成信息未写入。请释放存储空间后点击恢复并保存。",
    cause,
)
