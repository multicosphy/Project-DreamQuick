package com.dreamquick.core.domain.asr

import com.dreamquick.core.domain.transcript.SpeechPause
import com.dreamquick.core.model.asr.AsrFailureReason
import com.dreamquick.core.model.transcript.TranscriptPerformanceMetrics
import com.dreamquick.core.model.transcript.TranscriptStatus

data class AsrResult(
    val text: String,
    val normalizedText: String,
    val languageCode: String,
    val confidenceAvg: Float?,
    val engineType: String,
    val engineName: String,
    val status: TranscriptStatus,
    val errorCode: String?,
    val failureReason: AsrFailureReason?,
    val performanceMetrics: TranscriptPerformanceMetrics? = null,
    val pauses: List<SpeechPause> = emptyList(),
)
