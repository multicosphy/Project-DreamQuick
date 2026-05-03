package com.dreamquick.core.common.dream

import com.dreamquick.core.common.time.formatRecordedAt

fun resolveDreamTitle(
    titleFinal: String?,
    titleAi: String?,
    recordedAt: Long,
): String {
    return sanitizeTitle(titleFinal)
        ?: sanitizeTitle(titleAi)
        ?: "记录于 ${formatRecordedAt(recordedAt)}"
}

fun resolvePreferredTranscriptText(
    editedText: String?,
    normalizedText: String,
    rawText: String,
): String {
    return editedText?.takeIf { it.isNotBlank() }
        ?: normalizedText.takeIf { it.isNotBlank() }
        ?: rawText
}

private fun sanitizeTitle(value: String?): String? {
    return value?.trim()?.takeIf { it.isNotEmpty() }
}
