package com.dreamquick.core.model.asr

enum class AsrFailureReason {
    NoAudioAsset,
    AudioFileMissing,
    AudioDecodeFailed,
    AudioTooLong,
    AudioResourceLimitExceeded,
    AudioDecodeTimedOut,
    UnsupportedAudioFormat,
    ModelNotReady,
    EngineRuntimeFailed,
    RecognitionReturnedEmpty,
    RecognitionTimedOut,
    NormalizationFailed,
    Unknown,
}
