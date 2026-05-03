package com.dreamquick.core.model.asr

enum class AsrAvailabilityStatus {
    Ready,
    ModelMissing,
    ModelCorrupted,
    EngineInitFailed,
    UnsupportedAbi,
    InsufficientStorage,
    Unknown,
}
