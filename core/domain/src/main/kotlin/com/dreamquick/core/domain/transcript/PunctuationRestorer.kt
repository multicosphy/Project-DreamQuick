package com.dreamquick.core.domain.transcript

interface PunctuationRestorer {
    fun restore(text: String): String
}
