package com.dreamquick.core.common.dream

import com.dreamquick.core.model.ai.DreamReferenceEntry

object DreamReferenceCatalog {
    const val VERSION = "dream-reference-v1"

    val entries: List<DreamReferenceEntry> = listOf(
        DreamReferenceEntry(
            id = "continuity-threat",
            canonicalMarker = "威胁或追逐",
            aliases = listOf("被追", "追赶", "逃跑", "逃命"),
            category = "motif",
            evidenceLevel = "contextual",
            sourceTitle = "Our dreams, our selves: automatic analysis of dream reports",
            sourceUrl = "https://pmc.ncbi.nlm.nih.gov/articles/PMC7481704/",
            description = "这类内容可作为近期压力、冲突或安全感体验的记录线索，但不代表固定心理含义。",
            reflectionPrompt = "最近是否有让你感到需要应对、回避或保持警觉的现实情境？",
        ),
        DreamReferenceEntry(
            id = "continuity-place",
            canonicalMarker = "熟悉场景",
            aliases = listOf("家里", "学校", "公司", "房间", "街道"),
            category = "scene",
            evidenceLevel = "contextual",
            sourceTitle = "Our dreams, our selves: automatic analysis of dream reports",
            sourceUrl = "https://pmc.ncbi.nlm.nih.gov/articles/PMC7481704/",
            description = "熟悉场景可以帮助回看梦境与日常记忆的连续性，不用于推断人物或事件的必然意义。",
            reflectionPrompt = "这个场景最近是否在现实中被频繁想起、经历或赋予了新的情绪？",
        ),
        DreamReferenceEntry(
            id = "dream-emotion-fear",
            canonicalMarker = "害怕或紧张",
            aliases = listOf("害怕", "恐惧", "紧张", "担心", "惊慌"),
            category = "emotion",
            evidenceLevel = "self_report",
            sourceTitle = "What about dreams? State of the art and open questions",
            sourceUrl = "https://pmc.ncbi.nlm.nih.gov/articles/PMC9539486/",
            description = "这是文本中出现的情绪词，不是对心理状态或疾病的诊断。",
            reflectionPrompt = "醒来后这种情绪还持续多久？它与近期哪件事最接近？",
        ),
    )
}
