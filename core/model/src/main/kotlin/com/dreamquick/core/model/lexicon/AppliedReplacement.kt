package com.dreamquick.core.model.lexicon

data class AppliedReplacement(
    val from: String,
    val to: String,
    val position: Int? = null,
)
