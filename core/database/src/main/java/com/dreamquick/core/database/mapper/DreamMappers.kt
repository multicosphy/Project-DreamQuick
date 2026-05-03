package com.dreamquick.core.database.mapper

import com.dreamquick.core.database.dao.projection.DreamEntrySummaryProjection
import com.dreamquick.core.database.entity.DreamAiResultEntity
import com.dreamquick.core.database.entity.DreamAudioAssetEntity
import com.dreamquick.core.database.entity.DreamEntryEntity
import com.dreamquick.core.database.entity.DreamTranscriptEntity
import com.dreamquick.core.database.entity.ProcessingJobEntity
import com.dreamquick.core.database.entity.UserLexiconItemEntity
import com.dreamquick.core.model.ai.AiCandidateSummary
import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.ai.AiCandidateTitle
import com.dreamquick.core.model.ai.AiResultData
import com.dreamquick.core.model.ai.AiResultStatus
import com.dreamquick.core.model.audio.DreamAudioAsset
import com.dreamquick.core.model.dream.DreamEntry
import com.dreamquick.core.model.dream.DreamEntrySummary
import com.dreamquick.core.model.dream.ProcessingStatus
import com.dreamquick.core.model.dream.ReviewStatus
import com.dreamquick.core.model.dream.DreamSourceType
import com.dreamquick.core.model.processing.ProcessingJobData
import com.dreamquick.core.model.processing.ProcessingJobStatus
import com.dreamquick.core.model.processing.ProcessingJobType
import com.dreamquick.core.model.lexicon.LexiconCategory
import com.dreamquick.core.model.lexicon.UserLexiconItem
import com.dreamquick.core.model.transcript.TranscriptData
import com.dreamquick.core.model.transcript.TranscriptStatus
import org.json.JSONArray
import org.json.JSONObject

internal fun DreamEntryEntity.toModel(): DreamEntry = DreamEntry(
    id = id,
    createdAt = createdAt,
    recordedAt = recordedAt,
    updatedAt = updatedAt,
    sourceType = DreamSourceType.valueOf(sourceType),
    titleFinal = titleFinal,
    titleAi = titleAi,
    summaryFinal = summaryFinal,
    summaryAi = summaryAi,
    reviewStatus = ReviewStatus.valueOf(reviewStatus),
    aiResultVersion = aiResultVersion,
    confirmedTags = confirmedTagsJson.toAiCandidateTags(),
    processingStatus = ProcessingStatus.valueOf(processingStatus),
    transcriptVersion = transcriptVersion,
    deletedAt = deletedAt,
)

internal fun DreamEntry.toEntity(): DreamEntryEntity = DreamEntryEntity(
    id = id,
    createdAt = createdAt,
    recordedAt = recordedAt,
    updatedAt = updatedAt,
    sourceType = sourceType.name,
    titleFinal = titleFinal,
    titleAi = titleAi,
    summaryFinal = summaryFinal,
    summaryAi = summaryAi,
    reviewStatus = reviewStatus.name,
    aiResultVersion = aiResultVersion,
    confirmedTagsJson = confirmedTags.toJsonString(),
    processingStatus = processingStatus.name,
    transcriptVersion = transcriptVersion,
    deletedAt = deletedAt,
)

internal fun DreamEntrySummaryProjection.toModel(): DreamEntrySummary = DreamEntrySummary(
    id = id,
    recordedAt = recordedAt,
    durationMs = durationMs,
    sourceType = DreamSourceType.valueOf(sourceType),
    title = title,
)

internal fun DreamAudioAssetEntity.toModel(): DreamAudioAsset = DreamAudioAsset(
    id = id,
    dreamEntryId = dreamEntryId,
    localUri = localUri,
    fileFormat = fileFormat,
    durationMs = durationMs,
    fileSizeBytes = fileSizeBytes,
    createdAt = createdAt,
)

internal fun DreamAudioAsset.toEntity(): DreamAudioAssetEntity = DreamAudioAssetEntity(
    id = id,
    dreamEntryId = dreamEntryId,
    localUri = localUri,
    fileFormat = fileFormat,
    durationMs = durationMs,
    fileSizeBytes = fileSizeBytes,
    createdAt = createdAt,
)

internal fun DreamTranscriptEntity.toModel(): TranscriptData = TranscriptData(
    id = id,
    dreamEntryId = dreamEntryId,
    version = version,
    transcriptText = transcriptText,
    transcriptTextNormalized = transcriptTextNormalized,
    transcriptTextEdited = transcriptTextEdited,
    languageCode = languageCode,
    engineType = engineType,
    engineName = engineName,
    confidenceAvg = confidenceAvg,
    status = TranscriptStatus.valueOf(status),
    errorCode = errorCode,
    createdAt = createdAt,
)

internal fun TranscriptData.toEntity(): DreamTranscriptEntity = DreamTranscriptEntity(
    id = id,
    dreamEntryId = dreamEntryId,
    version = version,
    transcriptText = transcriptText,
    transcriptTextNormalized = transcriptTextNormalized,
    transcriptTextEdited = transcriptTextEdited,
    languageCode = languageCode,
    engineType = engineType,
    engineName = engineName,
    confidenceAvg = confidenceAvg,
    status = status.name,
    errorCode = errorCode,
    createdAt = createdAt,
)

internal fun UserLexiconItemEntity.toModel(): UserLexiconItem = UserLexiconItem(
    id = id,
    phrase = phrase,
    normalizedPhrase = normalizedPhrase,
    aliases = aliasesText.toLexiconAliases(),
    category = LexiconCategory.valueOf(category),
    enabled = enabled,
    weight = weight,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun UserLexiconItem.toEntity(): UserLexiconItemEntity = UserLexiconItemEntity(
    id = id,
    phrase = phrase,
    normalizedPhrase = normalizedPhrase,
    aliasesText = aliases.joinToString(separator = "\n"),
    category = category.name,
    enabled = enabled,
    weight = weight,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun ProcessingJobEntity.toModel(): ProcessingJobData = ProcessingJobData(
    id = id,
    dreamEntryId = dreamEntryId,
    jobType = ProcessingJobType.valueOf(jobType),
    status = ProcessingJobStatus.valueOf(status),
    attemptCount = attemptCount,
    errorCode = errorCode,
    errorMessage = errorMessage,
    scheduledAt = scheduledAt,
    startedAt = startedAt,
    finishedAt = finishedAt,
)

internal fun ProcessingJobData.toEntity(): ProcessingJobEntity = ProcessingJobEntity(
    id = id,
    dreamEntryId = dreamEntryId,
    jobType = jobType.name,
    status = status.name,
    attemptCount = attemptCount,
    errorCode = errorCode,
    errorMessage = errorMessage,
    scheduledAt = scheduledAt,
    startedAt = startedAt,
    finishedAt = finishedAt,
)

internal fun DreamAiResultEntity.toModel(): AiResultData = AiResultData(
    id = id,
    dreamEntryId = dreamEntryId,
    version = version,
    titleCandidate = titleCandidate?.let {
        AiCandidateTitle(
            value = it,
            confidence = null,
            generatedBy = modelName,
        )
    },
    summaryCandidate = summaryCandidate?.let {
        AiCandidateSummary(
            value = it,
            confidence = null,
            generatedBy = modelName,
        )
    },
    emotionCandidates = emotionCandidatesJson.toAiCandidateTags(),
    characterCandidates = characterCandidatesJson.toAiCandidateTags(),
    sceneCandidates = sceneCandidatesJson.toAiCandidateTags(),
    motifCandidates = motifCandidatesJson.toAiCandidateTags(),
    modelType = modelType,
    modelName = modelName,
    status = AiResultStatus.valueOf(status),
    errorCode = errorCode,
    createdAt = createdAt,
)

internal fun AiResultData.toEntity(): DreamAiResultEntity = DreamAiResultEntity(
    id = id,
    dreamEntryId = dreamEntryId,
    version = version,
    titleCandidate = titleCandidate?.value,
    summaryCandidate = summaryCandidate?.value,
    emotionCandidatesJson = emotionCandidates.toJsonString(),
    characterCandidatesJson = characterCandidates.toJsonString(),
    sceneCandidatesJson = sceneCandidates.toJsonString(),
    motifCandidatesJson = motifCandidates.toJsonString(),
    modelType = modelType,
    modelName = modelName,
    status = status.name,
    errorCode = errorCode,
    createdAt = createdAt,
)

internal fun List<AiCandidateTag>.toJsonString(): String {
    return JSONArray().apply {
        for (candidate in this@toJsonString) {
            put(
                JSONObject().apply {
                    put("value", candidate.value)
                    put("type", candidate.type)
                    put("confidence", candidate.confidence.toDouble())
                    put("sourceSpanStart", candidate.sourceSpanStart)
                    put("sourceSpanEnd", candidate.sourceSpanEnd)
                    put("confirmed", candidate.confirmed)
                },
            )
        }
    }.toString()
}

internal fun String.toAiCandidateTags(): List<AiCandidateTag> {
    if (isBlank()) return emptyList()
    val jsonArray = JSONArray(this)
    return buildList {
        for (index in 0 until jsonArray.length()) {
            val item = jsonArray.getJSONObject(index)
            add(
                AiCandidateTag(
                    value = item.getString("value"),
                    type = item.getString("type"),
                    confidence = item.optDouble("confidence", 0.0).toFloat(),
                    sourceSpanStart = item.optNullableInt("sourceSpanStart"),
                    sourceSpanEnd = item.optNullableInt("sourceSpanEnd"),
                    confirmed = item.optBoolean("confirmed", false),
                ),
            )
        }
    }
}

private fun JSONObject.optNullableInt(key: String): Int? {
    return if (isNull(key)) null else optInt(key)
}

private fun String.toLexiconAliases(): List<String> {
    if (isBlank()) return emptyList()
    return lineSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .toList()
}
