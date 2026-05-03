package com.dreamquick.core.model.asr

enum class AsrFailureReason {
    NoAudioAsset,
    AudioFileMissing,
    AudioDecodeFailed,
    ModelNotReady,
    EngineRuntimeFailed,
    RecognitionReturnedEmpty,
    RecognitionTimedOut,
    NormalizationFailed,
    Unknown,
}
