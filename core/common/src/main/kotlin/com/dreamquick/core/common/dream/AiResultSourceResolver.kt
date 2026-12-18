package com.dreamquick.core.common.dream

import com.dreamquick.core.model.ai.AiResultData
import com.dreamquick.core.model.transcript.TranscriptData

fun isAiResultCurrent(
    aiResult: AiResultData,
    transcriptData: TranscriptData,
): Boolean {
    return aiResult.sourceTranscriptVersion == transcriptData.version &&
        aiResult.sourceTranscriptHash == transcriptSourceFingerprint(transcriptData)
}
