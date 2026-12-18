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

fun resolveTranscriptQualityHints(
    editedText: String?,
    normalizedText: String,
    rawText: String,
): List<String> {
    val preferredText = resolvePreferredTranscriptText(
        editedText = editedText,
        normalizedText = normalizedText,
        rawText = rawText,
    )
    return buildList {
        if (preferredText.isBlank()) {
            add("当前没有可用转写文本。")
            return@buildList
        }
        if (preferredText.trim().length < MIN_USABLE_TRANSCRIPT_LENGTH) {
            add("转写文本较短，后续 AI 摘要和标签可能不稳定。")
        }
        if (editedText?.isNotBlank() == true) {
            add("当前优先使用用户编辑后的 transcript。")
        } else if (normalizedText.isNotBlank() && normalizedText != rawText) {
            add("当前优先使用自动整理后的 transcript，原始转写仍保留。")
        } else {
            add("当前使用原始 transcript，建议在详情页检查标点和错词。")
        }
        if (!preferredText.hasSentencePunctuation()) {
            add("文本中缺少明显句末标点，AI 解读前建议先人工修正文段。")
        }
    }
}

private fun sanitizeTitle(value: String?): String? {
    return value?.trim()?.takeIf { it.isNotEmpty() }
}

private const val MIN_USABLE_TRANSCRIPT_LENGTH = 12

private fun String.hasSentencePunctuation(): Boolean {
    return any { it == '。' || it == '！' || it == '？' || it == '.' || it == '!' || it == '?' }
}
