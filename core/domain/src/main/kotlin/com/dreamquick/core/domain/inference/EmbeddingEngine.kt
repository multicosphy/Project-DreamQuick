package com.dreamquick.core.domain.inference

import java.io.Closeable

/** A short-lived offline inference session, owned by the background dispatcher. */
interface EmbeddingEngine : Closeable {
    fun embed(text: String): FloatArray
    fun tokenCount(text: String): Int
}

/** Optional future reflection. Neither saving nor semantic retrieval depends on generation. */
fun interface DreamInterpretationEngine {
    suspend fun interpret(request: ReflectionRequest): Reflection
}

data class Evidence(val dreamId: String, val fingerprint: String, val excerpt: String)
data class ReflectionRequest(val selected: List<Evidence>, val outputLanguage: String)
data class Reflection(val observations: List<String>, val questions: List<String>, val sources: List<Evidence>)
