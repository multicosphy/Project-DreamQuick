package com.dreamquick.core.common.dream

import com.dreamquick.core.model.ai.AiCandidateTag
import com.dreamquick.core.model.ai.AiReflection
import com.dreamquick.core.model.ai.AiReflectionSection

fun buildDreamReflection(candidates: List<AiCandidateTag>): AiReflection {
    val entriesById = DreamReferenceCatalog.entries.associateBy { it.id }
    val matchedEntries = candidates.mapNotNull { it.referenceId?.let(entriesById::get) }
    val referenceIds = matchedEntries.map { it.id }.distinct()
    val observed = candidates
        .map { it.value }
        .distinct()
        .joinToString(separator = "、")
        .ifBlank { "当前文本没有匹配到本地参考条目。" }
    val possibleContext = matchedEntries
        .map { it.description }
        .distinct()
        .joinToString(separator = "\n")
        .ifBlank { "没有足够的来源支持进一步关联，因此本次不做固定解释。" }
    val questions = matchedEntries
        .map { it.reflectionPrompt }
        .distinct()
        .joinToString(separator = "\n")
        .ifBlank { "最近哪件现实经历最容易让你想起这段梦？醒来后的情绪持续了多久？" }

    return AiReflection(
        sections = listOf(
            AiReflectionSection("observed", "文本观察", "记录中出现了：$observed。", referenceIds),
            AiReflectionSection("possible_context", "可能关联", possibleContext, referenceIds),
            AiReflectionSection("questions", "自我反思", questions, referenceIds),
            AiReflectionSection(
                "recent_trend",
                "近期趋势",
                "当前只分析这一条记录；至少需要 3 条已确认记录后，才显示近期趋势。",
            ),
            AiReflectionSection(
                "next_step",
                "下一步建议",
                "今天可以顺手记录醒来后的情绪和一件相关现实事件，之后再与梦境内容对照。若反复噩梦或明显困扰，建议寻求合格专业支持。",
            ),
        ),
        disclaimer = "以上是基于文本的反思提示，不是固定释义、预言或医学诊断。",
    )
}

fun AiReflection.withRecentDreamTrend(
    confirmedTagSets: List<List<AiCandidateTag>>,
): AiReflection {
    val trendBody = if (confirmedTagSets.size < 3) {
        "当前只有 ${confirmedTagSets.size} 条已确认记录；至少需要 3 条后，才显示近期趋势。"
    } else {
        val frequencies = confirmedTagSets
            .flatten()
            .groupingBy { it.value }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(3)
        if (frequencies.isEmpty()) {
            "最近 ${confirmedTagSets.size} 条已确认记录没有可汇总的标签，因此暂不形成趋势。"
        } else {
            val labels = frequencies.joinToString("、") { "${it.key}（${it.value}次）" }
            "最近 ${confirmedTagSets.size} 条已确认记录中，较常出现：$labels。这是描述性统计，不代表因果关系或心理诊断。"
        }
    }
    return copy(
        sections = sections.map { section ->
            if (section.id == "recent_trend") section.copy(body = trendBody) else section
        },
    )
}
