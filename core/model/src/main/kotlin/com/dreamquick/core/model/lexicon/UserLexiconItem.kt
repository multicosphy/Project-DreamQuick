package com.dreamquick.core.model.lexicon

data class UserLexiconItem(
    val id: String,
    val phrase: String,
    val normalizedPhrase: String = "",
    val aliases: List<String> = emptyList(),
    val category: LexiconCategory = LexiconCategory.CUSTOM,
    val enabled: Boolean = true,
    val weight: Float = 1.0f,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)
