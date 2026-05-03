package com.dreamquick.core.domain.transcript

interface TextPostProcessor {
    fun process(rawText: String): String
}
