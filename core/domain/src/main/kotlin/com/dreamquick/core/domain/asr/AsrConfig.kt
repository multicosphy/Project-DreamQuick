package com.dreamquick.core.domain.asr

data class AsrConfig(
    val languageCode: String? = null,
    val preferOffline: Boolean = true,
    val maxDurationMs: Long? = null,
    val enableNormalization: Boolean = true,
)
