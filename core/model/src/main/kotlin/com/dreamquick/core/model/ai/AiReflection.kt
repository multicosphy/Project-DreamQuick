package com.dreamquick.core.model.ai

data class AiReflection(
    val sections: List<AiReflectionSection>,
    val disclaimer: String,
)

data class AiReflectionSection(
    val id: String,
    val title: String,
    val body: String,
    val referenceIds: List<String> = emptyList(),
)
