package com.dreamquick.core.common.dream

import com.dreamquick.core.model.ai.AiCandidateTag

fun extractDreamReferenceCandidates(text: String): List<AiCandidateTag> {
    return DreamReferenceCatalog.entries.flatMap { entry ->
        val matchedAlias = (entry.aliases + entry.canonicalMarker)
            .firstOrNull { alias -> text.contains(alias) }
            ?: return@flatMap emptyList()
        val start = text.indexOf(matchedAlias)
        listOf(
            AiCandidateTag(
                value = entry.canonicalMarker,
                type = entry.category,
                confidence = 0f,
                sourceSpanStart = start,
                sourceSpanEnd = start + matchedAlias.length,
                confirmed = false,
                referenceId = entry.id,
                evidenceLevel = entry.evidenceLevel,
                explanation = entry.description,
            ),
        )
    }
}
