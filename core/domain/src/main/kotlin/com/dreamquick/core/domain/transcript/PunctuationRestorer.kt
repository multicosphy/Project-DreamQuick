package com.dreamquick.core.domain.transcript

/** Transient quiet interval before the token at this UTF-16 offset in the raw transcript. */
data class SpeechPause(val offset: Int, val durationMs: Int)

interface PunctuationRestorer {
    fun restore(text: String): String

    fun restore(text: String, pauses: List<SpeechPause>): String = restore(text)
}
