package com.dreamquick.core.model.transcript

data class TranscriptData(
    val id: String,
    val dreamEntryId: String,
    val version: Int,
    val transcriptText: String,
    val transcriptTextNormalized: String,
    val transcriptTextEdited: String?,
    val languageCode: String,
    val engineType: String,
    val engineName: String,
    val confidenceAvg: Float?,
    val status: TranscriptStatus,
    val errorCode: String?,
    val createdAt: Long,
)
