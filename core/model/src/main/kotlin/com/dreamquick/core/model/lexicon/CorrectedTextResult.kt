package com.dreamquick.core.model.lexicon

data class CorrectedTextResult(
    val correctedText: String,
    val appliedReplacements: List<AppliedReplacement> = emptyList(),
)
