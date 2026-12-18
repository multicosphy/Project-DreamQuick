package com.dreamquick.core.domain.transcript

interface TextPostProcessor {
    fun process(rawText: String): String

    fun process(rawText: String, pauses: List<SpeechPause>): String = process(rawText)
}
