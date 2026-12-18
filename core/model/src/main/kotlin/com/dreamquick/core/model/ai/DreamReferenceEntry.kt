package com.dreamquick.core.model.ai

data class DreamReferenceEntry(
    val id: String,
    val canonicalMarker: String,
    val aliases: List<String>,
    val category: String,
    val evidenceLevel: String,
    val sourceTitle: String,
    val sourceUrl: String,
    val description: String,
    val reflectionPrompt: String,
)
