package com.dreamquick.core.domain.asr

interface AsrEngine {
    suspend fun transcribe(
        localUri: String,
        fileFormat: String,
        preferredLanguage: String? = null,
    ): AsrResult
}
