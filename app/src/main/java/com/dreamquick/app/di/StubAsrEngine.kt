package com.dreamquick.app.di

import com.dreamquick.core.domain.asr.AsrEngine
import com.dreamquick.core.domain.asr.AsrResult
import com.dreamquick.core.model.transcript.TranscriptPerformanceMetrics
import com.dreamquick.core.model.transcript.TranscriptStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class StubAsrEngine : AsrEngine {
    override suspend fun transcribe(
        localUri: String,
        fileFormat: String,
        preferredLanguage: String?,
    ): AsrResult = withContext(Dispatchers.Default) {
        val audioFile = File(localUri)
        check(audioFile.exists()) { "Audio file does not exist." }
        check(audioFile.length() > 0L) { "Audio file is empty." }

        AsrResult(
            text = "这是手动触发转写的占位结果，来源文件格式为$fileFormat。",
            normalizedText = "这是手动触发转写的占位结果，来源文件格式为$fileFormat。",
            languageCode = preferredLanguage ?: "zh-CN",
            confidenceAvg = 0.9f,
            engineType = "local",
            engineName = "stub-asr",
            status = TranscriptStatus.SUCCESS,
            errorCode = null,
            failureReason = null,
            performanceMetrics = TranscriptPerformanceMetrics.create(
                modelPreparationMs = 5L,
                audioDecodeMs = 10L,
                inferenceMs = 20L,
                totalMs = 35L,
                audioDurationMs = 1000L,
            ),
        )
    }
}
